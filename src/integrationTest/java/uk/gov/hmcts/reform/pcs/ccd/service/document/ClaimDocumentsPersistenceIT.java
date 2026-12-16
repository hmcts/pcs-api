package uk.gov.hmcts.reform.pcs.ccd.service.document;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.EvidenceDocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.EvidenceOfDefendants;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.WarrantOfRestitutionDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@PcsCcdEventTest
@DisplayName("Claim and enforcement documents persistence")
class ClaimDocumentsPersistenceIT extends AbstractPostgresContainerIT {

    @Autowired
    private DocumentService documentService;
    @Autowired
    private PcsCaseRepository pcsCaseRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("saves claim documents against their case")
    void savesClaimDocumentsAgainstTheirCase() {
        long caseReference = 1781000000000401L;
        PcsCaseEntity newCase = new PcsCaseEntity();
        newCase.setCaseReference(caseReference);
        pcsCaseRepository.saveAndFlush(newCase);
        UUID storeId = UUID.randomUUID();
        PCSCase claim = PCSCase.builder()
            .rentArrears(RentArrearsSection.builder()
                .statementDocuments(List.of(ListValue.<Document>builder()
                    .value(document(storeId, "rent.pdf"))
                    .build()))
                .build())
            .build();

        // As PcsCaseService.createMainClaimOnCase does on claim submission.
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
            List<DocumentEntity> documents = documentService.createAllDocuments(claim, pcsCase);
            pcsCase.addDocuments(documents);
            pcsCaseRepository.saveAndFlush(pcsCase);
        });

        assertThat(documentsOnCase(caseReference)).isEqualTo(1);
    }

    @Test
    @DisplayName("saves warrant of restitution documents against their case")
    void savesWarrantOfRestitutionDocumentsAgainstTheirCase() {
        long caseReference = 1781000000000402L;
        PcsCaseEntity newCase = new PcsCaseEntity();
        newCase.setCaseReference(caseReference);
        pcsCaseRepository.saveAndFlush(newCase);
        UUID storeId = UUID.randomUUID();
        EnforcementOrder enforcementOrder = EnforcementOrder.builder()
            .warrantOfRestitutionDetails(WarrantOfRestitutionDetails.builder()
                .additionalDocuments(List.of(ListValue.<EvidenceOfDefendants>builder()
                    .value(EvidenceOfDefendants.builder()
                        .documentType(EvidenceDocumentType.PHOTOGRAPHIC_EVIDENCE)
                        .document(document(storeId, "photo.jpg"))
                        .build())
                    .build()))
                .build())
            .build();

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
            documentService.createAllDocuments(enforcementOrder, pcsCase);
            pcsCaseRepository.flush();
        });

        assertThat(documentsOnCase(caseReference)).isEqualTo(1);
    }

    private static Document document(UUID storeId, String filename) {
        return Document.builder()
            .url("http://dm-store/documents/" + storeId)
            .binaryUrl("http://dm-store/documents/" + storeId + "/binary")
            .filename(filename)
            .build();
    }

    private Integer documentsOnCase(long caseReference) {
        return jdbc.queryForObject(
            "select count(*) from document d join pcs_case c on c.id = d.case_id where c.case_reference = ?",
            Integer.class, caseReference);
    }
}
