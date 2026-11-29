package uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.entity.BailiffNoteEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EnforcementApplicationEntityTest {

    private EnforcementApplicationEntity underTest;

    @BeforeEach
    void setUp() {
        underTest = new EnforcementApplicationEntity();
    }

    @Test
    void addedDocumentsBelongToTheEnforcementsCase() {
        PcsCaseEntity pcsCase = new PcsCaseEntity();
        underTest.setPcsCase(pcsCase);
        DocumentEntity document = new DocumentEntity();

        underTest.addDocuments(List.of(document));

        assertThat(document.getEnfApplication()).isSameAs(underTest);
        assertThat(document.getPcsCase()).isSameAs(pcsCase);
        assertThat(underTest.getDocuments()).containsExactly(document);
    }

    @Test
    void keepsADocumentsCaseWhenAlreadySet() {
        PcsCaseEntity documentCase = new PcsCaseEntity();
        underTest.setPcsCase(new PcsCaseEntity());
        DocumentEntity document = DocumentEntity.builder().pcsCase(documentCase).build();

        underTest.addDocuments(List.of(document));

        assertThat(document.getPcsCase()).isSameAs(documentCase);
    }

    @Test
    void shouldUpdateCaseOnTenancyLicenceWhenSet() {
        // Given
        BailiffNoteEntity bailiffNote1 = BailiffNoteEntity.builder().build();
        BailiffNoteEntity bailiffNote2 = BailiffNoteEntity.builder().build();

        // When
        underTest.addBailiffNote(bailiffNote1);
        underTest.addBailiffNote(bailiffNote2);

        // Then
        assertThat(underTest.getBailiffNotes()).containsExactly(bailiffNote1, bailiffNote2);
        assertThat(bailiffNote1.getEnforcementApplication()).isEqualTo(underTest);
        assertThat(bailiffNote2.getEnforcementApplication()).isEqualTo(underTest);
    }
}
