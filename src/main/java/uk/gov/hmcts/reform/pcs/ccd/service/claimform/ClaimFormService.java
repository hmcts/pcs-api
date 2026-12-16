package uk.gov.hmcts.reform.pcs.ccd.service.claimform;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import jakarta.persistence.PersistenceException;
import org.hibernate.HibernateException;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.GenerationDetails;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.document.model.claimform.ClaimFormPayload;
import uk.gov.hmcts.reform.pcs.document.model.rentstatement.RentStatementPayload;

import java.io.InterruptedIOException;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * Generates the claim form and attaches it to the claim, where it shows under "Statements of case".
 * For a citizen claim whose proof of arrears is the rent statement created in the journey, the rent statement
 * is rendered too and attached in the same system event. The rent statement is a soft failure: the claim form
 * always attaches. A render that fails is retried in place (3 attempts); a statement that still cannot be
 * rendered, or whose payload cannot be built, is skipped. Once the claim form has attached,
 * the failure is recorded in the claim activity log and one error is logged. A failure of the database itself
 * is not soft, nor is an interrupt during the retry pause: they propagate so the task is retried as a whole.
 *
 * <p>Orchestration only: the Docmosis render runs outside any transaction, between a read-only
 * payload build and a short write transaction that attaches the document — see
 * {@link ClaimFormPersistenceService}. Skips when the claim already has a pack, so a re-run never
 * creates a second one.</p>
 */
@Service
@Slf4j
public class ClaimFormService {

    private static final int RENDER_ATTEMPTS = 3;

    private static final String MDC_RENT_STATEMENT_MISSING = "rentStatementMissing";
    private static final String MDC_FAILURE_REASON = "failureReason";

    private final ClaimFormPersistenceService persistenceService;
    private final ClaimFormDocumentGenerator documentGenerator;
    private final RentStatementDocumentGenerator rentStatementGenerator;
    private final DocumentImportService documentImportService;
    private final ClaimActivityLogService claimActivityLogService;
    private final SystemEventExecutor systemEventExecutor;
    /** Base pause between rent statement render attempts; doubled each retry. */
    private final long retryPauseMillis;

    public ClaimFormService(ClaimFormPersistenceService persistenceService,
                            ClaimFormDocumentGenerator documentGenerator,
                            RentStatementDocumentGenerator rentStatementGenerator,
                            DocumentImportService documentImportService,
                            ClaimActivityLogService claimActivityLogService,
                            SystemEventExecutor systemEventExecutor,
                            @Value("${claim-form.rent-statement.retry-pause-millis:2000}")
                            long retryPauseMillis) {
        this.persistenceService = persistenceService;
        this.documentGenerator = documentGenerator;
        this.rentStatementGenerator = rentStatementGenerator;
        this.documentImportService = documentImportService;
        this.claimActivityLogService = claimActivityLogService;
        this.systemEventExecutor = systemEventExecutor;
        this.retryPauseMillis = retryPauseMillis;
    }

    public void generateAndAttach(long caseReference) {
        Optional<ClaimFormPayload> payload = persistenceService.buildPayloadIfNotAttached(caseReference);
        if (payload.isEmpty()) {
            return;
        }

        String dmStoreUrl = null;
        String rentStatementUrl = null;
        try {
            dmStoreUrl = documentGenerator.generate(payload.get());
            RentStatementResult statement = renderRentStatementIfAny(caseReference);
            rentStatementUrl = statement.url();
            String claimFormUrl = dmStoreUrl;
            String statementUrl = rentStatementUrl;
            AtomicBoolean attached = new AtomicBoolean();
            systemEventExecutor.execute(caseReference, UUID.randomUUID(), context -> {
                attached.set(persistenceService.attach(caseReference, claimFormUrl, statementUrl));
                return SystemEventResult.withoutStateTransition("claimFormGenerated", "Claim form generated");
            });
            if (!attached.get()) {
                // A concurrent run or an earlier commit got there first, so these renders belong to no case
                log.info("Claim form already attached for case {}, deleting the duplicate renders", caseReference);
                deleteRenderedDocuments(caseReference, dmStoreUrl, rentStatementUrl);
            } else if (statement.failure() != null) {
                // Only once the claim form is attached is the statement's absence real, so only now is it reported
                reportRentStatementFailure(caseReference, statement.failure());
            }
        } catch (Exception e) {
            // Clear the interrupt flag while the renders are deleted, so the dm-store call is not itself interrupted
            boolean interrupted = Thread.interrupted() || e.getCause() instanceof InterruptedException;
            deleteRenderedDocuments(caseReference, dmStoreUrl, rentStatementUrl);
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
            throw e;
        }
    }

