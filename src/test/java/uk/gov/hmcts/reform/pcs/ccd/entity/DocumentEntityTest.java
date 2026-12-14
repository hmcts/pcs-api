package uk.gov.hmcts.reform.pcs.ccd.entity;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentEntityTest {

    @Test
    void shouldSetSubmittedDateWhenMissingBeforePersist() {
        DocumentEntity entity = DocumentEntity.builder().build();

        entity.prePersist();

        assertThat(entity.getSubmittedDate()).isNotNull();
    }

    @Test
    void shouldNotOverwriteSubmittedDateWhenAlreadySet() {
        Instant existingDate = Instant.parse("2026-05-14T10:15:30Z");
        DocumentEntity entity = DocumentEntity.builder().submittedDate(existingDate).build();

        entity.prePersist();

        assertThat(entity.getSubmittedDate()).isEqualTo(existingDate);
    }

    @Test
    void shouldDefaultCategoryIdWhenMissingBeforePersist() {
        DocumentEntity entity = DocumentEntity.builder().build();

        entity.prePersist();

        assertThat(entity.getCategoryId()).isEqualTo(CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId());
    }

    @Test
    void shouldNotOverwriteCategoryIdWhenAlreadySet() {
        DocumentEntity entity = DocumentEntity.builder()
            .categoryId(CaseFileCategory.PROPERTY_DOCUMENTS.getId())
            .build();

        entity.prePersist();

        assertThat(entity.getCategoryId()).isEqualTo(CaseFileCategory.PROPERTY_DOCUMENTS.getId());
    }

    @Test
    void shouldTakeDocumentIdFromUrlWhenMissingBeforePersist() {
        UUID documentId = UUID.fromString("16b2bed8-2c9a-4b4f-b3f6-c45ec6f85ff2");
        DocumentEntity entity = DocumentEntity.builder()
            .url("http://dm-store-aat.service.core-compute-aat.internal/documents/" + documentId)
            .build();

        entity.prePersist();

        assertThat(entity.getDocumentId()).isEqualTo(documentId);
    }

    @Test
    void shouldNotOverwriteDocumentIdWhenAlreadySet() {
        UUID documentId = UUID.randomUUID();
        DocumentEntity entity = DocumentEntity.builder()
            .documentId(documentId)
            .url("http://dm-store/documents/" + UUID.randomUUID())
            .build();

        entity.prePersist();

        assertThat(entity.getDocumentId()).isEqualTo(documentId);
    }

    @Test
    void shouldLeaveDocumentIdEmptyWhenUrlHasNone() {
        DocumentEntity entity = DocumentEntity.builder().url("https://example.com/not-a-dm-store-url").build();

        entity.prePersist();

        assertThat(entity.getDocumentId()).isNull();
    }
}
