package uk.gov.hmcts.reform.pcs.ccd.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import uk.gov.hmcts.ccd.sdk.External;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.CaseAccessGroup;
import uk.gov.hmcts.ccd.sdk.type.CaseLink;
import uk.gov.hmcts.ccd.sdk.type.CaseLocation;
import uk.gov.hmcts.ccd.sdk.type.ChangeOrganisationRequest;
import uk.gov.hmcts.ccd.sdk.type.ComponentLauncher;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.DynamicList;
import uk.gov.hmcts.ccd.sdk.type.FieldType;
import uk.gov.hmcts.ccd.sdk.type.FlagLauncher;
import uk.gov.hmcts.ccd.sdk.type.Flags;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.SearchCriteria;
import uk.gov.hmcts.ccd.sdk.type.TTL;
import uk.gov.hmcts.ccd.sdk.type.WaysToPay;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.AcaSystemUserAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.BailiffAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.BundleReadAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseLinkingAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseNoteAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseRoleID;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CitizenAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CitizenClaimantAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CitizenRoleAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.ClaimantAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.DefendantAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.DefendantReadAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.DefendantSolicitorAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.DocumentAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.DraftOrderAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.DraftUploadAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.ExternalCaseFlagAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.GlobalSearchAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.HearingTabAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.InternalCaseFlagAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.InternalTabAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.InternalUserAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialReadAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.NotificationsTabAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.PaperScanAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.PartyVisibleTabAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.PaymentHistoryTabAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.RasValidationAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.SystemDocumentAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.WAAccess;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.WarrantReturn;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.AddPartyDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.DefendantPaperResponseRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.EnforcementDecision;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.EnterGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.RemovePartyDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.UpdatePartyDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.dashboard.DashboardData;
import uk.gov.hmcts.reform.pcs.ccd.domain.documentamend.DocumentAmendDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.documentremoval.DocumentRemovalDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.documentupload.CaseworkerDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.documentupload.DocumentUploadDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.paperscan.ScanExtractedField;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.breathingspace.BreathingSpaceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.message.MessageAction;
import uk.gov.hmcts.reform.pcs.ccd.domain.message.MessageCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.message.MessageRecipient;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.CitizenGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GeneralApplication;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.XuiGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredNoArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.ClaimGroundSummary;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.NoRentArrearsGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.RentArrearsGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexiblePossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.ManageHearingOption;
import uk.gov.hmcts.reform.pcs.ccd.domain.legalrepdocumentupload.LegalRepDocumentUploadDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.maintenance.ReindexCasesDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.PossessionClaimResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.CaseDetailsTab;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.parties.CasePartiesTab;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.summary.BreathingSpaceTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.summary.SummaryTab;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.ASBQuestionsDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsReasonsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PeriodicContractTermsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractGroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.UploadedDocumentChecklistType;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.Collection;
import static uk.gov.hmcts.ccd.sdk.type.FieldType.DynamicRadioList;
import static uk.gov.hmcts.ccd.sdk.type.FieldType.FixedList;
import static uk.gov.hmcts.ccd.sdk.type.FieldType.MultiSelectList;
import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;
import static uk.gov.hmcts.ccd.sdk.type.FieldType.CasePaymentHistoryViewer;
import static uk.gov.hmcts.ccd.sdk.type.FieldType.Label;

/**
 * The main domain model representing a possessions case.
 */
@SuperBuilder(toBuilder = true)
@NoArgsConstructor
@Data
public class PCSCase {

    // Field label constants - shared between domain annotations and validation
    public static final String NOTICE_EMAIL_EXPLANATION_LABEL = "Explain how it was served by email";
    public static final String NOTICE_NOT_SERVED_REASON_LABEL = "Why haven’t you served notice?";
    public static final String NOTICE_OTHER_EXPLANATION_LABEL = "Explain what the other means were";
    public static final String OTHER_GROUND_DESCRIPTION_LABEL = "Enter your grounds for possession";
    public static final String PRE_ACTION_PROTOCOL_INCOMPLETE_EXPLANATION_LABEL =
        "Explain why you have not followed the pre-action protocol";
    public static final String NOTE_LABEL = "Note";
    public static final String JUDICIAL_NOTE_LABEL = "Write a note about this case";
    public static final int MIN_MONETARY_AMOUNT = 1;
    public static final int MAX_MONETARY_AMOUNT = 1_000_000_000;

    @CCD(searchable = false)
    private FeatureFlags featureFlags;

    @CCD(searchable = false)
    @JsonUnwrapped(prefix = "reindexCases_")
    private ReindexCasesDetails reindexCases;

    @CCD(
        searchable = false
    )
    @External
    private String feeAmount;

    private YesOrNo hasUnsubmittedCaseData;

    @CCD(label = "Do you want to resume your claim using your saved answers?")
    private YesOrNo resumeClaimKeepAnswers;

    @JsonUnwrapped
    private ClaimantInformation claimantInformation;

    @CCD(
        label = "Select who you’re making this claim for",
        typeOverride = FieldType.FixedRadioList,
        typeParameterOverride = "ClaimMadeFor",
        searchable = false
    )
    private ClaimMadeFor claimMadeFor;

    @CCD(access = {ClaimantAccess.class, DefendantAccess.class, InternalCaseFlagAccess.class, InternalUserAccess.class})
    private List<ListValue<Party>> allClaimants;

    @CCD(
        searchable = false,
        typeOverride = DynamicRadioList
    )
    private DynamicList representedPartyNames;

