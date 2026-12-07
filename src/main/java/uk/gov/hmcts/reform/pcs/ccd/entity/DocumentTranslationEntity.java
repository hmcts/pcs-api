package uk.gov.hmcts.reform.pcs.ccd.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;

import java.time.Instant;
import java.util.UUID;

/** A document to be translated, pending until the translated document arrives. */
@Entity
@Table(name = "document_translation")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentTranslationEntity {

    @Id
    private UUID id;

    // Not lazy: Hibernate maps a to-one link to a soft-deleted entity eagerly.
    @ManyToOne
    @JoinColumn(name = "document_id")
    private DocumentEntity document;

    @Enumerated(EnumType.STRING)
    private LanguageUsed fromLanguage;

    @Enumerated(EnumType.STRING)
    private LanguageUsed toLanguage;

    // An id, not a link, which would read as null, and so as pending, once the translated document is removed.
    private UUID translatedDocumentId;

    private Instant requestedAt;

    private Instant translatedAt;

    public boolean isPending() {
        return translatedDocumentId == null;
    }
}
