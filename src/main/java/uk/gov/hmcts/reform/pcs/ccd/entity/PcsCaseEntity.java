package uk.gov.hmcts.reform.pcs.ccd.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.entity.breathingspace.BreathingSpaceEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.notify.entities.CaseNotification;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanEntity;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static jakarta.persistence.CascadeType.ALL;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(name = "pcs_case")
@Setter
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PcsCaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private Long caseReference;

    @OneToOne(cascade = ALL,orphanRemoval = true)
    private AddressEntity propertyAddress;

    @Enumerated(EnumType.STRING)
    private LegislativeCountry legislativeCountry;


    @Enumerated(EnumType.STRING)
    @Column(name = "claimant_type")
    private ClaimantType claimantType;

    private Integer caseManagementLocation;
    private Integer baseLocation;

    private Boolean preActionProtocolCompleted;

    @OneToOne(mappedBy = "pcsCase", cascade = ALL, orphanRemoval = true)
    @JsonManagedReference
    private TenancyLicenceEntity tenancyLicence;

    @OneToMany(mappedBy = "pcsCase", fetch = LAZY, cascade = ALL)
    @Builder.Default
    @JsonManagedReference
    private Set<PartyEntity> parties = new HashSet<>();

    @OneToMany(mappedBy = "pcsCase", fetch = LAZY, cascade = ALL)
    @Builder.Default
    @JsonManagedReference
    private List<ClaimEntity> claims = new ArrayList<>();

    @OneToMany(mappedBy = "pcsCase", fetch = LAZY, cascade = ALL)
    @Builder.Default
    @JsonManagedReference
    private Set<EnforcementApplicationEntity> enforcementApplications = new HashSet<>();

    @OneToMany(mappedBy = "pcsCase", fetch = LAZY, cascade = ALL)
    @Builder.Default
    @JsonManagedReference
    private List<CaseNoteEntity> caseNotes = new ArrayList<>();

    @OneToMany(mappedBy = "pcsCase", fetch = LAZY, cascade = ALL)
    @Builder.Default
    @JsonManagedReference
    private List<CaseMessageEntity> messages = new ArrayList<>();

    @OneToMany(mappedBy = "pcsCase", fetch = LAZY, cascade = ALL)
    @Builder.Default
    @JsonManagedReference
    private List<JudicialNoteEntity> judicialNotes = new ArrayList<>();

    @OneToMany(mappedBy = "pcsCase", fetch = LAZY, cascade = ALL)
    @Builder.Default
    @JsonManagedReference
    private List<CaseReviewDateEntity> reviewDates = new ArrayList<>();

    @OneToMany(mappedBy = "pcsCase", fetch = LAZY, cascade = ALL)
    @Builder.Default
    @JsonManagedReference
    @OrderBy("rank ASC")
    private Set<GenAppEntity> genApps = new HashSet<>();

    @OneToMany(mappedBy = "pcsCase", fetch = LAZY, cascade = ALL)
    @Builder.Default
    @JsonManagedReference
    private List<DefendantResponseEntity> defendantResponses = new ArrayList<>();

    @OneToMany(mappedBy = "pcsCase", fetch = LAZY, cascade = ALL)
    @Builder.Default
    @JsonManagedReference
    private Set<BreathingSpaceEntity> breathingSpaces = new HashSet<>();


    @OneToMany(mappedBy = "pcsCase", fetch = LAZY, cascade = ALL, orphanRemoval = true)
    @Builder.Default
    @JsonManagedReference
    private List<DocumentEntity> documents = new ArrayList<>();

    @OneToMany(mappedBy = "pcsCase", fetch = LAZY, cascade = ALL)
    @Builder.Default
    @JsonManagedReference
    private List<CounterClaimEntity> counterClaims = new ArrayList<>();

    @OneToMany(mappedBy = "pcsCase",
        cascade = ALL,
        orphanRemoval = true)
    @Builder.Default
    private List<CaseLinkEntity> caseLinks = new ArrayList<>();

    @OneToMany(mappedBy = "pcsCase", fetch = LAZY, cascade = ALL)
    @Builder.Default
    @JsonManagedReference
    private List<HearingEntity> hearings = new ArrayList<>();

    // Loaded with the case by PcsCaseRepository, so a case with no scan costs no extra query.
    @OneToMany(mappedBy = "pcsCase", fetch = LAZY)
    @Builder.Default
    @JsonIgnore
    private Set<PaperScanEntity> paperScans = new HashSet<>();

    private Integer regionId;

    @OneToMany(mappedBy = "pcsCase", cascade = ALL, orphanRemoval = true)
    @Builder.Default
    private List<CaseFlagEntity> caseFlags = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    private String caseTypeKey;

    private String caseSubtypeKey;

    @UpdateTimestamp
    private LocalDateTime lastModifiedDatetime;

    @OneToMany(mappedBy = "pcsCase", fetch = LAZY, cascade = ALL)
    @Builder.Default
    @JsonManagedReference
    private List<CaseNotification> caseNotifications = new ArrayList<>();

    public ClaimEntity getMainClaim() {
        return !claims.isEmpty() ? claims.getFirst() : null;
    }

    public void setTenancyLicence(TenancyLicenceEntity tenancyLicence) {
        if (this.tenancyLicence != null) {
            this.tenancyLicence.setPcsCase(null);
        }

        this.tenancyLicence = tenancyLicence;

        if (this.tenancyLicence != null) {
            this.tenancyLicence.setPcsCase(this);
        }
    }

    public void addClaim(ClaimEntity claim) {
        claims.add(claim);
        claim.setPcsCase(this);
    }

    /** The case's general application with the id, if it has one. */
    public Optional<GenAppEntity> findGenApp(UUID genAppId) {
        return genApps.stream().filter(genApp -> genApp.getId().equals(genAppId)).findFirst();
    }

    public void addGenApp(GenAppEntity genApp) {
        int rank = genApps.size() + 1;
        genApp.setRank(rank);
        genApps.add(genApp);
        genApp.setPcsCase(this);
    }

    /**
     * Whether the claimant made the claim themselves: its creator signed in with their own IDAM account and has
     * no organisation. A legal representative's claim is created for their organisation.
     */
    @JsonIgnore
    public boolean isCitizenClaim() {
        return parties != null && parties.stream()
            .filter(PartyEntity::isClaimCreator)
            .anyMatch(creator -> StringUtils.isNotBlank(creator.getIdamId())
                && StringUtils.isBlank(creator.getOrganisationId()));
    }

    public void addParty(PartyEntity party) {
        parties.add(party);
        party.setPcsCase(this);
    }

    public void addDocuments(List<DocumentEntity> documents) {
        for (DocumentEntity document : documents) {
            addDocument(document);
        }
    }

    public void addDocument(DocumentEntity document) {
        documents.add(document);
        document.setPcsCase(this);
    }

    public void addDefendantResponse(DefendantResponseEntity defendantResponse) {
        defendantResponses.add(defendantResponse);
        defendantResponse.setPcsCase(this);
    }

    public void addCounterClaim(CounterClaimEntity counterClaim) {
        int rank = counterClaims.size() + 1;
        counterClaim.setRank(rank);
        counterClaims.add(counterClaim);
        counterClaim.setPcsCase(this);
    }

    public void assignCounterClaimRank(CounterClaimEntity counterClaim) {
        if (counterClaim.getRank() == null) {
            int index = counterClaims.indexOf(counterClaim);
            counterClaim.setRank(index >= 0 ? index + 1 : counterClaims.size() + 1);
        }
    }

    public void addCaseNote(CaseNoteEntity caseNote) {
        caseNotes.add(caseNote);
        caseNote.setPcsCase(this);
    }

    public void addMessage(CaseMessageEntity message) {
        messages.add(message);
        message.setPcsCase(this);
    }

    public void addJudicialNote(JudicialNoteEntity judicialNote) {
        judicialNotes.add(judicialNote);
        judicialNote.setPcsCase(this);
    }

    public void addCaseReviewDate(CaseReviewDateEntity reviewDate) {
        int reviewDateNumber = reviewDates.size() + 1;
        reviewDate.setReviewDateNumber(reviewDateNumber);
        reviewDates.add(reviewDate);
        reviewDate.setPcsCase(this);
    }

    public void addHearing(HearingEntity hearing) {
        hearings.add(hearing);
        hearing.setPcsCase(this);
    }

}