    /**
     * The rent statement is a soft failure. Any {@link RuntimeException} building the payload, or a render that
     * still fails after {@link #RENDER_ATTEMPTS} attempts, is returned as the result's failure and the claim form
     * is attached alone. Infrastructure failures ({@link DataAccessException}, {@link TransactionException}) and
     * an interrupt during the retry pause propagate, so the whole task fails and db-scheduler retries it.
     */
    private RentStatementResult renderRentStatementIfAny(long caseReference) {
        Optional<RentStatementPayload> rentStatement;
        try {
            rentStatement = persistenceService.buildRentStatementPayload(caseReference);
        } catch (RuntimeException e) {
            if (isInfrastructureFailure(e)) {
                throw e;
            }
            return RentStatementResult.failed(e);
        }
        if (rentStatement.isEmpty()) {
            return RentStatementResult.none();
        }

        try {
            return RentStatementResult.rendered(renderWithRetry(() -> rentStatementGenerator.generate(
                rentStatement.get())));
        } catch (RentStatementRenderFailure first) {
            RuntimeException lastFailure = first.getCause() instanceof RuntimeException cause ? cause : first;
            if (isInfrastructureFailure(lastFailure)) {
                throw lastFailure;
            }
            if (!rentStatement.get().isWelsh()) {
                return RentStatementResult.failed(lastFailure);
            }
            log.warn("Welsh rent statement template {} failed to render for case {}, trying the English template",
                     RentStatementDocumentGenerator.WELSH_TEMPLATE_ID, caseReference, lastFailure);
            try {
                // English template, so English dates: rebuild the payload rather than reuse the Welsh one
                RentStatementPayload english = persistenceService.buildRentStatementPayload(caseReference, true)
                    .orElseThrow(() -> new IllegalStateException("No English rent statement payload"));
                return RentStatementResult.rendered(renderWithRetry(
                    () -> rentStatementGenerator.generateWithEnglishTemplate(english)));
            } catch (RentStatementRenderFailure second) {
                RuntimeException failure = second.getCause() instanceof RuntimeException cause ? cause : second;
                if (isInfrastructureFailure(failure)) {
                    throw failure;
                }
                if (failure != lastFailure) {
                    failure.addSuppressed(lastFailure);
                }
                return RentStatementResult.failed(failure);
            } catch (RuntimeException e) {
                // an interrupt is not soft: it propagates so the whole task is retried
                if (isInfrastructureFailure(e) || e.getCause() instanceof InterruptedException) {
                    throw e;
                }
                if (e != lastFailure) {
                    e.addSuppressed(lastFailure);
                }
                return RentStatementResult.failed(e);
            }
        }
    }

    /**
     * Runs a render up to {@link #RENDER_ATTEMPTS} times, pausing between attempts. An interrupt, whether raised by
     * the render itself (an {@link InterruptedException} or {@link InterruptedIOException} in the cause chain) or
     * left set on the thread, is not retried: it is rethrown as an {@link IllegalStateException} caused by an
     * {@link InterruptedException}, with the interrupt flag clear, as {@link #pauseBeforeRetry} does.
     *
     * @throws RentStatementRenderFailure when every attempt failed, caused by the last failure
     */
    private String renderWithRetry(Supplier<String> render) {
        RuntimeException lastFailure = null;
        for (int attempt = 1; attempt <= RENDER_ATTEMPTS; attempt++) {
            try {
                return render.get();
            } catch (RuntimeException e) {
                throwIfInterrupted(e);
                lastFailure = e;
                if (attempt < RENDER_ATTEMPTS) {
                    pauseBeforeRetry(attempt);
                }
            }
        }
        throw new RentStatementRenderFailure(lastFailure);
    }