    @CCD(searchable = false)
    private String currentRepresentedPartyId;

    @CCD(searchable = false)
    private String currentRepresentedPartyName;

    @CCD(searchable = false)
    private VerticalYesNo multipleRepresentedParties;

    @CCD(
        access = {DefendantAccess.class, InternalUserAccess.class}
    )
    @External
    private AddressUK propertyAddress;

    @CCD(searchable = false)
    private YesOrNo showCrossBorderPage;

    @CCD(searchable = false)
    private YesOrNo showPropertyNotEligiblePage;

    @CCD(
        typeOverride = DynamicRadioList
    )
    @External
    private DynamicStringList crossBorderCountriesList;

    @CCD(
        searchable = false
    )
    @External
    private String crossBorderCountry1;

    @CCD(
        searchable = false
    )
    @External
    private String crossBorderCountry2;

    @CCD(access = {CaseLinkingAccess.class},
        typeOverride = Collection,
        label = "Linked cases",
        typeParameterOverride = "CaseLink")
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<ListValue<CaseLink>> caseLinks;

    @CCD(
        access = {CaseLinkingAccess.class},
        label = "Component Launcher (for displaying Linked Cases data)"
    )
    @JsonProperty("LinkedCasesComponentLauncher")
    private ComponentLauncher linkedCasesComponentLauncher;

    @CCD(
        searchable = false,
        access = {DefendantAccess.class}
    )
    private YesOrNo userPcqIdSet;

    @CCD(
        label = "Case management location"
    )
    private Integer caseManagementLocationNumber;

    @CCD(
        label = "Region Id"
    )
    private Integer regionId;

    @CCD(access = {InternalCaseFlagAccess.class},
        label = "Party")
    private List<ListValue<Party>> parties;

    @JsonUnwrapped
    private ClaimantContactPreferences claimantContactPreferences;

    @CCD(
        label = "Do you want to ask for your costs back?",
        hint = "You do not need to provide the exact amount at this stage, but a judge will request a schedule "
            + "of costs at the hearing"
    )
    @Deprecated
    private VerticalYesNo claimingCostsWanted;

    @CCD(
        label = "Have you followed the pre-action protocol?"
    )
    private VerticalYesNo preActionProtocolCompleted;

    @CCD(
        label = PRE_ACTION_PROTOCOL_INCOMPLETE_EXPLANATION_LABEL,
        hint = "You can enter up to 250 characters",
        typeOverride = TextArea
    )
    private String preActionProtocolIncompleteExplanation;

    @CCD(
        label = "Do your grounds for possession include rent arrears?",
        hint = "You’ll be able to add additional grounds later if you select yes"
    )
    private YesOrNo claimDueToRentArrears;

    @JsonUnwrapped(prefix = "rentArrears_")
    private AssuredRentArrearsPossessionGrounds assuredRentArrearsPossessionGrounds;

    @CCD(
        label = "Do you have any other additional grounds for possession?"
    )
    private YesOrNo hasOtherAdditionalGrounds;

    @JsonUnwrapped
    private RentArrearsGroundsReasons rentArrearsGroundsReasons;

    @CCD(
        label = "Have you attempted mediation with the defendants?"
    )
    private VerticalYesNo mediationAttempted;

    @CCD(
        label = "Give details about the attempted mediation and what the outcome was",
        hint = "You can enter up to 250 characters",
        typeOverride = TextArea
    )
    @Deprecated
    private String mediationAttemptedDetails;

    @CCD(
        label = "Have you tried to reach a settlement with the defendants?"
    )
    private VerticalYesNo settlementAttempted;

    @CCD(
        label = "Explain what steps you’ve taken to reach a settlement",
        hint = "You can enter up to 250 characters",
        typeOverride = TextArea
    )
    @Deprecated
    private String settlementAttemptedDetails;

    @CCD(
        label = "Have you served notice to the defendants?",
        access = {CitizenAccess.class, DefendantReadAccess.class}
    )
    private YesOrNo noticeServed;

    @JsonUnwrapped(prefix = "notice_")
    @CCD(access = {ClaimantAccess.class, CitizenAccess.class, DefendantReadAccess.class})
    private NoticeServedDetails noticeServedDetails;

    private String caseTitleMarkdown;

    @CCD(access = {DefendantAccess.class})
    private DashboardData dashboardData;

    @CCD(access = {CitizenAccess.class, DefendantReadAccess.class})
    private LegislativeCountry legislativeCountry;

    @CCD(
        label = "Who is the claimant in this case?",
        hint = "If you’re a legal representative, you should select the type of claimant you’re representing",
        typeOverride = DynamicRadioList,
        access = {InternalCaseFlagAccess.class, InternalUserAccess.class}
    )
    private DynamicStringList claimantType;

    @CCD(searchable = false)
    private YesOrNo showClaimantTypeNotEligibleEngland;

    @CCD(searchable = false)
    private YesOrNo showClaimantTypeNotEligibleWales;

    /**
     * Set from the claimant type so that page show conditions can hide the social and community landlord pages.
     */
    @CCD(searchable = false)
    private YesOrNo claimantTypePrivateLandlord;

    @CCD(
        label = "Is your claim a trespass claim?"
    )
    private VerticalYesNo claimAgainstTrespassers;

    @CCD(searchable = false)
    private YesOrNo showClaimTypeNotEligibleEngland;

    @CCD(searchable = false)
    private YesOrNo showClaimTypeNotEligibleWales;

