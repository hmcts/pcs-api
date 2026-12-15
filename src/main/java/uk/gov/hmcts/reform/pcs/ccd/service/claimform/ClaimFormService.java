package uk.gov.hmcts.reform.pcs.ccd.service.claimform;

import lombok.extern.slf4j.Slf4j;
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

/**
 * Generates the claim form and attaches it to the claim, where it shows under "Statements of case".
 * For a citizen claim whose proof of arrears is the rent statement created in the journey, the rent statement
 * is rendered too and attached in the same system event. A rent statement that cannot be built or rendered
 * is retried with the claim form; only on the final attempt is the claim form attached without it.
 *
 * <p>Orchestration only: the Docmosis render runs outside any transaction, between a read-only
 * payload build and a short write transaction that attaches the document — see
 * {@link ClaimFormPersistenceService}. Skips when the claim already has a pack, so a re-run never
 * creates a second one.</p>
 */
@Service
@Slf4j
public class ClaimFormService {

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

    /**
     * Renders the claim form and, when there is one, the rent statement, and attaches them to the claim.
     *
     * @param caseReference the case to generate for
     * @param finalAttempt true when the task will not be retried after this run: only then is the claim form
     *                     attached without a rent statement that cannot be generated
     */
    public void generateAndAttach(long caseReference, boolean finalAttempt) {
        Optional<ClaimFormPayload> payload = persistenceService.buildPayloadIfNotAttached(caseReference);
        if (payload.isEmpty()) {
            return;
        }

        String dmStoreUrl = null;
        String rentStatementUrl = null;
        try {
            dmStoreUrl = documentGenerator.generate(payload.get());
            rentStatementUrl = renderRentStatementIfAny(caseReference, finalAttempt);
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
            }
        } catch (Exception e) {
            deleteRenderedDocuments(caseReference, dmStoreUrl, rentStatementUrl);
            throw e;
        }
    }

    /**
     * Until the final attempt a failure to build or render the rent statement is rethrown so the task retries it
     * with the claim form, because once the claim form is attached nothing would try the statement again. On the
     * final attempt one error is logged, the failure is recorded in the claim activity log and the claim form
     * is attached alone.
     *
     * @return the rendered statement's document URL, or null when there is none
     */
    private String renderRentStatementIfAny(long caseReference, boolean finalAttempt) {
        try {
            Optional<RentStatementPayload> rentStatement = persistenceService.buildRentStatementPayload(caseReference);
            return rentStatement.isPresent() ? rentStatementGenerator.generate(rentStatement.get()) : null;
        } catch (RuntimeException e) {
            if (!finalAttempt) {
                throw e;
            }
            log.error("Rent statement not generated for case {} after the final attempt, "
                      + "attaching the claim form without it", caseReference, e);
            recordRentStatementFailure(caseReference, e);
            return null;
        }
    }

    private void recordRentStatementFailure(long caseReference, RuntimeException cause) {
        try {
            claimActivityLogService.logGenerationFailure(caseReference,
                GenerationDetails.forFailure(DocumentType.RENT_STATEMENT, cause, true));
        } catch (Exception e) {
            log.error("Failed to record rent statement generation failure for case {}", caseReference, e);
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
