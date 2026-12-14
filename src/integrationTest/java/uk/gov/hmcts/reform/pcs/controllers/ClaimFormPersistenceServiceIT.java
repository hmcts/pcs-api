package uk.gov.hmcts.reform.pcs.controllers;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.ccd.client.CaseAssignmentApi;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimDocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimActivityLogService;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormPersistenceService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.idam.IdamUserInfoApi;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * Proves the scheduler's discovery invariant: the claim form document and its DOCUMENTS_CREATED activity-log
 * row are written in one transaction, so a committed document can never exist without its discovery row (and
 * the sweep can never miss a case that has documents).
 */
@PcsCcdEventTest
@DisplayName("Claim form generation - document and DOCUMENTS_CREATED are written atomically")
class ClaimFormPersistenceServiceIT extends AbstractPostgresContainerIT {

    private static final String RENT_STATEMENT_URL = "http://dm-store/documents/22222222-2222-2222-2222-222222222222";
    private static final String DM_STORE_URL = "http://dm-store/documents/11111111-1111-1111-1111-111111111111";

    @Autowired
    private ClaimFormPersistenceService claimFormPersistenceService;
    @Autowired
    private CaseCreationHelper caseCreationHelper;
    @Autowired
    private ClaimRepository claimRepository;
    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private DocumentImportService documentImportService;
    @Autowired
    private ClaimActivityLogService claimActivityLogService;
    @Autowired
    private IdamUserInfoApi idamUserInfoApi;
    @Autowired
    private CaseAssignmentApi caseAssignmentApi;

    @Test
    @DisplayName("rolls back the attached document when the DOCUMENTS_CREATED write fails")
    void documentRolledBackWhenActivityLogWriteFails() {
        long caseReference = 1781000000000011L;
        final PcsCaseEntity caseEntity = caseCreationHelper.createTestCaseWithParty(
            caseReference, UUID.randomUUID().toString(), PartyRole.CLAIMANT);
        doReturn(importedDocument(caseEntity)).when(documentImportService)
            .addDocumentToCase(eq(caseReference), anyString(), any());
        doThrow(new RuntimeException("activity log write failed"))
            .when(claimActivityLogService).logGenerationSuccess(caseReference);

        assertThrows(RuntimeException.class, () -> claimFormPersistenceService.attach(caseReference, DM_STORE_URL));

        UUID claimId = caseEntity.getClaims().getFirst().getId();
        assertThat(claimRepository.findById(claimId).orElseThrow().getClaimFormDocument())
            .as("the document write must roll back with the failed activity-log write")
            .isNull();
    }

    @Test
    @DisplayName("attaches the document and records generation success in the same unit")
    void attachesDocumentAndRecordsGenerationSuccess() {
        long caseReference = 1781000000000012L;
        final PcsCaseEntity caseEntity = caseCreationHelper.createTestCaseWithParty(
            caseReference, UUID.randomUUID().toString(), PartyRole.CLAIMANT);
        doReturn(importedDocument(caseEntity)).when(documentImportService)
            .addDocumentToCase(eq(caseReference), anyString(), any());

        claimFormPersistenceService.attach(caseReference, DM_STORE_URL);

        UUID claimId = caseEntity.getClaims().getFirst().getId();
        assertThat(claimRepository.findById(claimId).orElseThrow().getClaimFormDocument())
            .isNotNull()
            .extracting(DocumentEntity::getCategoryId)
            .isEqualTo(CaseFileCategory.STATEMENTS_OF_CASE.getId());
        verify(claimActivityLogService).logGenerationSuccess(caseReference);
    }

    @Test
    @DisplayName("attaches the claim form and the rent statement together, the statement as a claim document")
    void attachesTheRentStatementAsARentStatementClaimDocument() {
        long caseReference = 1781000000000013L;
        final PcsCaseEntity caseEntity = caseCreationHelper.createTestCaseWithParty(
            caseReference, UUID.randomUUID().toString(), PartyRole.CLAIMANT);
        doReturn(importedDocument(caseEntity)).when(documentImportService)
            .addDocumentToCase(eq(caseReference), eq(DM_STORE_URL), any());
        doReturn(importedDocument(caseEntity)).when(documentImportService)
            .addDocumentToCase(eq(caseReference), eq(RENT_STATEMENT_URL), any());

        claimFormPersistenceService.attach(caseReference, DM_STORE_URL, RENT_STATEMENT_URL);

        UUID claimId = caseEntity.getClaims().getFirst().getId();
        transactionTemplate.executeWithoutResult(status -> {
            ClaimEntity claim = claimRepository.findById(claimId).orElseThrow();
            assertThat(claim.getClaimFormDocument()).isNotNull();
            assertThat(claim.getClaimDocuments()).singleElement()
                .extracting(ClaimDocumentEntity::getDocument)
                .satisfies(document -> {
                    assertThat(document.getType()).isEqualTo(DocumentType.RENT_STATEMENT);
                    assertThat(document.getDocumentId()).isNotNull();
                    assertThat(document.getClaim().getId()).isEqualTo(claimId);
                });
        });
        verify(claimActivityLogService).logGenerationSuccess(caseReference);
    }

    @Test
    @DisplayName("rolls back the claim form and the rent statement together when the DOCUMENTS_CREATED write fails")
    void bothDocumentsRolledBackWhenActivityLogWriteFails() {
        long caseReference = 1781000000000014L;
        final PcsCaseEntity caseEntity = caseCreationHelper.createTestCaseWithParty(
            caseReference, UUID.randomUUID().toString(), PartyRole.CLAIMANT);
        doReturn(importedDocument(caseEntity)).when(documentImportService)
            .addDocumentToCase(eq(caseReference), anyString(), any());
        doThrow(new RuntimeException("activity log write failed"))
            .when(claimActivityLogService).logGenerationSuccess(caseReference);

        assertThrows(RuntimeException.class,
            () -> claimFormPersistenceService.attach(caseReference, DM_STORE_URL, RENT_STATEMENT_URL));

        UUID claimId = caseEntity.getClaims().getFirst().getId();
        transactionTemplate.executeWithoutResult(status -> {
            ClaimEntity claim = claimRepository.findById(claimId).orElseThrow();
            assertThat(claim.getClaimFormDocument()).isNull();
            assertThat(claim.getClaimDocuments()).isEmpty();
        });
    }

    private static DocumentEntity importedDocument(PcsCaseEntity pcsCase) {
        UUID documentId = UUID.randomUUID();
        return DocumentEntity.builder()
            .pcsCase(pcsCase)
            .documentId(documentId)
            .url("http://dm-store/documents/" + documentId)
            .categoryId(CaseFileCategory.STATEMENTS_OF_CASE.getId())
            .build();
    }
}