    @CCD(label = "Are you seeking an order imposing a prohibited conduct standard contract?")
    private VerticalYesNo prohibitedConductWalesClaim;

    @CCD(
        label = "Why are you making this claim?",
        hint = "You can enter up to 250 characters",
        typeOverride = TextArea
    )
    private String prohibitedConductWalesClaimDetails;

    @CCD
    private PeriodicContractTermsWales periodicContractTermsWales;

    @JsonUnwrapped(prefix = "rentDetails_")
    @CCD
    private RentDetails rentDetails;

    private RentPaymentFrequency rentSectionPaymentFrequency;

    @CCD(searchable = false)
    private YesOrNo showPostcodeNotAssignedToCourt;

    @CCD(searchable = false)
    private String postcodeNotAssignedView;

    /**
     * The primary defendant in the case.
     */
    @CCD
    private DefendantDetails defendant1;

    @CCD(label = "Do you need to add another defendant?")
    private VerticalYesNo addAnotherDefendant;

    /**
     * List of additional defendants added by the user, after the primary defendant.
     */
    @CCD(
        label = "Add additional defendant",
        hint = "Add an additional defendant to the case",
        min = 1
    )
    private List<ListValue<DefendantDetails>> additionalDefendants;

    /**
     * Combined list of all defendants in the case (i.e. primary defendant + additional defendants).
     */
    @CCD(access = {ClaimantAccess.class, CitizenAccess.class, InternalCaseFlagAccess.class,
        AcaSystemUserAccess.class, DefendantReadAccess.class, InternalUserAccess.class})
    private List<ListValue<Party>> allDefendants;

    /**
     * Combined list of all litigation friends in the case.
     */
    @CCD(access = {ClaimantAccess.class, DefendantAccess.class})
    private List<ListValue<Party>> allLitigationFriends;

    @JsonUnwrapped(prefix = "tenancy_")
    @CCD
    private TenancyLicenceDetails tenancyLicenceDetails;

    @CCD(searchable = false)
    private String nextStepsMarkdown;

    @CCD(searchable = false, access = {DefendantSolicitorAccess.class, PartyVisibleTabAccess.class})
    private String summaryLegalRepresentativeMarkdown;

    @CCD(
        label = "${summaryLegalRepresentativeMarkdown}",
        typeOverride = Label,
        searchable = false,
        access = {DefendantSolicitorAccess.class, PartyVisibleTabAccess.class}
    )
    private String summaryLegalRepresentativeMarkdownLabel;

    @CCD(searchable = false, access = {InternalTabAccess.class})
    private String orderListMarkdown;

    @CCD(
        label = "${orderListMarkdown}",
        typeOverride = Label,
        searchable = false,
        access = {InternalTabAccess.class}
    )
    private String orderListMarkdownLabel;

    @CCD(searchable = false, access = {HearingTabAccess.class})
    private String hearingListMarkdown;

    @CCD(
        label = "${hearingListMarkdown}",
        typeOverride = Label,
        searchable = false,
        access = {HearingTabAccess.class}
    )
    private String hearingListMarkdownLabel;

    @JsonUnwrapped(prefix = "rentArrears_")
    @CCD
    private RentArrearsSection rentArrears;

    @CCD
    private YesOrNo showIntroductoryDemotedOtherGroundReasonPage;

    @JsonUnwrapped(prefix = "introGrounds_")
    @CCD
    private IntroductoryDemotedOtherGroundsForPossession introductoryDemotedOrOtherGroundsForPossession;

    @JsonUnwrapped
    @CCD
    private IntroductoryDemotedOtherGroundReason introductoryDemotedOtherGroundReason;

    @JsonUnwrapped
    private SecureOrFlexiblePossessionGrounds secureOrFlexiblePossessionGrounds;

    @CCD(
        label = "What does your ground 1 claim involve?",
        hint = "Select all that you allege apply",
        typeOverride = FieldType.MultiSelectList,
        typeParameterOverride = "RentArrearsOrBreachOfTenancy"
    )
    private Set<RentArrearsOrBreachOfTenancy> rentArrearsOrBreachOfTenancy;

    @CCD(searchable = false)
    private YesOrNo showBreachOfTenancyTextarea;

    @CCD(searchable = false)
    private YesOrNo showReasonsForGroundsPage;

    @JsonUnwrapped(prefix = "wales")
    @CCD
    private GroundsReasonsWales groundsReasonsWales;

    @CCD(searchable = false)
    private YesOrNo hasActiveBreathingSpace;

    @JsonUnwrapped
    @CCD
    private SecureOrFlexibleGroundsReasons secureOrFlexibleGroundsReasons;

    @CCD(
        label = "Do you want the court to make a judgment for the outstanding arrears?",
        searchable = false
    )
    private VerticalYesNo arrearsJudgmentWanted;

    @JsonUnwrapped(prefix = "noRentArrears_")
    private AssuredNoArrearsPossessionGrounds noRentArrearsGroundsOptions;

    @JsonUnwrapped(prefix = "assuredNoArrearsReasons_")
    private NoRentArrearsGroundsReasons noRentArrearsGroundsReasons;

    @JsonUnwrapped
    private PrivateLandlordClaim privateLandlordClaim;

    private YesOrNo showRentSectionPage;

    @CCD(searchable = false)
    private YesOrNo showRentArrearsPage;

