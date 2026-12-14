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

import static jakarta.persistence.FetchType.LAZY;

/**
 * A translation on a case: of one of its documents, or of something not on the case that it describes. Pending from
 * its request until the translated document arrives, unless it is cancelled; an upload nobody requested is translated
 * as it is made. Each pending one has its own Work Allocation task, which carries its id.
 */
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

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "case_id")
    private PcsCaseEntity pcsCase;

    // Not lazy: Hibernate maps a to-one link to a soft-deleted entity eagerly.
    @ManyToOne
    @JoinColumn(name = "document_id")
    private DocumentEntity document;

    /** What was translated, when it is not one of the case's documents. */
    private String sourceDescription;

    @Enumerated(EnumType.STRING)
    private LanguageUsed fromLanguage;

    @Enumerated(EnumType.STRING)
    private LanguageUsed toLanguage;

    /** Whether parties see the source only once it is translated, as they do an order. */
    private boolean withholdsSource;

    // An id, not a link, which would read as null, and so as pending, once the translated document is removed.
    private UUID translatedDocumentId;

    private Instant requestedAt;

    private Instant translatedAt;

    private Instant cancelledAt;

    public boolean isPending() {
        return translatedDocumentId == null && cancelledAt == null;
    }

    /** What the translation is of, as staff know it: the document's name, or the description. */
    public String sourceName() {
        return document == null ? sourceDescription : document.getFileName();
    }
}
