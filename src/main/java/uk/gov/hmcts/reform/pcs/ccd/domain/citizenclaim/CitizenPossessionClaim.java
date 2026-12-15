package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.Flags;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.HasDraftVersion;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.UploadedDocumentChecklistType;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

@Builder(toBuilder = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CitizenPossessionClaim implements HasDraftVersion {

    private AddressUK propertyAddress;

    private CitizenClaimEligibility eligibility;

    private ClientClaimantDetails claimant;

    private List<ListValue<DefendantDetails>> defendants;

    private VerticalYesNo additionalDefendants;

    private VerticalYesNo hasAdditionalClaimants;

    // The claimants claiming alongside the claimant; kept only when hasAdditionalClaimants is YES
    private List<ListValue<AdditionalClaimantDetails>> additionalClaimants;

    // Draft only: the frontend's record of the claimant confirming there are no more claimants
    private VerticalYesNo additionalClaimantsConfirmed;

    // Draft only: the frontend's record of the claimant confirming there are no more defendants
    private VerticalYesNo defendantsConfirmed;

    // England only. Unwrapped with the case data's prefix: these types name their members in UpperCamelCase, which a
    // nested complex field would not match in the definition
    @JsonUnwrapped(prefix = "tenancy_")
    private TenancyLicenceDetails tenancyLicenceDetails;

    // Wales only
    private OccupationLicenceDetailsWales occupationLicenceDetailsWales;

    private CitizenClaimTenancy tenancy;

    private CitizenClaimGrounds grounds;

    // England only
    private YesOrNo noticeServed;

    // England only
    private String noticeNotServedReason;

    // Wales only
    @JsonUnwrapped(prefix = "wales")
    private WalesNoticeDetails walesNoticeDetails;

    @JsonUnwrapped(prefix = "notice_")
    private NoticeServedDetails noticeServedDetails;

    private CitizenClaimRentArrears rentArrears;

    private ClaimantCircumstances claimantCircumstances;

    private DefendantCircumstances defendantCircumstances;

    // Draft only: the frontend's record that Save and continue was pressed on each circumstances page, so an empty
    // answer still counts as answered. Not read when the claim is submitted.
    private VerticalYesNo claimantCircumstancesAnswered;

    private VerticalYesNo defendantCircumstancesAnswered;

    private AdditionalReasons additionalReasonsForPossession;

    // Documents the claimant uploads with the claim; each is filed as an "Other" additional document
    private List<ListValue<Document>> otherDocuments;

    // Wales only
    private Set<UploadedDocumentChecklistType> documentsYouveUploaded;

    private VerticalYesNo applicationWithClaim;

    private LanguageUsed languageUsed;

    // Reasonable adjustment flags returned by the Your Support (cui-ra) service for the claimant
    private Flags supportFlags;

    private CitizenClaimEqualityChoice equalityQuestionsChoice;

    // Reserved before the claimant is handed to PCQ; PCQ correlates their answers by it
    private String pcqId;

    private CitizenClaimHelpWithFees helpWithFees;

    private StatementOfTruthDetails statementOfTruth;

    private CitizenClaimSubmission submission;

    // Draft only: the sections whose check your answers page the claimant has continued from
    private Set<CitizenClaimSection> confirmedSections;

    // Version of the stored draft these answers were read from; a save or submit that echoes it is bound to it.
    private Long draftVersion;

    // Request only: the frontend sets it on a save the claimant made with Save for later. It is never stored.
    private VerticalYesNo saveForLater;

    /**
     * Whether the claim is for a property in Wales, which asks about the occupation contract instead of the tenancy.
     */
    @JsonIgnore
    public boolean isWales() {
        return eligibility != null && eligibility.getLegislativeCountry() == LegislativeCountry.WALES;
    }

    // Jackson creates an unwrapped object even when the JSON has none of its fields; an empty one is kept as none
    public void setTenancyLicenceDetails(TenancyLicenceDetails tenancyLicenceDetails) {
        this.tenancyLicenceDetails = new TenancyLicenceDetails().equals(tenancyLicenceDetails)
            ? null : tenancyLicenceDetails;
    }

    public void setWalesNoticeDetails(WalesNoticeDetails walesNoticeDetails) {
        this.walesNoticeDetails = new WalesNoticeDetails().equals(walesNoticeDetails) ? null : walesNoticeDetails;
    }

    public void setNoticeServedDetails(NoticeServedDetails noticeServedDetails) {
        this.noticeServedDetails = new NoticeServedDetails().equals(noticeServedDetails) ? null : noticeServedDetails;
    }

    /**
     * Whether the claimant served notice: asked in England on its own, and in Wales with the notice details.
     */
    @JsonIgnore
    public boolean noticeWasServed() {
        return isWales()
            ? walesNoticeDetails != null && walesNoticeDetails.getNoticeServed() == YesOrNo.YES
            : noticeServed == YesOrNo.YES;
    }

    /**
     * Whether a claim on an excluded tenancy in England, which asks its own grounds questions.
     */
    @JsonIgnore
    public boolean isExcludedTenancy() {
        return englandTenancyType() == PrivateLandlordTenancyLicenceType.EXCLUDED_TENANCY;
    }

    /**
     * Whether a claim on a regulated tenancy in England, which asks its own grounds and asks whether rent is owed
     * only with Ground 1.
     */
    @JsonIgnore
    public boolean isRegulatedTenancy() {
        return englandTenancyType() == PrivateLandlordTenancyLicenceType.REGULATED_TENANCY;
    }

    /**
     * Whether the tenancy in England, or the occupation contract in Wales, is "Other", which asks the short list of
     * grounds and a reason for each ground but rent arrears.
     */
    @JsonIgnore
    public boolean isOtherTenancy() {
        return isWales()
            ? walesContractType() == OccupationLicenceTypeWales.OTHER
            : englandTenancyType() == PrivateLandlordTenancyLicenceType.OTHER;
    }

    /**
     * Whether a claim for a property in Wales is on a secure contract, which offers fewer mandatory grounds.
     */
    @JsonIgnore
    public boolean isSecureContract() {
        return isWales() && walesContractType() == OccupationLicenceTypeWales.SECURE_CONTRACT;
    }

    private PrivateLandlordTenancyLicenceType englandTenancyType() {
        return isWales() || tenancyLicenceDetails == null
            ? null
            : tenancyLicenceDetails.getPrivateLandlordTypeOfTenancyLicence();
    }

    private OccupationLicenceTypeWales walesContractType() {
        return occupationLicenceDetailsWales == null
            ? null
            : occupationLicenceDetailsWales.getOccupationLicenceTypeWales();
    }

    /**
     * The reasons a claim for a property in Wales cannot go ahead, as codes the frontend's "cannot continue" page
     * also uses: written terms not served, no Rent Smart Wales licence or licensed agent, or one of the three
     * mandatory documents not provided when the section 178 ground is claimed. Empty in England.
     * CONTENT TBC: whether section 173 also triggers the documents block, and whether not being able to upload a
     * copy blocks or only not having served it, are open questions for the designer.
     */
    @JsonIgnore
    public Set<String> walesBlocks() {
        if (!isWales() || tenancy == null) {
            return Set.of();
        }
        Set<String> blocks = new LinkedHashSet<>();
        if (tenancy.getWrittenTermsServed() == VerticalYesNo.NO) {
            blocks.add(BLOCK_WRITTEN_TERMS_NOT_SERVED);
        }
        if (tenancy.getRentSmartWalesLicensed() == VerticalYesNo.NO
            && tenancy.getLicensedAgentAppointed() == VerticalYesNo.NO) {
            blocks.add(BLOCK_NOT_LICENSED);
        }
        if (claimsSection178() && BLOCKING_DOCUMENT_ANSWERS.stream()
            .anyMatch(answer -> answer.apply(tenancy) == VerticalYesNo.NO)) {
            blocks.add(BLOCK_MANDATORY_DOCUMENT_MISSING);
        }
        return blocks;
    }

    public static final String BLOCK_WRITTEN_TERMS_NOT_SERVED = "WRITTEN_TERMS_NOT_SERVED";
    public static final String BLOCK_NOT_LICENSED = "NOT_LICENSED_BY_RENT_SMART_WALES";
    public static final String BLOCK_MANDATORY_DOCUMENT_MISSING = "MANDATORY_DOCUMENT_MISSING";

    /**
     * The answers whose No stops a section 178 claim, as the designer's spreadsheet marks them: both the upload and
     * the served question for each document. To block only on the served questions, drop the three upload answers.
     */
    private static final List<Function<CitizenClaimTenancy, VerticalYesNo>>
        BLOCKING_DOCUMENT_ANSWERS = List.of(
            CitizenClaimTenancy::getHasEnergyPerformanceCertificate,
            CitizenClaimTenancy::getEnergyPerformanceServed,
            CitizenClaimTenancy::getHasGasSafetyReport,
            CitizenClaimTenancy::getGasSafetyReportServed,
            CitizenClaimTenancy::getHasElectricalInstallationConditionReport,
            CitizenClaimTenancy::getElectricalInstallationServed
        );

    @JsonIgnore
    private boolean claimsSection178() {
        return grounds != null && grounds.getWalesMandatoryGrounds() != null
            && grounds.getWalesMandatoryGrounds().contains(MandatoryGroundWales.LANDLORD_NOTICE_PERIODIC_S178);
    }

    public boolean hasRentArrearsGround() {
        if (isOtherTenancy()) {
            return grounds != null
                && grounds.chosenOtherTenancyGrounds().contains(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS);
        }
        if (isRegulatedTenancy()) {
            return grounds != null && grounds.hasRegulatedRentArrearsGround();
        }
        if (isExcludedTenancy()) {
            return grounds != null
                && grounds.getHasExcludedGrounds() == VerticalYesNo.YES
                && grounds.getExcludedGrounds() != null
                && grounds.getExcludedGrounds().contains(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS);
        }
        return grounds != null
            && (grounds.allGrounds().stream().anyMatch(PrivateLandlordAssuredGround::isRentArrears)
                || grounds.hasWalesRentArrearsGround());
    }

}