    private static void throwIfInterrupted(RuntimeException failure) {
        InterruptedException interrupt = null;
        for (Throwable t = failure; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof InterruptedException ie) {
                interrupt = ie;
                break;
            }
            if (t instanceof InterruptedIOException) {
                interrupt = new InterruptedException(t.getMessage());
                break;
            }
        }
        if (interrupt == null && Thread.currentThread().isInterrupted()) {
            interrupt = new InterruptedException("Interrupted while rendering the rent statement");
        }
        if (interrupt != null) {
            Thread.interrupted();
            throw new IllegalStateException("Interrupted while retrying the rent statement render", interrupt);
        }
    }

    /** Every render attempt failed; the cause is the last failure. */
    private static final class RentStatementRenderFailure extends RuntimeException {
        RentStatementRenderFailure(RuntimeException cause) {
            super(cause);
        }
    }

    private static boolean isInfrastructureFailure(Throwable failure) {
        if (failure instanceof DataAccessException || failure instanceof TransactionException
            || failure instanceof PersistenceException || failure instanceof HibernateException) {
            return true;
        }
        for (Throwable t = failure; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof SQLException) {
                return true;
            }
        }
        return false;
    }

    /**
     * Waits {@code retryPauseMillis} doubled for each earlier retry: 2s then 4s by default.
     *
     * @throws IllegalStateException when interrupted; the interrupt flag is set again, and {@link #generateAndAttach}
     *                               clears it while it cleans up, then restores it
     */
    private void pauseBeforeRetry(int attempt) {
        try {
            Thread.sleep(retryPauseMillis << (attempt - 1));
        } catch (InterruptedException e) {
            // Restore the flag for whoever handles the failure; generateAndAttach clears it while it cleans up
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while retrying the rent statement render", e);
        }
    }

    private void reportRentStatementFailure(long caseReference, RuntimeException cause) {
        try {
            claimActivityLogService.logGenerationFailure(caseReference,
                GenerationDetails.forFailure(DocumentType.RENT_STATEMENT, cause, true));
        } catch (Exception e) {
            log.error("Failed to record rent statement generation failure for case {}", caseReference, e);
        }

        MDC.put(MDC_RENT_STATEMENT_MISSING, "true");
        MDC.put(MDC_FAILURE_REASON, String.valueOf(cause.getMessage()));
        try {
            log.error("Rent statement not generated for case {}, claim form attached without it",
                      caseReference, cause);
        } finally {
            MDC.remove(MDC_RENT_STATEMENT_MISSING);
            MDC.remove(MDC_FAILURE_REASON);
        }
    }

    private record RentStatementResult(String url, RuntimeException failure) {
        static RentStatementResult none() {
            return new RentStatementResult(null, null);
        }

        static RentStatementResult rendered(String url) {
            return new RentStatementResult(url, null);
        }

        static RentStatementResult failed(RuntimeException failure) {
            return new RentStatementResult(null, failure);
        }
    }

    private void deleteRenderedDocuments(long caseReference, String claimFormUrl, String rentStatementUrl) {
        if (claimFormUrl != null) {
            deleteOrphanedDocument(caseReference, claimFormUrl);
        }
        if (rentStatementUrl != null) {
            deleteOrphanedDocument(caseReference, rentStatementUrl);
        }
    }

    private void deleteOrphanedDocument(long caseReference, String dmStoreUrl) {
        try {
            documentImportService.deleteDocument(dmStoreUrl);
        } catch (Exception e) {
            log.error("Failed to delete orphaned claim document for case {}: {}", caseReference, dmStoreUrl, e);
        }
    }
}
