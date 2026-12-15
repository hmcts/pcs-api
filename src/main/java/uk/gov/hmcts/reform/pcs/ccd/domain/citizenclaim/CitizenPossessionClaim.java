package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractGroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsReasonsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WelshCompliance;
import java.util.stream.Stream;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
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
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.UploadedDocumentChecklistType;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;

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

    // Wales only
    @JsonUnwrapped(prefix = "walesDocs_")
    private WalesDocuments requiredDocumentsWales;

    // Wales only. Nested rather than unwrapped: Jackson would prefix the fields of the service details inside it
    private WelshCompliance welshCompliance;

    // The grounds, held as the case data holds them: an assured tenancy in England splits them by whether the claim
    // is for rent arrears, and each tenancy type and each Wales contract has its own fields
    private YesOrNo claimDueToRentArrears;

    @JsonUnwrapped(prefix = "rentArrears_")
    private AssuredRentArrearsPossessionGrounds assuredRentArrearsPossessionGrounds;

    private YesOrNo hasOtherAdditionalGrounds;

    // England assured and regulated tenancies
    @JsonUnwrapped(prefix = "plGrounds_")
    private PrivateLandlordGroundsForPossession groundsForPossession;

    @JsonUnwrapped(prefix = "plAssuredReasons_")
    private PrivateLandlordAssuredGroundReasons assuredGroundReasons;

    @JsonUnwrapped(prefix = "plRegulatedReasons_")
    private PrivateLandlordRegulatedGroundReasons regulatedGroundReasons;

    // An excluded tenancy in England, and an "Other" tenancy or occupation contract in either country
    @JsonUnwrapped(prefix = "introGrounds_")
    private IntroductoryDemotedOtherGroundsForPossession introductoryDemotedOrOtherGroundsForPossession;

    @JsonUnwrapped
    private IntroductoryDemotedOtherGroundReason introductoryDemotedOtherGroundReason;

    // Wales standard and secure contracts
    @JsonUnwrapped(prefix = "possessionGroundsWales_")
    private GroundsForPossessionWales groundsForPossessionWales;

    @JsonUnwrapped(prefix = "secureGroundsWales_")
    private SecureContractGroundsForPossessionWales secureContractGroundsForPossessionWales;

    @JsonUnwrapped(prefix = "wales")
    private GroundsReasonsWales groundsReasonsWales;

    // England only
    private YesOrNo noticeServed;

    // England only
    private String noticeNotServedReason;

    // Wales only
    @JsonUnwrapped(prefix = "wales")
    private WalesNoticeDetails walesNoticeDetails;

    @JsonUnwrapped(prefix = "notice_")
    private NoticeServedDetails noticeServedDetails;

    @JsonUnwrapped(prefix = "rentDetails_")
    private RentDetails rentDetails;

    @JsonUnwrapped(prefix = "rentArrears_")
    private RentArrearsSection rentArrears;

    private VerticalYesNo arrearsJudgmentWanted;

    private CitizenClaimRentStatement rentStatement;

    private ClaimantCircumstances claimantCircumstances;

    // The case data's DefendantCircumstances fields, held flat: its Manage Case label is longer than a complex type
    // element's label may be, so the type cannot be nested here
    private VerticalYesNo hasDefendantCircumstancesInfo;

    @CCD(typeOverride = TextArea)
    private String defendantCircumstancesInfo;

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

    // Jackson creates an unwrapped object even when the JSON has none of its fields; an empty one is read as none
    @JsonSetter("tenancyLicenceDetails")
    private void readTenancyLicenceDetails(TenancyLicenceDetails tenancyLicenceDetails) {
        this.tenancyLicenceDetails = new TenancyLicenceDetails().equals(tenancyLicenceDetails)
            ? null : tenancyLicenceDetails;
    }

    @JsonSetter("rentDetails")
    private void readRentDetails(RentDetails rentDetails) {
        this.rentDetails = new RentDetails().equals(rentDetails) ? null : rentDetails;
    }

    @JsonSetter("rentArrears")
    private void readRentArrears(RentArrearsSection rentArrears) {
        this.rentArrears = new RentArrearsSection().equals(rentArrears) ? null : rentArrears;
    }

    @JsonSetter("requiredDocumentsWales")
    private void readRequiredDocumentsWales(WalesDocuments requiredDocumentsWales) {
        this.requiredDocumentsWales = new WalesDocuments().equals(requiredDocumentsWales)
            ? null : requiredDocumentsWales;
    }

    @JsonSetter("walesNoticeDetails")
    private void readWalesNoticeDetails(WalesNoticeDetails walesNoticeDetails) {
        this.walesNoticeDetails = new WalesNoticeDetails().equals(walesNoticeDetails) ? null : walesNoticeDetails;
    }

    @JsonSetter("noticeServedDetails")
    private void readNoticeServedDetails(NoticeServedDetails noticeServedDetails) {
        this.noticeServedDetails = new NoticeServedDetails().equals(noticeServedDetails) ? null : noticeServedDetails;
    }

    @JsonSetter("assuredRentArrearsPossessionGrounds")
    private void readAssuredRentArrearsPossessionGrounds(AssuredRentArrearsPossessionGrounds value) {
        this.assuredRentArrearsPossessionGrounds = new AssuredRentArrearsPossessionGrounds().equals(value)
            ? null : value;
    }

    @JsonSetter("groundsForPossession")
    private void readGroundsForPossession(PrivateLandlordGroundsForPossession value) {
        this.groundsForPossession = new PrivateLandlordGroundsForPossession().equals(value) ? null : value;
    }

    @JsonSetter("assuredGroundReasons")
    private void readAssuredGroundReasons(PrivateLandlordAssuredGroundReasons value) {
        this.assuredGroundReasons = new PrivateLandlordAssuredGroundReasons().equals(value) ? null : value;
    }

    @JsonSetter("regulatedGroundReasons")
    private void readRegulatedGroundReasons(PrivateLandlordRegulatedGroundReasons value) {
        this.regulatedGroundReasons = new PrivateLandlordRegulatedGroundReasons().equals(value) ? null : value;
    }

    @JsonSetter("introductoryDemotedOrOtherGroundsForPossession")
    private void readIntroductoryDemotedOrOtherGroundsForPossession(
        IntroductoryDemotedOtherGroundsForPossession value) {
        this.introductoryDemotedOrOtherGroundsForPossession =
            new IntroductoryDemotedOtherGroundsForPossession().equals(value) ? null : value;
    }

    @JsonSetter("introductoryDemotedOtherGroundReason")
    private void readIntroductoryDemotedOtherGroundReason(IntroductoryDemotedOtherGroundReason value) {
        this.introductoryDemotedOtherGroundReason = new IntroductoryDemotedOtherGroundReason().equals(value)
            ? null : value;
    }

    @JsonSetter("groundsForPossessionWales")
    private void readGroundsForPossessionWales(GroundsForPossessionWales value) {
        this.groundsForPossessionWales = new GroundsForPossessionWales().equals(value) ? null : value;
    }

    @JsonSetter("secureContractGroundsForPossessionWales")
    private void readSecureContractGroundsForPossessionWales(SecureContractGroundsForPossessionWales value) {
        this.secureContractGroundsForPossessionWales = new SecureContractGroundsForPossessionWales().equals(value)
            ? null : value;
    }

    @JsonSetter("groundsReasonsWales")
    private void readGroundsReasonsWales(GroundsReasonsWales value) {
        this.groundsReasonsWales = new GroundsReasonsWales().equals(value) ? null : value;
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
        if (!isWales()) {
            return Set.of();
        }
        WelshCompliance compliance = welshCompliance != null ? welshCompliance : new WelshCompliance();
        WalesDocuments documents = requiredDocumentsWales != null ? requiredDocumentsWales : new WalesDocuments();
        Set<String> blocks = new LinkedHashSet<>();
        if (compliance.getWrittenTermsServed() == VerticalYesNo.NO) {
            blocks.add(BLOCK_WRITTEN_TERMS_NOT_SERVED);
        }
        if (compliance.getRentSmartWalesLicensed() == VerticalYesNo.NO
            && compliance.getLicensedAgentAppointed() == VerticalYesNo.NO) {
            blocks.add(BLOCK_NOT_LICENSED);
        }
        // Both the upload and the served answer for each document stop a section 178 claim, as the designer's
        // spreadsheet marks them
        if (claimsSection178() && Stream.of(
                documents.getHasEnergyPerformanceCertificate(), compliance.getEnergyPerformanceServed(),
                documents.getHasGasSafetyReport(), compliance.getGasSafetyReportServed(),
                documents.getHasElectricalInstallationConditionReport(), compliance.getElectricalInstallationServed())
            .anyMatch(answer -> answer == VerticalYesNo.NO)) {
            blocks.add(BLOCK_MANDATORY_DOCUMENT_MISSING);
        }
        return blocks;
    }

    public static final String BLOCK_WRITTEN_TERMS_NOT_SERVED = "WRITTEN_TERMS_NOT_SERVED";
    public static final String BLOCK_NOT_LICENSED = "NOT_LICENSED_BY_RENT_SMART_WALES";
    public static final String BLOCK_MANDATORY_DOCUMENT_MISSING = "MANDATORY_DOCUMENT_MISSING";

    @JsonIgnore
    private boolean claimsSection178() {
        return !isSecureContract() && groundsForPossessionWales != null
            && contains(groundsForPossessionWales.getMandatoryGrounds(),
                    MandatoryGroundWales.LANDLORD_NOTICE_PERIODIC_S178);
    }

    /**
     * Whether the claim is for rent arrears, whichever grounds the tenancy or contract asks.
     */
    @JsonIgnore
    public boolean hasRentArrearsGround() {
        if (isOtherTenancy() || isExcludedTenancy()) {
            return introductoryDemotedOrOtherGroundsForPossession != null
                && (isOtherTenancy() || introductoryDemotedOrOtherGroundsForPossession
                    .getHasIntroductoryDemotedOtherGroundsForPossession() == VerticalYesNo.YES)
                && contains(introductoryDemotedOrOtherGroundsForPossession.getIntroductoryDemotedOrOtherGrounds(),
                            IntroductoryDemotedOrOtherGrounds.RENT_ARREARS);
        }
        if (isRegulatedTenancy()) {
            return groundsForPossession != null
                && contains(groundsForPossession.getRegulatedDiscretionaryGrounds(),
                            PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_1)
                && groundsForPossession.getRegulatedOwedRent() == VerticalYesNo.YES;
        }
        if (isSecureContract()) {
            return secureContractGroundsForPossessionWales != null
                && contains(secureContractGroundsForPossessionWales.getPrivateLandlordDiscretionaryGrounds(),
                            PrivateLandlordDiscretionaryGroundWales.RENT_ARREARS_S157);
        }
        if (isWales()) {
            return groundsForPossessionWales != null
                && (contains(groundsForPossessionWales.getPrivateLandlordDiscretionaryGrounds(),
                             PrivateLandlordDiscretionaryGroundWales.RENT_ARREARS_S157)
                    || contains(groundsForPossessionWales.getMandatoryGrounds(),
                                MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181)
                    || contains(groundsForPossessionWales.getMandatoryGrounds(),
                                MandatoryGroundWales.SERIOUS_ARREARS_FIXED_TERM_S187));
        }
        return claimDueToRentArrears == YesOrNo.YES;
    }

    private static <T> boolean contains(Set<T> chosen, T value) {
        return chosen != null && chosen.contains(value);
    }

}
