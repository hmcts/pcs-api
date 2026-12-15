package uk.gov.hmcts.reform.pcs.ccd.service.claimform;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.GenerationDetails;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.document.model.claimform.ClaimFormPayload;
import uk.gov.hmcts.reform.pcs.document.model.rentstatement.RentStatementPayload;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static uk.gov.hmcts.reform.pcs.ccd.task.ClaimFormGenerationComponent.MDC_FAILURE_REASON;
import static uk.gov.hmcts.reform.pcs.ccd.task.ClaimFormGenerationComponent.MDC_TERMINAL_FAILURE;

/**
 * Generates the claim form and attaches it to the claim, where it shows under "Statements of case".
 * For a citizen claim whose proof of arrears is the rent statement created in the journey, the rent statement
 * is rendered too and attached in the same system event. The rent statement is a soft failure: the claim form
 * always attaches. A render that fails is retried in place (3 attempts); a statement that still cannot be
 * rendered, or whose stored submission cannot be read or mapped, is skipped. Once the claim form has attached,
 * the failure is recorded in the claim activity log and one error is logged. A failure of the database itself
 * is not soft: it propagates so the task is retried as a whole.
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

    /** Base pause between rent statement render attempts; doubled each retry. Package-private for tests. */
    long retryPauseMillis = 2000;

    private final ClaimFormPersistenceService persistenceService;
    private final ClaimFormDocumentGenerator documentGenerator;
    private final RentStatementDocumentGenerator rentStatementGenerator;
    private final DocumentImportService documentImportService;
    private final ClaimActivityLogService claimActivityLogService;
    private final SystemEventExecutor systemEventExecutor;

    public ClaimFormService(ClaimFormPersistenceService persistenceService,
                            ClaimFormDocumentGenerator documentGenerator,
                            RentStatementDocumentGenerator rentStatementGenerator,
                            DocumentImportService documentImportService,
                            ClaimActivityLogService claimActivityLogService,
                            SystemEventExecutor systemEventExecutor) {
        this.persistenceService = persistenceService;
        this.documentGenerator = documentGenerator;
        this.rentStatementGenerator = rentStatementGenerator;
        this.documentImportService = documentImportService;
        this.claimActivityLogService = claimActivityLogService;
        this.systemEventExecutor = systemEventExecutor;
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
            deleteRenderedDocuments(caseReference, dmStoreUrl, rentStatementUrl);
            throw e;
        }
    }

    /**
     * The rent statement is a soft failure. A stored submission that cannot be read or mapped
     * ({@link IllegalStateException} or {@link IllegalArgumentException}) or a render that still fails after
     * {@link #RENDER_ATTEMPTS} attempts is returned as the result's failure, and the claim form is attached
     * alone. Anything else, such as a {@link org.springframework.dao.DataAccessException} when the database is
     * down, propagates so the whole task fails and db-scheduler retries it.
     */
    private RentStatementResult renderRentStatementIfAny(long caseReference) {
        Optional<RentStatementPayload> rentStatement;
        try {
            rentStatement = persistenceService.buildRentStatementPayload(caseReference);
        } catch (IllegalStateException | IllegalArgumentException e) {
            return RentStatementResult.failed(e);
        }
        if (rentStatement.isEmpty()) {
            return RentStatementResult.none();
        }

        RuntimeException lastFailure = null;
        for (int attempt = 1; attempt <= RENDER_ATTEMPTS; attempt++) {
            try {
                return RentStatementResult.rendered(rentStatementGenerator.generate(rentStatement.get()));
            } catch (RuntimeException e) {
                lastFailure = e;
                if (attempt < RENDER_ATTEMPTS && !pauseBeforeRetry(attempt)) {
                    break;
                }
            }
        }
        return RentStatementResult.failed(lastFailure);
    }

    /**
     * Waits {@code retryPauseMillis} doubled for each earlier retry: 2s then 4s by default.
     *
     * @return false when interrupted, in which case the caller stops retrying
     */
    private boolean pauseBeforeRetry(int attempt) {
        try {
            Thread.sleep(retryPauseMillis << (attempt - 1));
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private void reportRentStatementFailure(long caseReference, RuntimeException cause) {
        try {
            claimActivityLogService.logGenerationFailure(caseReference,
                GenerationDetails.forFailure(DocumentType.RENT_STATEMENT, cause, true));
        } catch (Exception e) {
            log.error("Failed to record rent statement generation failure for case {}", caseReference, e);
        }

        MDC.put(MDC_TERMINAL_FAILURE, "true");
        MDC.put(MDC_FAILURE_REASON, String.valueOf(cause.getMessage()));
        try {
            log.error("Rent statement not generated for case {}, claim form attached without it",
                      caseReference, cause);
        } finally {
            MDC.remove(MDC_TERMINAL_FAILURE);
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