    @CCD(
        label = "Which language did you use to complete this claim?",
        hint = "If someone else helped you to answer a question in this claim, "
            + "ask them if they answered any questions in Welsh. We’ll use this to "
            + "make sure your claim is processed correctly"
    )
    private LanguageUsed languageUsed;

    @JsonUnwrapped
    private DefendantCircumstances defendantCircumstances;

    @CCD(
        label = "In the alternative to possession, do you want the court to order a suspension of right to buy "
            + "and/or demotion of tenancy?",
        hint = "Select all that apply",
        typeOverride = MultiSelectList,
        typeParameterOverride = "AlternativesToPossession"
    )
    private Set<AlternativesToPossession> alternativesToPossession;

    @JsonUnwrapped(prefix = "suspensionOfRTB_")
    private SuspensionOfRightToBuy suspensionOfRightToBuy;

    @JsonUnwrapped(prefix = "demotionOfTenancy_")
    private DemotionOfTenancy demotionOfTenancy;

    private AdditionalReasons additionalReasonsForPossession;

    @JsonUnwrapped
    @CCD
    private ClaimantCircumstances claimantCircumstances;

    @CCD(
        label = "Do you want to upload any additional documents?",
        hint = "You can either upload documents now or closer to the hearing date. "
            + "Any documents you upload now will be included in the pack of documents a judge will "
            + "receive before the hearing (the bundle)"
    )
    private VerticalYesNo wantToUploadDocuments;

    @CCD(
        label = "Which documents have you uploaded as part of your claim?",
        hint = "Select all that apply",
        typeOverride = MultiSelectList,
        typeParameterOverride = "UploadedDocumentChecklistType"
    )
    private Set<UploadedDocumentChecklistType> documentsYouveUploaded;

    @CCD(
        label = "Add document",
        hint = "Upload a document to the system"
    )
    private List<ListValue<AdditionalDocument>> additionalDocuments;

    @CCD(searchable = false)
    @JsonUnwrapped()
    private CaseworkerDocument caseworkerDocument;

    @CCD(
        label = "Upload the scanned paper claim",
        hint = "Upload the scanned N5 claim form and N119 particulars of claim as one PDF",
        searchable = false,
        access = {PaperScanAccess.class}
    )
    private Document paperScanDocument;

    @CCD(label = "Extraction status", searchable = false, access = {PaperScanAccess.class})
    private String paperScanExtractionStatus;

    @CCD(label = "Why extraction failed", searchable = false, access = {PaperScanAccess.class})
    private String paperScanFailureReason;

    @CCD(label = "Daily rate on the form", searchable = false, access = {PaperScanAccess.class})
    private String paperScanDailyRate;

    @CCD(
        label = "Extracted from scan",
        typeOverride = Collection,
        typeParameterOverride = "ScanExtractedField",
        searchable = false,
        access = {PaperScanAccess.class}
    )
    private List<ListValue<ScanExtractedField>> paperScanExtractedFields;

    @CCD
    @JsonUnwrapped(prefix = "walesDocs_")
    private WalesDocuments requiredDocumentsWales;

    @CCD(
        access = {DefendantAccess.class, CitizenRoleAccess.class},
        searchable = false
    )
    private List<ListValue<UploadedDocument>> uploadedAdditionalDocuments;

    @JsonUnwrapped
    private DocumentUploadDetails documentUploadDetails;

    @JsonUnwrapped
    private DocumentAmendDetails documentAmendDetails;

    @JsonUnwrapped(prefix = "documentRemoval_")
    private DocumentRemovalDetails documentRemovalDetails;

    @CCD(searchable = false, typeOverride = DynamicRadioList)
    private DynamicList statementsOfCaseDocuments;

    @CCD(searchable = false, typeOverride = DynamicRadioList)
    private DynamicList propertyDocuments;

    @CCD(searchable = false, typeOverride = DynamicRadioList)
    private DynamicList evidenceDocuments;

    @CCD(searchable = false, typeOverride = DynamicRadioList)
    private DynamicList hearingDocuments;

    @CCD(searchable = false, typeOverride = DynamicRadioList)
    private DynamicList ordersAndNoticeOfHearingsDocuments;

    @CCD(searchable = false, typeOverride = DynamicRadioList)
    private DynamicList applicationsDocuments;

    @CCD(searchable = false, typeOverride = DynamicRadioList)
    private DynamicList appealsDocuments;

    @CCD(searchable = false, typeOverride = DynamicRadioList)
    private DynamicList correspondenceDocuments;

    @CCD(searchable = false, typeOverride = DynamicRadioList)
    private DynamicList enforcementDocuments;

    @CCD(searchable = false, typeOverride = DynamicRadioList)
    private DynamicList uncategorisedDocuments;

    @CCD(
        label = "Are you planning to make an application at the same time as your claim?",
        hint = "After you’ve submitted your claim, there will be instructions on how to make an application"
    )
    private VerticalYesNo applicationWithClaim;

    @CCD(
        label = "What would you like to do next?",
        typeOverride = FieldType.FixedRadioList,
        typeParameterOverride = "CompletionNextStep"
    )
    private CompletionNextStep completionNextStep;

    @CCD(searchable = false)
    private String endButtonLabel;

    @JsonUnwrapped(prefix = "possessionGroundsWales_")
    private GroundsForPossessionWales groundsForPossessionWales;

    @JsonUnwrapped
    private SuspensionOfRightToBuyDemotionOfTenancy  suspensionOfRightToBuyDemotionOfTenancy;

    @JsonUnwrapped(prefix = "wales")
    private WalesNoticeDetails walesNoticeDetails;

