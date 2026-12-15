package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class HeldDocumentTest {

    @Test
    @DisplayName("A held document is listed by its id and file name, and sorted by its category and submitted date")
    void shouldListDocumentByIdAndFileName() {
        Instant submitted = Instant.parse("2026-10-29T12:00:00Z");
        DocumentEntity document = DocumentEntity.builder()
            .id(UUID.randomUUID())
            .fileName("Claim form.pdf")
            .categoryId(CaseFileCategory.STATEMENTS_OF_CASE.getId())
            .submittedDate(submitted)
            .build();

        HeldDocument heldDocument = new HeldDocument(HeldPackType.CLAIM, document);

        assertThat(heldDocument.type()).isEqualTo(HeldPackType.CLAIM);
        assertThat(heldDocument.code()).isEqualTo(document.getId().toString());
        assertThat(heldDocument.label()).isEqualTo("Claim form.pdf");
        assertThat(heldDocument.categoryId()).isEqualTo(CaseFileCategory.STATEMENTS_OF_CASE.getId());
        assertThat(heldDocument.submittedDate()).isEqualTo(submitted);
    }
}
