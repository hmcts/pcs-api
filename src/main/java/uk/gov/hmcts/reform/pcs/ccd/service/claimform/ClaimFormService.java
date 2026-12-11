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

/**
 * Generates the claim form and attaches it to the claim, where it shows under "Statements of case".
 * For a citizen claim whose proof of arrears is the rent statement created in the journey, the rent statement
 * is rendered too and attached in the same system event, so the two land or fail together.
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

        Optional<RentStatementPayload> rentStatement = persistenceService.buildRentStatementPayload(caseReference);

        String dmStoreUrl = documentGenerator.generate(payload.get());
        String rentStatementUrl = null;
        try {
            if (rentStatement.isPresent()) {
                rentStatementUrl = rentStatementGenerator.generate(rentStatement.get());
            }
            String statementUrl = rentStatementUrl;
            systemEventExecutor.execute(caseReference, UUID.randomUUID(), context -> {
                persistenceService.attach(caseReference, dmStoreUrl, statementUrl);
                return SystemEventResult.withoutStateTransition("claimFormGenerated", "Claim form generated");
            });
        } catch (Exception e) {
            deleteOrphanedDocument(caseReference, dmStoreUrl);
            if (rentStatementUrl != null) {
                deleteOrphanedDocument(caseReference, rentStatementUrl);
            }
            throw e;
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