    @JsonUnwrapped(prefix = "secureGroundsWales_")
    private SecureContractGroundsForPossessionWales secureContractGroundsForPossessionWales;

    @CCD(
        label = "Estate management grounds",
        typeOverride = FieldType.MultiSelectList,
        typeParameterOverride = "EstateManagementGroundsWales"
    )
    private Set<EstateManagementGroundsWales> estateManagementGroundsWales;

    @CCD(searchable = false)
    private YesOrNo showReasonsForGroundsPageWales;

    @JsonUnwrapped
    @CCD
    private OccupationLicenceDetailsWales occupationLicenceDetailsWales;

    @JsonUnwrapped
    private EnforcementOrder enforcementOrder;

    @JsonUnwrapped(prefix = "enfDecision_")
    @CCD(searchable = false)
    private EnforcementDecision enforcementDecision;

    @JsonUnwrapped
    private LegalRepDocumentUploadDetails legalRepDocumentUploadDetails;

    @CCD(label = "Is there an underlessee or mortgagee entitled to claim relief against forfeiture?")
    private VerticalYesNo hasUnderlesseeOrMortgagee;

    @CCD
    private UnderlesseeMortgageeDetails underlesseeOrMortgagee1;

    @CCD(label = "Do you need to add another underlessee or mortgagee?")
    private VerticalYesNo addAdditionalUnderlesseeOrMortgagee;

    @CCD(
        label = "Add underlessee or mortgagee",
        hint = "Add an underlessee or mortgagee to the case",
        min = 1
    )
    private List<ListValue<UnderlesseeMortgageeDetails>> additionalUnderlesseeOrMortgagee;

    /**
     * Combined list of all underlessees/mortgagees in the case.
     */
    @CCD(access = {ClaimantAccess.class, DefendantAccess.class})
    private List<ListValue<Party>> allUnderlesseeOrMortgagees;

    @CCD(
        searchable = false,
        label = "Ways to pay",
        access = {PartyVisibleTabAccess.class}
    )
    private WaysToPay waysToPay;

    @CCD(access = {ClaimantAccess.class, DefendantAccess.class})
    private StatementOfTruthDetails statementOfTruth;

    @CCD(searchable = false)
    private YesOrNo showPreActionProtocolPageWales;

    @CCD(searchable = false)
    private YesOrNo showASBQuestionsPageWales;

    @JsonUnwrapped(prefix = "wales")
    @CCD
    private ASBQuestionsDetailsWales asbQuestionsWales;

    @CCD(
        label = "Are you an exempt landlord under Part 1 of the Housing (Wales) Act 2014?"
    )
    private VerticalYesNo isExemptLandlord;

    @CCD(
        access = {DefendantAccess.class},
        searchable = false
    )
    private PossessionClaimResponse possessionClaimResponse;

    @CCD(
        access = {CitizenClaimantAccess.class},
        searchable = false
    )
    private CitizenPossessionClaim citizenPossessionClaim;

    /**
     * The draft journeys' answer roots on this case data that carry a draft version.
     */
    @JsonIgnore
    public Stream<HasDraftVersion> draftVersionedAnswers() {
        return Stream.of(possessionClaimResponse, citizenPossessionClaim).filter(Objects::nonNull);
    }

    /**
     * Whether {@link #claimantTypePrivateLandlord} is Yes: set by the claimant type page, the citizen submit and the
     * case view of a private landlord claim. A defendant's case data does not have it.
     */
    @JsonIgnore
    public boolean isPrivateLandlordCase() {
        return claimantTypePrivateLandlord == YesOrNo.YES;
    }

    /**
     * Whether notice was served, from the answer for the case's country.
     */
    @JsonIgnore
    public YesOrNo noticeServedForCountry() {
        if (legislativeCountry == LegislativeCountry.WALES) {
            return walesNoticeDetails != null ? walesNoticeDetails.getNoticeServed() : null;
        }
        return noticeServed;
    }

    /**
     * The private landlord answers, created when the case has none yet.
     */
    @JsonIgnore
    public PrivateLandlordClaim privateLandlordClaim() {
        if (privateLandlordClaim == null) {
            privateLandlordClaim = new PrivateLandlordClaim();
        }
        return privateLandlordClaim;
    }

    @JsonUnwrapped
    private DefendantPaperResponseRequest defendantPaperResponse;

    @CCD(
        label = "Select an operation to perform.",
        typeOverride = DynamicRadioList
    )
    private DynamicList testCaseSupportFileList;

    @CCD(access = DocumentAccess.class)
    private List<ListValue<Document>> allDocuments;

    @CCD(access = SystemDocumentAccess.class)
    private List<ListValue<Document>> systemDocuments;

    /**
     * The files in the drafts the user, or their organisation, owns on this case. CDAM serves an attached document
     * only to a user who can see it in the case, so the case view returns them. Not shown in any tab.
     */
    @CCD(access = DraftUploadAccess.class)
    private List<ListValue<UnlistedDocument>> draftUploads;

    @CCD(
        label = "Case file view",
        access = {DocumentAccess.class}
    )
    private ComponentLauncher caseFileView;

    @CCD(searchable = false)
    private String formattedDefendantNames;
    private String formattedPropertyAddress;

    @CCD(searchable = false)
    private YesOrNo hasUnknownDefendants;

    @CCD(access = {ClaimantAccess.class, DefendantAccess.class})
    private List<ListValue<ClaimGroundSummary>> claimGroundSummaries;

