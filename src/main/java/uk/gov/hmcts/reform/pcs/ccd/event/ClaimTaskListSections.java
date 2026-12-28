package uk.gov.hmcts.reform.pcs.ccd.event;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.reform.pcs.ccd.common.TaskListSectionDeclaration;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClaimMadeForPage;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.Set;
import java.util.function.Predicate;

import static uk.gov.hmcts.ccd.sdk.type.YesOrNo.YES;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.OccupationLicenceDetailsWalesPage.OCCUPATION_CONTRACT_DETAILS;

/**
 * The task list sections of the legal representative's make a claim event. The event declares each one where its
 * pages start, and the SDK collects the pages that follow it.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClaimTaskListSections {

    public static final String TAB_ID = "nextSteps";
    public static final String ABOUT_YOU = "about-you";
    public static final String UPLOAD_DOCUMENTS = "upload-documents";
    public static final String CHECK_AND_SUBMIT = "check-and-submit";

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

    public static TaskListSectionDeclaration aboutYou() {
        return new TaskListSectionDeclaration(ABOUT_YOU, "About you and your contact preferences", section -> section
            .group(YOUR_CLAIM)
            .entryPage(data -> FeatureFlags.isLrPrivateLandlordMakeAClaimEnabled(data)
                ? ClaimMadeForPage.PAGE_ID : CLAIMANT_INFORMATION)
            .completedBy(CONTACT_PREFERENCES));
    }

    public static TaskListSectionDeclaration aboutTheDefendants() {
        return new TaskListSectionDeclaration("defendants", "About the defendants", section -> section
            .group(YOUR_CLAIM)
            .requires(ABOUT_YOU)
            .completedBy(DEFENDANTS_DETAILS));
    }

    public static TaskListSectionDeclaration aboutTheTenancy() {
        return new TaskListSectionDeclaration(TENANCY, "About the tenancy and your grounds for possession",
            section -> section
                .group(YOUR_CLAIM)
                .requires(ABOUT_YOU)
                .entryPage(data -> isWales(data) ? OCCUPATION_CONTRACT_DETAILS : TENANCY_LICENCE_DETAILS)
                .completedBy(MEDIATION_AND_SETTLEMENT));
    }

    public static TaskListSectionDeclaration aboutTheNotice() {
        return new TaskListSectionDeclaration(NOTICE, "About the notice you served", section -> section
            .group(YOUR_CLAIM)
            .requires(ABOUT_YOU, TENANCY)
            .possibleCompletedBy(NOTICE_DETAILS, CHECKING_NOTICE, WALES_CHECKING_NOTICE)
            .entryPage(data -> isWales(data) ? WALES_CHECKING_NOTICE : CHECKING_NOTICE)
            .completedBy(data -> data.noticeServedForCountry() == YES
                ? Set.of(NOTICE_DETAILS)
                : Set.of(CHECKING_NOTICE, WALES_CHECKING_NOTICE)));
    }

    /**
     * The section that proves rent arrears, which applies when the answers make the claim one for rent arrears.
     *
     * @param claimsRentArrears whether the answers make the claim one for rent arrears
     */
    public static TaskListSectionDeclaration proofOfRentArrears(Predicate<PCSCase> claimsRentArrears) {
        return new TaskListSectionDeclaration("rent-arrears", "Proof of rent arrears", section -> section
            .group(YOUR_CLAIM)
            .requires(ABOUT_YOU, TENANCY, NOTICE)
            .appliesWhen(claimsRentArrears)
            .entryPage(data -> RENT_DETAILS)
            .completedBy(MONEY_JUDGMENT));
    }

    public static TaskListSectionDeclaration circumstances() {
        return new TaskListSectionDeclaration("circumstances", "Circumstances", section -> section
            .group(YOUR_CLAIM)
            .requires(ABOUT_YOU)
            .entryPage(data -> CLAIMANT_CIRCUMSTANCES)
            .completedBy(ClaimTaskListSections::circumstancesCompletingPages)
            .possibleCompletedBy(ADDITIONAL_REASONS, UNDERLESSEE_DETAILS, UNDERLESSEE_ENTITLED));
    }

    public static TaskListSectionDeclaration uploadDocuments() {
        return new TaskListSectionDeclaration(UPLOAD_DOCUMENTS, "Upload documents", section -> section
            .group(PROVIDE_EVIDENCE)
            .requires(ABOUT_YOU)
            .entryPage(data -> isWales(data) ? UPLOAD_REQUIRED_DOCUMENTS_WALES : WANT_TO_UPLOAD_DOCUMENTS)
            .completedBy(ClaimTaskListSections::uploadCompletingPages)
            .possibleCompletedBy(DOCUMENTS_CHECKLIST, UPLOAD_ADDITIONAL_DOCUMENTS, WANT_TO_UPLOAD_DOCUMENTS));
    }

    public static TaskListSectionDeclaration checkYourAnswersAndSubmit() {
        return new TaskListSectionDeclaration(CHECK_AND_SUBMIT, "Check your answers and submit", section -> section
            .group(REVIEW_AND_SUBMIT)
            // Only submitting the claim completes it, and a submitted claim has no task list, so no saved page
            // confirms the section. Without a rule the SDK would take its last shown page, which "Save it for
            // later" saves.
            .completedBy(data -> Set.of()));
    }

    private static boolean isWales(PCSCase data) {
        return data.getLegislativeCountry() == LegislativeCountry.WALES;
    }

    private static Set<String> circumstancesCompletingPages(PCSCase data) {
        if (data.isPrivateLandlordCase()) {
            return Set.of(ADDITIONAL_REASONS);
        }
        return data.getHasUnderlesseeOrMortgagee() == VerticalYesNo.YES
            ? Set.of(UNDERLESSEE_DETAILS)
            : Set.of(UNDERLESSEE_ENTITLED);
    }

    private static Set<String> uploadCompletingPages(PCSCase data) {
        if (isWales(data)) {
            return Set.of(DOCUMENTS_CHECKLIST);
        }
        return data.getWantToUploadDocuments() == VerticalYesNo.YES
            ? Set.of(UPLOAD_ADDITIONAL_DOCUMENTS)
            : Set.of(WANT_TO_UPLOAD_DOCUMENTS);
    }
}
