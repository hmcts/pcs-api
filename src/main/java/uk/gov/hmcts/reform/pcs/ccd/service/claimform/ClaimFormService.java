package uk.gov.hmcts.reform.pcs.ccd.service.claimform;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.document.model.claimform.ClaimFormPayload;
import uk.gov.hmcts.reform.pcs.document.model.rentstatement.RentStatementPayload;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Generates the claim form and attaches it to the claim, where it shows under "Statements of case".
 * For a citizen claim whose proof of arrears is the rent statement created in the journey, the rent statement
 * is rendered too and attached in the same system event. The rent statement is best effort: if it cannot be
 * built or rendered the claim form is still attached on its own, and the failure is logged.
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
    private final SystemEventExecutor systemEventExecutor;

    public ClaimFormService(ClaimFormPersistenceService persistenceService,
                            ClaimFormDocumentGenerator documentGenerator,
                            RentStatementDocumentGenerator rentStatementGenerator,
                            DocumentImportService documentImportService,
                            SystemEventExecutor systemEventExecutor) {
        this.persistenceService = persistenceService;
        this.documentGenerator = documentGenerator;
        this.rentStatementGenerator = rentStatementGenerator;
        this.documentImportService = documentImportService;
        this.systemEventExecutor = systemEventExecutor;
    }

    public void generateAndAttach(long caseReference) {
        Optional<ClaimFormPayload> payload = persistenceService.buildPayloadIfNotAttached(caseReference);
        if (payload.isEmpty()) {
            return;
        }

        String dmStoreUrl = documentGenerator.generate(payload.get());
        String rentStatementUrl = renderRentStatementIfAny(caseReference);
        try {
            AtomicBoolean attached = new AtomicBoolean();
            systemEventExecutor.execute(caseReference, UUID.randomUUID(), context -> {
                attached.set(persistenceService.attach(caseReference, dmStoreUrl, rentStatementUrl));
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
     * The rent statement is a soft failure: when its payload cannot be built or it cannot be rendered, one error
     * is logged and the claim form is attached alone, so a statement problem never blocks the claim form.
     *
     * @return the rendered statement's document URL, or null when there is none
     */
    private String renderRentStatementIfAny(long caseReference) {
        try {
            Optional<RentStatementPayload> rentStatement = persistenceService.buildRentStatementPayload(caseReference);
            return rentStatement.isPresent() ? rentStatementGenerator.generate(rentStatement.get()) : null;
        } catch (RuntimeException e) {
            log.error("Rent statement not generated for case {}, attaching the claim form without it",
                      caseReference, e);
            return null;
        }
    }

    private void deleteRenderedDocuments(long caseReference, String claimFormUrl, String rentStatementUrl) {
        deleteOrphanedDocument(caseReference, claimFormUrl);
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