    @CCD(access = {ClaimantAccess.class, DefendantAccess.class})
    private LocalDateTime dateSubmitted;

    @CCD(access = {ClaimantAccess.class, DefendantAccess.class}, label = "Date claim issued")
    private LocalDate claimIssueDate;

    @CCD(access = {ClaimantAccess.class, DefendantAccess.class})
    private LocalDateTime dateIssued;

    @CCD(
        searchable = false
    )
    @JsonUnwrapped(prefix = "xui_genapp_")
    private XuiGenAppRequest xuiGenAppRequest;

    @CCD(
        access = {DefendantAccess.class, CitizenRoleAccess.class},
        searchable = false
    )
    private CitizenGenAppRequest citizenGenAppRequest;

    @CCD(
        searchable = false
    )
    @JsonUnwrapped(prefix = "enter_genapp_")
    private EnterGenAppRequest enterGenAppRequest;

    @CCD(
        searchable = false
    )
    @JsonUnwrapped(prefix = "breathingSpace_")
    private BreathingSpaceDetails breathingSpaceDetails;

    @CCD(label = "Which party made the application?",
        searchable = false,
        typeOverride = DynamicRadioList
    )
    private DynamicList partyRadioList;

    @CCD(label = "Do you want to send or reply to a message?",
        searchable = false,
        typeOverride = FieldType.FixedRadioList,
        typeParameterOverride = "MessageAction"
    )
    private MessageAction messageAction;

    @CCD(label = "What does the message relate to?",
        hint = "Select all that apply",
        searchable = false,
        typeOverride = MultiSelectList,
        typeParameterOverride = "MessageCategory"
    )
    private Set<MessageCategory> messageCategories;

    @CCD(label = "Which application?", searchable = false, typeOverride = DynamicRadioList)
    private DynamicList messageGenAppList;

    /** Whether the case has an open application for a message to name, which the event asks for only if it has. */
    @CCD(searchable = false)
    private YesOrNo messageHasOpenGenApps;

    @CCD(label = "Who is the message for?",
        searchable = false,
        typeOverride = FixedList,
        typeParameterOverride = "MessageRecipient"
    )
    private MessageRecipient messageRecipient;

    @CCD(label = "Subject", hint = "You can enter up to 60 characters", searchable = false)
    private String messageSubject;

    @CCD(label = "Is the message urgent?", searchable = false)
    private VerticalYesNo messageUrgent;

    @CCD(label = "Message", hint = "You can enter up to 750 characters", searchable = false,
        typeOverride = TextArea)
    private String messageBody;

    @CCD(label = "Which message are you replying to?", searchable = false)
    private DynamicList messageReplyList;

    /** Whether a message is waiting for the user's side, which the event asks them to choose only if one is. */
    @CCD(searchable = false)
    private YesOrNo messageHasOpenMessages;

    @CCD(searchable = false)
    private String messageSummaryMarkdown;

    /** The message the task the event was started from is for, which the event holds the user to. */
    @CCD(searchable = false)
    private String messageTaskMessageId;

    /** The subject of the message being replied to, which the reply page and check your answers show. */
    @CCD(label = "Message subject", searchable = false)
    private String messageReplySubject;

    @CCD(label = "Message history", searchable = false, typeOverride = TextArea)
    private String messageHistory;

    @CCD(label = "Do you need to reply?", searchable = false)
    private VerticalYesNo messageNeedReply;

    @CCD(label = "Who is the reply for?",
        searchable = false,
        typeOverride = FixedList,
        typeParameterOverride = "MessageRecipient"
    )
    private MessageRecipient messageReplyRecipient;

    @CCD(label = "Is the reply urgent?", searchable = false)
    private VerticalYesNo messageReplyUrgent;

    @CCD(label = "Reply", hint = "You can enter up to 750 characters", searchable = false, typeOverride = TextArea)
    private String messageReply;

    @CCD(label = "Note for closing the message", hint = "You can enter up to 250 characters",
        searchable = false, typeOverride = TextArea)
    private String messageClosureNote;

    @CCD(searchable = false, access = {NotificationsTabAccess.class})
    private String notificationsMarkdown;

    @CCD(
        label = "${notificationsMarkdown}",
        typeOverride = Label,
        searchable = false,
        access = {NotificationsTabAccess.class}
    )
    private String notificationsMarkdownLabel;

    @CCD(searchable = false, access = {InternalTabAccess.class})
    private String messagesMarkdown;

    @CCD(
        label = "${messagesMarkdown}",
        typeOverride = Label,
        searchable = false,
        access = {InternalTabAccess.class}
    )
    private String messagesMarkdownLabel;

    @CCD(
        label = "Search Criteria",
        access = {GlobalSearchAccess.class}
    )
    @SuppressWarnings("MemberName") // Field name is case-sensitive in CCD
    @JsonProperty("SearchCriteria")
    private SearchCriteria searchCriteria;

    @CCD(
        label = "CaseNameHmctsRestricted",
        access = {GlobalSearchAccess.class}
    )
    private String caseNameHmctsRestricted;

    @CCD(
        label = "CaseNameHmctsInternal",
        access = {GlobalSearchAccess.class, CaseLinkingAccess.class, WAAccess.class, InternalUserAccess.class}
    )
    private String caseNameHmctsInternal;

    @CCD(
        label = "CaseNamePublic",
        access = {GlobalSearchAccess.class, WAAccess.class}
    )
    private String caseNamePublic;

