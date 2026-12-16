package uk.gov.hmcts.reform.pcs.ccd.event;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.reform.pcs.ccd.CaseType;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClaimSummaryPage;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskList;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskListSection;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskListTab;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.List;
import java.util.Set;

import static uk.gov.hmcts.ccd.sdk.type.YesOrNo.YES;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClaimMadeForPage.PAGE_ID;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.OccupationLicenceDetailsWalesPage.OCCUPATION_CONTRACT_DETAILS;

/**
 * The task list sections of the legal representative's make a claim event. Each call returns a new section,
 * which collects its pages as they are added to the event.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClaimTaskListSections {

    public static final TaskListTab.Wording WORDING = new TaskListTab.Wording(
        "Provide more details about your claim",
        "Your answers will be saved from this point so you can return to your draft later.",
        "Resume claim",
        "You've already answered some questions about this claim.",
        "Start again",
        "Cancel");

    private static final String ABOUT_YOU = "about-you";
    private static final String TENANCY = "tenancy-and-grounds";
    private static final String NOTICE = "notice";
    private static final String YOUR_CLAIM = "1. Your claim";
    private static final String PROVIDE_EVIDENCE = "2. Provide evidence";
    private static final String REVIEW_AND_SUBMIT = "3. Review and submit";

    private static final String CLAIMANT_INFORMATION = "claimantInformation";
    private static final String CONTACT_PREFERENCES = "contactPreferences";
    private static final String DEFENDANTS_DETAILS = "defendantsDetails";
    private static final String TENANCY_LICENCE_DETAILS = "tenancyLicenceDetails";
    private static final String MEDIATION_AND_SETTLEMENT = "mediationAndSettlement";
    private static final String CHECKING_NOTICE = "checkingNotice";
    private static final String WALES_CHECKING_NOTICE = "walesCheckingNotice";
    private static final String NOTICE_DETAILS = "noticeDetails";
    private static final String RENT_DETAILS = "rentDetails";
    private static final String MONEY_JUDGMENT = "moneyJudgment";
    private static final String CLAIMANT_CIRCUMSTANCES = "claimantCircumstances";
    private static final String ADDITIONAL_REASONS = "additionalReasonsForPossession";
    private static final String UNDERLESSEE_ENTITLED = "underlesseeMortgageeEntitledToClaimRelief";
    private static final String UNDERLESSEE_DETAILS = "underlesseeMortgageeDetails";
    private static final String UPLOAD_REQUIRED_DOCUMENTS_WALES = "uploadRequiredDocumentsWales";
    private static final String WANT_TO_UPLOAD_DOCUMENTS = "wantToUploadDocuments";
    private static final String UPLOAD_ADDITIONAL_DOCUMENTS = "uploadAdditionalDocuments";
    private static final String DOCUMENTS_CHECKLIST = "documentsYouveUploadedChecklist";
    private static final String STATEMENT_OF_TRUTH = "statementOfTruth";

    /**
     * The task list of the make a claim event, as the case tab shows it. The event adds the same sections to its
     * own task list as it adds their pages.
     */
    public static TaskList<PCSCase> taskList() {
        TaskList<PCSCase> taskList = new TaskList<>(
            CaseType.getJurisdictionId(), CaseType.getCaseType(), EventId.resumePossessionClaim.name());
        List.of(aboutYou(), aboutTheDefendants(), aboutTheTenancy(), aboutTheNotice(), proofOfRentArrears(),
                circumstances(), uploadDocuments(), checkYourAnswersAndSubmit())
            .forEach(taskList::addSection);
        return taskList;
    }

    static TaskListSection<PCSCase> aboutYou() {
        return TaskListSection.<PCSCase>builder(ABOUT_YOU, "About you and your contact preferences", YOUR_CLAIM)
            .entryPage(data -> FeatureFlags.isLrPrivateLandlordMakeAClaimEnabled(data) ? PAGE_ID
                                                                                        : CLAIMANT_INFORMATION)
            .terminalPages(CONTACT_PREFERENCES)
            .build();
    }

    static TaskListSection<PCSCase> aboutTheDefendants() {
        return TaskListSection.<PCSCase>builder("defendants", "About the defendants", YOUR_CLAIM)
            .requires(ABOUT_YOU)
            .terminalPages(DEFENDANTS_DETAILS)
            .build();
    }

    static TaskListSection<PCSCase> aboutTheTenancy() {
        return TaskListSection.<PCSCase>builder(
                TENANCY, "About the tenancy and your grounds for possession", YOUR_CLAIM)
            .requires(ABOUT_YOU)
            .entryPage(data -> isWales(data) ? OCCUPATION_CONTRACT_DETAILS : TENANCY_LICENCE_DETAILS)
            .terminalPages(MEDIATION_AND_SETTLEMENT)
            .build();
    }

    static TaskListSection<PCSCase> aboutTheNotice() {
        return TaskListSection.<PCSCase>builder(NOTICE, "About the notice you served", YOUR_CLAIM)
            .requires(ABOUT_YOU, TENANCY)
            .possibleTerminalPages(NOTICE_DETAILS, CHECKING_NOTICE, WALES_CHECKING_NOTICE)
            .entryPage(data -> isWales(data) ? WALES_CHECKING_NOTICE : CHECKING_NOTICE)
            .terminalPages(data -> data.noticeServedForCountry() == YES
                ? Set.of(NOTICE_DETAILS)
                : Set.of(CHECKING_NOTICE, WALES_CHECKING_NOTICE))
            .build();
    }

    static TaskListSection<PCSCase> proofOfRentArrears() {
        return TaskListSection.<PCSCase>builder("rent-arrears", "Proof of rent arrears", YOUR_CLAIM)
            .requires(ABOUT_YOU, TENANCY, NOTICE)
            .appliesWhen(data -> data.getShowRentSectionPage() == YES)
            .entryPage(data -> RENT_DETAILS)
            .terminalPages(MONEY_JUDGMENT)
            .build();
    }

    static TaskListSection<PCSCase> circumstances() {
        return TaskListSection.<PCSCase>builder("circumstances", "Circumstances", YOUR_CLAIM)
            .requires(ABOUT_YOU)
            .entryPage(data -> CLAIMANT_CIRCUMSTANCES)
            .terminalPages(ClaimTaskListSections::circumstancesTerminalPages)
            .possibleTerminalPages(ADDITIONAL_REASONS, UNDERLESSEE_DETAILS, UNDERLESSEE_ENTITLED)
            .build();
    }

    static TaskListSection<PCSCase> uploadDocuments() {
        return TaskListSection.<PCSCase>builder("upload-documents", "Upload documents", PROVIDE_EVIDENCE)
            .requires(ABOUT_YOU)
            .entryPage(data -> isWales(data) ? UPLOAD_REQUIRED_DOCUMENTS_WALES : WANT_TO_UPLOAD_DOCUMENTS)
            .terminalPages(ClaimTaskListSections::uploadTerminalPages)
            .possibleTerminalPages(DOCUMENTS_CHECKLIST, UPLOAD_ADDITIONAL_DOCUMENTS, WANT_TO_UPLOAD_DOCUMENTS)
            .build();
    }

    static TaskListSection<PCSCase> checkYourAnswersAndSubmit() {
        return TaskListSection.<PCSCase>builder(
                "check-and-submit", "Check your answers and submit", REVIEW_AND_SUBMIT)
            .entryPage(data -> ClaimSummaryPage.PAGE_ID)
            .terminalPages(STATEMENT_OF_TRUTH)
            .requiresOtherSectionsDone()
            .build();
    }

    private static boolean isWales(PCSCase data) {
        return data.getLegislativeCountry() == LegislativeCountry.WALES;
    }

    private static Set<String> circumstancesTerminalPages(PCSCase data) {
        if (data.isPrivateLandlordCase()) {
            return Set.of(ADDITIONAL_REASONS);
        }
        return data.getHasUnderlesseeOrMortgagee() == VerticalYesNo.YES
            ? Set.of(UNDERLESSEE_DETAILS)
            : Set.of(UNDERLESSEE_ENTITLED);
    }

    private static Set<String> uploadTerminalPages(PCSCase data) {
        if (isWales(data) && walesChecklistApplies(data.getFeatureFlags())) {
            return Set.of(DOCUMENTS_CHECKLIST);
        }
        return data.getWantToUploadDocuments() == VerticalYesNo.YES
            ? Set.of(UPLOAD_ADDITIONAL_DOCUMENTS)
            : Set.of(WANT_TO_UPLOAD_DOCUMENTS);
    }

    private static boolean walesChecklistApplies(FeatureFlags flags) {
        return flags != null
            && flags.getRelease1dot2Enabled() == VerticalYesNo.YES
            && flags.getWalesMakeAClaimEnabled() == VerticalYesNo.YES;
    }
}
