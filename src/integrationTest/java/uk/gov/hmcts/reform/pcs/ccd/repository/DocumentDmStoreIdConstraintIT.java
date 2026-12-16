package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@PcsCcdEventTest
@Transactional
@DisplayName("Document DM Store id")
class DocumentDmStoreIdConstraintIT extends AbstractPostgresContainerIT {

    @Autowired
    private PcsCaseRepository pcsCaseRepository;

    @Autowired
    private DocumentRepository documentRepository;

    @Test
    @DisplayName("rejects a second row for a DM Store file already recorded on another case")
    void rejectsSameFileOnAnotherCase() {
        UUID dmStoreId = UUID.randomUUID();
        pcsCaseRepository.saveAndFlush(caseWith(1781000000000601L, document(dmStoreId, "rent statement.pdf")));

        PcsCaseEntity otherCase = caseWith(1781000000000602L, document(dmStoreId, "rent statement.pdf"));

        assertThatThrownBy(() -> pcsCaseRepository.saveAndFlush(otherCase))
            .isInstanceOf(DataIntegrityViolationException.class)
            .hasMessageContaining("uq_document_document_id");
    }

    @Test
    @DisplayName("rejects the same DM Store file twice on one case")
    void rejectsSameFileTwiceOnOneCase() {
        UUID dmStoreId = UUID.randomUUID();
        PcsCaseEntity pcsCase = caseWith(1781000000000603L,
            document(dmStoreId, "witness statement.pdf"),
            document(dmStoreId, "witness statement.pdf"));

        assertThatThrownBy(() -> pcsCaseRepository.saveAndFlush(pcsCase))
            .isInstanceOf(DataIntegrityViolationException.class)
            .hasMessageContaining("uq_document_document_id");
    }

    @Test
    @DisplayName("records each distinct DM Store file")
    void recordsDistinctFiles() {
        PcsCaseEntity pcsCase = pcsCaseRepository.saveAndFlush(caseWith(1781000000000604L,
            document(UUID.randomUUID(), "tenancy.pdf"),
            document(UUID.randomUUID(), "tenancy.pdf")));

        assertThat(pcsCase.getDocuments())
            .extracting(DocumentEntity::getId)
            .allSatisfy(id -> assertThat(documentRepository.findById(id)).isPresent());
    }

    private static PcsCaseEntity caseWith(long caseReference, DocumentEntity... documents) {
        PcsCaseEntity pcsCase = new PcsCaseEntity();
        pcsCase.setCaseReference(caseReference);
        for (DocumentEntity document : documents) {
            pcsCase.addDocument(document);
        }
        return pcsCase;
    }

    // The DM Store id is taken from the URL on save.
    private static DocumentEntity document(UUID dmStoreId, String fileName) {
        return DocumentEntity.builder()
            .fileName(fileName)
            .url("http://dm-store/documents/" + dmStoreId)
            .build();
    }
}