    @CCD(
        label = "CaseManagementLocation",
        access = {GlobalSearchAccess.class, RasValidationAccess.class, WAAccess.class}
    )
    private CaseLocation caseManagementLocation;

    @CCD(
        label = "CaseManagementCategory",
        access = {GlobalSearchAccess.class, WAAccess.class}
    )
    private DynamicList caseManagementCategory;

    @CCD(searchable = false, access = {PartyVisibleTabAccess.class})
    private String confirmEvictionSummaryMarkup;

    @CCD(
        label = "${confirmEvictionSummaryMarkup}",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String confirmEvictionSummaryMarkupLabel;

    @CCD(
        label = "# Case Parties",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String casePartiesHeading;

    @CCD(
        label = "# Summary",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String summaryHeading;

    @CCD(
        label = "# Case details",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String caseDetailsHeading;

    @CCD(
        label = "## Claimant details",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String claimantDetailsHeading;

    @CCD(
        label = "## Defendant details",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String defendantDetailsHeading;

    @CCD(
        label = "## Rent arrears",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String rentArrearsHeading;

    @CCD(
        label = "## Tenancy, occupation contract or licence",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String tenancyOrOccupationContractOrLicenceHeading;

    @CCD(
        label = "## Occupation contract or licence",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String occupationContractOrLicenceHeading;

    @CCD(
        label = "## Notice",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String noticeHeading;

    @CCD(
        label = "## Underlessee or mortgagee entitled to claim relief against forfeiture",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String underlesseeOrMortgageeHeading;

    @CCD(
        label = "## Demotion of tenancy",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String demotionOfTenancyHeading;

    @CCD(
        label = "## Suspension of right to buy",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String suspensionOfRightToBuyHeading;

    @CCD(
        label = "## Prohibited conduct standard contract",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String prohibitedConductStandardContractHeading;

    @CCD(
        label = "## Required Documents",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String requiredDocumentsHeading;

    @CCD(
        label = "## Documents you’ve uploaded",
        typeOverride = Label,
        searchable = false,
        access = {PartyVisibleTabAccess.class}
    )
    private String documentsYouveUploadedHeading;

    @CCD(searchable = false, access = {ClaimantAccess.class})
    private YesOrNo showConfirmEvictionJourney;

    @CCD(access = {DocumentAccess.class, SystemDocumentAccess.class})
    private List<ListValue<GeneralApplication>> genApps;

    @JsonUnwrapped(prefix = "casePartiesTab_")
    @CCD(access = {PartyVisibleTabAccess.class})
    private CasePartiesTab casePartiesTab;

    @JsonUnwrapped(prefix = "summaryTab_")
    @CCD(searchable = false, access = {PartyVisibleTabAccess.class})
    private SummaryTab summaryTab;

    @CCD(
        label = "Breathing space details",
        searchable = false,
        access = {InternalTabAccess.class}
    )
    private BreathingSpaceTabDetails breathingSpaceSummaryDetails;

    @JsonUnwrapped(prefix = "detailsTab_")
    @CCD(access = {PartyVisibleTabAccess.class})
    private CaseDetailsTab caseDetailsTab;

    /**
     * The case bundle's readable versions, newest first. In no tab, nor case file view: it is here so CDAM serves
     * each version to whoever can read it, and the case title links the newest.
     */
    @CCD(label = "Case bundles", searchable = false, access = {BundleReadAccess.class})
    private List<ListValue<UnlistedDocument>> caseBundles;

    @CCD(
        label = NOTE_LABEL,
        hint = "Add note detail, including relevant dates and people involved",
        typeOverride = TextArea
    )
    private String note;

    @CCD (
        label = "Note",
        access = {CaseNoteAccess.class},
        typeOverride = Collection,
        typeParameterOverride = "CaseNote")
    List<ListValue<CaseNote>> caseNotes;

    @CCD(
        label = JUDICIAL_NOTE_LABEL,
        hint = "You can enter up to 30,000 characters",
        typeOverride = TextArea
    )
    private String judicialNote;

    @CCD(searchable = false, access = {JudicialReadAccess.class})
    private String judicialNotesMarkdown;

    @CCD(
        label = "Draft order",
        hint = "Set out the order you want the judge to make, as the numbered paragraphs that follow "
            + "“It is ordered that”. You can paste it from a Word document.",
        typeOverride = FieldType.RichTextArea,
        access = DraftOrderAccess.class,
        inheritAccessFromParent = false,
        searchable = false
    )
    private String proposedOrderWording;

    @CCD(
        label = "${judicialNotesMarkdown}",
        typeOverride = Label,
        searchable = false,
        access = {JudicialReadAccess.class}
    )
    private String judicialNotesMarkdownLabel;

    @CCD(searchable = false, access = {InternalTabAccess.class})
    private String caseReviewDatesMarkdown;

    @CCD(
        label = "${caseReviewDatesMarkdown}",
        typeOverride = Label,
        searchable = false,
        access = {InternalTabAccess.class}
    )
    private String caseReviewDatesMarkdownLabel;

    @CCD(
        label = "Review date",
        min = 1
    )
    private List<ListValue<ReviewDate>> reviewDates;

    @CCD(
        access = {InternalCaseFlagAccess.class},
        label = "Case Flags"
    )
    private Flags caseFlags;

    @CCD(
        access = {InternalCaseFlagAccess.class},
        label = "Launch the flags screen"
    )

    private FlagLauncher flagLauncherInternal;

    @CCD(
        access = {InternalCaseFlagAccess.class, ExternalCaseFlagAccess.class},
        label = "Launch the external flags screen"
    )
    private FlagLauncher flagLauncherExternal;

    @CCD(
        access = {ExternalCaseFlagAccess.class},
        label = "Party support"
    )
    private List<ListValue<PartySupport>> partySupport;

    @CCD(
        access = {InternalCaseFlagAccess.class},
        label = "Requested support"
    )
    private List<ListValue<PartySupport>> supportReviewFlags;

    @CCD(access = {DefendantSolicitorAccess.class})
    private List<ListValue<Party>> allLinkedDefendants;

    @CCD(searchable = false, access = {DefendantSolicitorAccess.class})
    private YesOrNo hasUnsubmittedDefendantResponses;

    /**
     * The groups a role assignment's caseAccessGroupId is matched against. Derived on read rather
     * than stored - the name must be CaseAccessGroups to match what data store expects.
     */
    @JsonProperty("CaseAccessGroups")
    @CCD
    private List<ListValue<CaseAccessGroup>> caseAccessGroups;

    @CCD
    private String postCode;

    @CCD
    private String claimantNames;

    @CCD
    private String defendantNames;

    @CCD(label = "Which state are you moving the case to?",
        typeOverride = FixedList,
        typeParameterOverride = "CaseStateOption"
    )
    private CaseStateOption targetState;

    @CCD(
        label = "Add document",
        hint = "Upload a document to the system",
        searchable = false
    )
    private Document uploadSingleDocument;

    @CCD(access = {AcaSystemUserAccess.class})
    private ChangeOrganisationRequest<CaseRoleID> changeOrganisationRequestField;

    @JsonUnwrapped
    private AddPartyDetails addPartyDetails;

    @JsonUnwrapped
    private UpdatePartyDetails updatePartyDetails;

    @JsonUnwrapped
    private RemovePartyDetails removePartyDetails;

    @CCD(
        label = "Do you want to add, edit or cancel a hearing?",
        searchable = false
    )
    private ManageHearingOption manageHearingOption;

    @JsonUnwrapped(prefix = "hearing_")
    @CCD(searchable = false)
    private Hearing hearing;

    @JsonUnwrapped(prefix = "mhDraft_")
    @CCD(searchable = false)
    private Hearing manageHearingDraft;

    @CCD(searchable = false)
    private List<ListValue<Hearing>> hearingList;

    @CCD(searchable = false)
    private VerticalYesNo showManageHearingPage;

    @CCD(searchable = false)
    private String selectedHearingId;

    @CCD(label = "Which hearing do you want to manage?", searchable = false,
        typeOverride = FieldType.DynamicList)
    private DynamicStringList hearingSelection;

    @CCD(searchable = false)
    private String hearingLocation;

    // CCD assigns each event field to one page, so the selection page retains its own copy.
    @CCD(searchable = false)
    private String hearingSummaryLocation;

    @CCD(
        label = "Which defendant submitted this response?",
        typeOverride = FieldType.DynamicRadioList
    )
    private DynamicList defendantRadioList;

    @CCD(
        searchable = false,
        typeOverride = FieldType.DynamicMultiSelectList
    )
    private DynamicMultiSelectStringList partyMultiSelectionList;

    @CCD(
        searchable = false,
        typeOverride = FieldType.DynamicMultiSelectList
    )
    private DynamicMultiSelectStringList mhDraftPartyList;

    /**
     * The legal representative for a defendant on the case.
     */
    @JsonUnwrapped
    private LegalRepresentativeDetails legalRepresentativeDetails;

    @CCD(searchable = false, access = {DefendantSolicitorAccess.class})
    private YesOrNo legalRepUpdatedDetails;

    @CCD(label = "Are you sure you want to permanently delete this draft response? You will no longer be able "
        + "to view the details in the future.", searchable = false)
    private YesOrNo deleteDraftResponse;

    @CCD(
        access = {BailiffAccess.class},
        searchable = false
    )
    private WarrantReturn warrantReturn;

    @CCD(
        searchable = false,
        access = {BailiffAccess.class}
    )
    private EnforcementEventShowConditions enfShowConditions;

    @CCD(searchable = false, access = {DefendantSolicitorAccess.class})
    private YesOrNo hasDraftResponse;
    @CCD(
        typeOverride = CasePaymentHistoryViewer,
        access = {PaymentHistoryTabAccess.class}
    )
    private String casePaymentHistoryViewer;

    @CCD(searchable = false)
    private YesOrNo hasUnsubmittedEnforcementData;

    @JsonProperty("TTL")
    @CCD(
        typeOverride = FieldType.TTL
    )
    private TTL ttl;

    @CCD(label = "Are you sure you want to permanently delete this case? You will no longer be able to view "
            + "the details in the future.")
    private YesOrNo deleteDraftClaim;

    public boolean caseManagementR2Enabled() {
        return featureFlags != null && featureFlags.getCaseManagementR2Enabled() == VerticalYesNo.YES;
    }

    public boolean manageHearingR2Enabled() {
        return featureFlags != null && featureFlags.getManageHearingR2Enabled() == VerticalYesNo.YES;
    }

    public boolean hearingAndNotificationTabsEnabled() {
        return featureFlags != null && featureFlags.getHearingAndNotificationTabsEnabled() == VerticalYesNo.YES;
    }

    public boolean makeOrderEnabled() {
        return featureFlags != null && featureFlags.getMakeOrderEnabled() == VerticalYesNo.YES;
    }
}
