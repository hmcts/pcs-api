package uk.gov.hmcts.reform.pcs.ccd.entity;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.SoftDelete;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.listener.DocumentEntityListener;
import uk.gov.hmcts.reform.pcs.ccd.service.accesscode.AccessCodeLetterLanguage;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static jakarta.persistence.CascadeType.ALL;
import static jakarta.persistence.CascadeType.MERGE;
import static jakarta.persistence.CascadeType.PERSIST;
import static jakarta.persistence.FetchType.LAZY;

@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "document")
// Removing a document sets removed = true, and Hibernate leaves such rows out of every load: by id,
// by query and through the collections that hold them. The row stays for removal_reason and removed_at.
@SoftDelete(columnName = "removed")
@EntityListeners(DocumentEntityListener.class)
public class DocumentEntity {

    private static final Pattern DM_STORE_DOCUMENT_ID = Pattern.compile(
        "/documents/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})");
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "case_id")
    @JsonBackReference
    private PcsCaseEntity pcsCase;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "party_id")
    private PartyEntity party;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "general_application_id")
    private GenAppEntity generalApplication;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "defendant_response_id")
    private DefendantResponseEntity defendantResponse;

    private String url;

    private String fileName;

    private String binaryUrl;

    private String categoryId;

    // The DM Store document ID
    private UUID documentId;

    @Enumerated(EnumType.STRING)
    private DocumentType type;

    // Set only where the language is known for certain (access-code letters); null on older rows and uploads.
    @Enumerated(EnumType.STRING)
    private AccessCodeLetterLanguage language;

    private String contentType;

    private Long size;

    private String description;

    @CreationTimestamp
    private Instant submittedDate;

    private LocalDate issueDate;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "claim_id")
    private ClaimEntity claim;

    @OneToMany(fetch = LAZY, cascade = ALL, mappedBy = "document")
    @Builder.Default
    @JsonManagedReference
    private List<ClaimDocumentEntity> claimDocuments = new ArrayList<>();

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "enf_application_id")
    @JsonBackReference
    private EnforcementOrderEntity enfApplication;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "counter_claim_id")
    private CounterClaimEntity counterClaim;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "hearing_id")
    private HearingEntity hearing;

    @OneToMany(fetch = LAZY, cascade = {PERSIST, MERGE}, mappedBy = "document")
    @BatchSize(size = 50)
    @Builder.Default
    @JsonIgnore
    private List<DocumentTranslationEntity> translations = new ArrayList<>();

    private String removalReason;

    private LocalDateTime removedAt;

    /** Whether parties see the document only once a translation still pending arrives, as they do an order. */
    public boolean isWithheldForTranslation() {
        return translations.stream()
            .anyMatch(translation -> translation.isPending() && translation.isWithholdsSource());
    }

    @PrePersist
    void prePersist() {
        if (submittedDate == null) {
            submittedDate = Instant.now();
        }
        if (StringUtils.isBlank(categoryId)) {
            categoryId = CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId();
        }
        // Not every save path sets it, and the case bundle leaves out a document without one.
        if (documentId == null) {
            documentId = dmStoreDocumentId(url).orElse(null);
        }
    }

    /** The DM Store document id in a document URL, if it has one. */
    public static Optional<UUID> dmStoreDocumentId(String url) {
        Matcher matcher = DM_STORE_DOCUMENT_ID.matcher(String.valueOf(url));
        return matcher.find() ? Optional.of(UUID.fromString(matcher.group(1))) : Optional.empty();
    }
}
