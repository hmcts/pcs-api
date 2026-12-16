package uk.gov.hmcts.reform.pcs.ccd.entity;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.PossessionAlternativesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.RentArrearsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static jakarta.persistence.CascadeType.ALL;
import static jakarta.persistence.FetchType.LAZY;

/**
 * JPA Entity representing a claim in a case.
 */
@Entity
@Builder
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "claim")
public class ClaimEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "case_id")
    @JsonBackReference
    private PcsCaseEntity pcsCase;

    @Enumerated(EnumType.STRING)
    private ClaimantType claimantType;

    @Enumerated(EnumType.STRING)
    private ClaimMadeFor claimMadeFor;

    private String legalRepOrganisationName;

    private String claimTypeKey;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo againstTrespassers;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private YesOrNo dueToRentArrears;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo preActionProtocolFollowed;

    private String preActionProtocolIncompleteExplanation;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo mediationAttempted;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo settlementAttempted;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo claimantCircumstancesProvided;

    private String claimantCircumstances;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo additionalDefendants;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo defendantCircumstancesProvided;

    private String defendantCircumstances;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo additionalReasonsProvided;

    private String additionalReasons;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo underlesseeOrMortgagee;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo additionalUnderlesseesOrMortgagees;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo additionalDocsProvided;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo genAppExpected;

    @Enumerated(EnumType.STRING)
    private LanguageUsed languageUsed;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo energyPerformanceCertificateProvided;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo gasSafetyReportProvided;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo electricalInstallationConditionProvided;

    private String noEnergyPerformanceCertificateReason;

    private String noGasSafetyReportReason;

    private String noElectricalInstallationConditionReason;

    @OneToMany(fetch = LAZY, cascade = ALL, mappedBy = "claim")
    @Builder.Default
    @JsonManagedReference
    @OrderBy("rank ASC")
    private List<ClaimPartyEntity> claimParties = new ArrayList<>();

    @OneToMany(fetch = LAZY, cascade = ALL, mappedBy = "claim")
    @Builder.Default
    @JsonManagedReference
    private Set<ClaimGroundEntity> claimGrounds = new HashSet<>();

    @OneToMany(fetch = LAZY, cascade = ALL, mappedBy = "claim", orphanRemoval = true)
    @Builder.Default
    @JsonManagedReference
    private Set<ClaimUploadedDocumentChecklistEntity> uploadedDocumentChecklist = new HashSet<>();

    @OneToMany(fetch = LAZY, cascade = ALL, mappedBy = "claim")
    @Builder.Default
    @JsonManagedReference
    private List<ClaimDocumentEntity> claimDocuments = new ArrayList<>();

    @OneToOne(cascade = ALL, mappedBy = "claim", orphanRemoval = true)
    @JsonManagedReference
    private AsbProhibitedConductEntity asbProhibitedConductEntity;

    @OneToOne(cascade = ALL, mappedBy = "claim", orphanRemoval = true)
    @JsonManagedReference
    private PossessionAlternativesEntity possessionAlternativesEntity;

    @OneToOne(cascade = ALL, mappedBy = "claim", orphanRemoval = true)
    @JsonManagedReference
    private RentArrearsEntity rentArrears;

    @OneToOne(cascade = ALL, mappedBy = "claim", orphanRemoval = true)
    @JsonManagedReference
    private NoticeOfPossessionEntity noticeOfPossession;

    @OneToOne(cascade = ALL, mappedBy = "claim", orphanRemoval = true)
    @JsonManagedReference
    private StatementOfTruthEntity statementOfTruth;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo isExemptLandlord;

    @CreationTimestamp
    @Column(updatable = false, nullable = false)
    private LocalDateTime claimSubmittedDate;

    private LocalDateTime claimIssuedDate;

    @UpdateTimestamp
    private LocalDateTime lastModified;

    @Builder.Default
    @OneToMany(mappedBy = "claim", cascade = ALL, orphanRemoval = true)
    @JsonManagedReference
    private List<FeePaymentEntity> feePayments = new ArrayList<>();

    @JsonIgnore
    public boolean isCitizenClaim() {
        return pcsCase != null && pcsCase.isCitizenClaim();
    }

    @JsonIgnore
    public boolean isPrivateLandlordClaim() {
        return ClaimantType.isPrivateLandlord(claimantType);
    }

    /**
     * The claim fee payment made last, if there is one.
     */
    @JsonIgnore
    public Optional<FeePaymentEntity> latestClaimFeePayment() {
        if (feePayments == null) {
            return Optional.empty();
        }
        return feePayments.stream()
            .filter(feePayment -> feePayment.getPaymentCallbackHandlerType() == PaymentCallbackHandlerType.CLAIM)
            .max(Comparator.comparing(FeePaymentEntity::getId, Comparator.nullsLast(Integer::compareTo)));
    }

    public void addFeePayment(FeePaymentEntity feePayment) {
        feePayments.add(feePayment);
        feePayment.setClaim(this);
    }

    @OneToOne(cascade = ALL, orphanRemoval = true)
    @JoinColumn(name = "claim_form_document_id")
    private DocumentEntity claimFormDocument;

    public void setAsbProhibitedConductEntity(AsbProhibitedConductEntity asbProhibitedConductEntity) {
        if (this.asbProhibitedConductEntity != null) {
            this.asbProhibitedConductEntity.setClaim(null);
        }

        this.asbProhibitedConductEntity = asbProhibitedConductEntity;

        if (this.asbProhibitedConductEntity != null) {
            this.asbProhibitedConductEntity.setClaim(this);
        }
    }

    public void setPossessionAlternativesEntity(PossessionAlternativesEntity possessionAlternativesEntity) {
        if (this.possessionAlternativesEntity != null) {
            this.possessionAlternativesEntity.setClaim(null);
        }

        this.possessionAlternativesEntity = possessionAlternativesEntity;

        if (this.possessionAlternativesEntity != null) {
            this.possessionAlternativesEntity.setClaim(this);
        }
    }

    public void setRentArrears(RentArrearsEntity rentArrears) {
        if (this.rentArrears != null) {
            this.rentArrears.setClaim(null);
        }

        this.rentArrears = rentArrears;

        if (this.rentArrears != null) {
            this.rentArrears.setClaim(this);
        }
    }

    public void setNoticeOfPossession(NoticeOfPossessionEntity noticeOfPossession) {
        if (this.noticeOfPossession != null) {
            this.noticeOfPossession.setClaim(null);
        }

        this.noticeOfPossession = noticeOfPossession;

        if (this.noticeOfPossession != null) {
            this.noticeOfPossession.setClaim(this);
        }
    }

    public void setStatementOfTruth(StatementOfTruthEntity statementOfTruth) {
        if (this.statementOfTruth != null) {
            this.statementOfTruth.setClaim(null);
        }

        this.statementOfTruth = statementOfTruth;

        if (this.statementOfTruth != null) {
            this.statementOfTruth.setClaim(this);
        }
    }

    public void addParty(PartyEntity party, PartyRole partyRole) {
        addParty(party, partyRole, null);
    }

    public void addParty(PartyEntity party, PartyRole partyRole, PartyEntity actingForParty) {
        int rank = countNumberOfExistingPartiesWithRole(partyRole) + 1;
        // Dual-write the MRD entity_role_code key alongside the legacy role enum (transition fallback).
        // Per migration V066 the key now lives on party, not claim_party.
        party.setEntityRoleCodeKey(partyRole != null ? partyRole.getMrdKey() : null);

        ClaimPartyEntity claimPartyEntity = ClaimPartyEntity.builder()
            .rank(rank)
            .claim(this)
            .party(party)
            .role(partyRole)
            // The claimant type belongs to the claimant party; mirror the claim's claimant type as its MRD key.
            .claimantTypeKey(partyRole == PartyRole.CLAIMANT && claimantType != null ? claimantType.getMrdKey() : null)
            .actingForParty(actingForParty)
            .build();
        claimParties.add(claimPartyEntity);
        party.getClaimParties().add(claimPartyEntity);
    }

    public void addClaimGrounds(List<ClaimGroundEntity> grounds) {
        for (ClaimGroundEntity ground : grounds) {
            ground.setClaim(this);
            this.claimGrounds.add(ground);
        }
    }

    public void addUploadedDocumentChecklist(Set<ClaimUploadedDocumentChecklistEntity> checklistItems) {
        for (ClaimUploadedDocumentChecklistEntity checklistItem : checklistItems) {
            checklistItem.setClaim(this);
            this.uploadedDocumentChecklist.add(checklistItem);
        }
    }

    public void addClaimDocuments(List<DocumentEntity> documents) {

        for (DocumentEntity document : documents) {
            ClaimDocumentEntity claimDocument = ClaimDocumentEntity.builder()
                .claim(this)
                .document(document)
                .build();

            claimDocuments.add(claimDocument);
            document.getClaimDocuments().add(claimDocument);
        }
    }

    private int countNumberOfExistingPartiesWithRole(PartyRole partyRole) {
        return (int) claimParties.stream()
            .filter(claimPartyEntity -> claimPartyEntity.getRole().equals(partyRole))
            .count();
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public void setPcsCase(PcsCaseEntity pcsCase) {
        this.pcsCase = pcsCase;
    }

    public void setClaimantType(ClaimantType claimantType) {
        this.claimantType = claimantType;
    }

    public void setClaimTypeKey(String claimTypeKey) {
        this.claimTypeKey = claimTypeKey;
    }

    public void setAgainstTrespassers(VerticalYesNo againstTrespassers) {
        this.againstTrespassers = againstTrespassers;
    }

    public void setDueToRentArrears(YesOrNo dueToRentArrears) {
        this.dueToRentArrears = dueToRentArrears;
    }

    public void setPreActionProtocolFollowed(VerticalYesNo preActionProtocolFollowed) {
        this.preActionProtocolFollowed = preActionProtocolFollowed;
    }

    public void setPreActionProtocolIncompleteExplanation(String preActionProtocolIncompleteExplanation) {
        this.preActionProtocolIncompleteExplanation = preActionProtocolIncompleteExplanation;
    }

    public void setMediationAttempted(VerticalYesNo mediationAttempted) {
        this.mediationAttempted = mediationAttempted;
    }

    public void setSettlementAttempted(VerticalYesNo settlementAttempted) {
        this.settlementAttempted = settlementAttempted;
    }

    public void setClaimantCircumstancesProvided(VerticalYesNo claimantCircumstancesProvided) {
        this.claimantCircumstancesProvided = claimantCircumstancesProvided;
    }

    public void setClaimantCircumstances(String claimantCircumstances) {
        this.claimantCircumstances = claimantCircumstances;
    }

    public void setAdditionalDefendants(VerticalYesNo additionalDefendants) {
        this.additionalDefendants = additionalDefendants;
    }

    public void setDefendantCircumstancesProvided(VerticalYesNo defendantCircumstancesProvided) {
        this.defendantCircumstancesProvided = defendantCircumstancesProvided;
    }

    public void setDefendantCircumstances(String defendantCircumstances) {
        this.defendantCircumstances = defendantCircumstances;
    }

    public void setAdditionalReasonsProvided(VerticalYesNo additionalReasonsProvided) {
        this.additionalReasonsProvided = additionalReasonsProvided;
    }

    public void setAdditionalReasons(String additionalReasons) {
        this.additionalReasons = additionalReasons;
    }

    public void setUnderlesseeOrMortgagee(VerticalYesNo underlesseeOrMortgagee) {
        this.underlesseeOrMortgagee = underlesseeOrMortgagee;
    }

    public void setAdditionalUnderlesseesOrMortgagees(VerticalYesNo additionalUnderlesseesOrMortgagees) {
        this.additionalUnderlesseesOrMortgagees = additionalUnderlesseesOrMortgagees;
    }

    public void setAdditionalDocsProvided(VerticalYesNo additionalDocsProvided) {
        this.additionalDocsProvided = additionalDocsProvided;
    }

    public void setGenAppExpected(VerticalYesNo genAppExpected) {
        this.genAppExpected = genAppExpected;
    }

    public void setLanguageUsed(LanguageUsed languageUsed) {
        this.languageUsed = languageUsed;
    }

    public void setEnergyPerformanceCertificateProvided(VerticalYesNo energyPerformanceCertificateProvided) {
        this.energyPerformanceCertificateProvided = energyPerformanceCertificateProvided;
    }

    public void setGasSafetyReportProvided(VerticalYesNo gasSafetyReportProvided) {
        this.gasSafetyReportProvided = gasSafetyReportProvided;
    }

    public void setElectricalInstallationConditionProvided(VerticalYesNo electricalInstallationConditionProvided) {
        this.electricalInstallationConditionProvided = electricalInstallationConditionProvided;
    }

    public void setNoEnergyPerformanceCertificateReason(String noEnergyPerformanceCertificateReason) {
        this.noEnergyPerformanceCertificateReason = noEnergyPerformanceCertificateReason;
    }

    public void setNoGasSafetyReportReason(String noGasSafetyReportReason) {
        this.noGasSafetyReportReason = noGasSafetyReportReason;
    }

    public void setNoElectricalInstallationConditionReason(String noElectricalInstallationConditionReason) {
        this.noElectricalInstallationConditionReason = noElectricalInstallationConditionReason;
    }

    public void setClaimParties(List<ClaimPartyEntity> claimParties) {
        this.claimParties = claimParties;
    }

    public void setClaimGrounds(Set<ClaimGroundEntity> claimGrounds) {
        this.claimGrounds = claimGrounds;
    }

    public void setUploadedDocumentChecklist(Set<ClaimUploadedDocumentChecklistEntity> uploadedDocumentChecklist) {
        this.uploadedDocumentChecklist = uploadedDocumentChecklist;
    }

    public void setClaimDocuments(List<ClaimDocumentEntity> claimDocuments) {
        this.claimDocuments = claimDocuments;
    }

    public void setIsExemptLandlord(VerticalYesNo isExemptLandlord) {
        this.isExemptLandlord = isExemptLandlord;
    }

    public void setClaimSubmittedDate(LocalDateTime claimSubmittedDate) {
        this.claimSubmittedDate = claimSubmittedDate;
    }

    public void setClaimIssuedDate(LocalDateTime claimIssuedDate) {
        this.claimIssuedDate = claimIssuedDate;
    }

    public void setLastModified(LocalDateTime lastModified) {
        this.lastModified = lastModified;
    }

    public void setFeePayments(List<FeePaymentEntity> feePayments) {
        this.feePayments = feePayments;
    }

    public void setClaimFormDocument(DocumentEntity claimFormDocument) {
        this.claimFormDocument = claimFormDocument;
    }

    public void setClaimMadeFor(ClaimMadeFor claimMadeFor) {
        this.claimMadeFor = claimMadeFor;
    }

    public void setLegalRepOrganisationName(String legalRepOrganisationName) {
        this.legalRepOrganisationName = legalRepOrganisationName;
    }
}
