package uk.gov.hmcts.reform.pcs.ccd.event;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.SectionStatus;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskList;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskListSection;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskStatus;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class ClaimTaskListSectionsTest {

    private static final PCSCase ENGLAND = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND).build();
    private static final PCSCase WALES = PCSCase.builder().legislativeCountry(LegislativeCountry.WALES).build();

    @Test
    void shouldDeclareSectionsInTheOrderOfTheCitizenTaskListWithTheirGroups() {
        // Given
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", "resumePossessionClaim");
        List.of(ClaimTaskListSections.aboutYou(), ClaimTaskListSections.aboutTheDefendants(),
                ClaimTaskListSections.aboutTheTenancy(), ClaimTaskListSections.aboutTheNotice(),
                ClaimTaskListSections.proofOfRentArrears(data -> true), ClaimTaskListSections.circumstances(),
                ClaimTaskListSections.uploadDocuments(), ClaimTaskListSections.checkYourAnswersAndSubmit())
            .forEach(taskList::addSection);

        // Then
        assertThat(taskList.getSections())
            .extracting(TaskListSection::getGroup, TaskListSection::getTitle)
            .containsExactly(
                tuple("1. Your claim", "About you and your contact preferences"),
                tuple("1. Your claim", "About the defendants"),
                tuple("1. Your claim",
                                                    "About the tenancy and your grounds for possession"),
                tuple("1. Your claim", "About the notice you served"),
                tuple("1. Your claim", "Proof of rent arrears"),
                tuple("1. Your claim", "Circumstances"),
                tuple("2. Provide evidence", "Upload documents"),
                tuple("3. Review and submit", "Check your answers and submit"));
    }

    @Test
    void shouldEnterAboutYouAtClaimMadeForOnlyWhenPrivateLandlordFlagIsOn() {
        PCSCase flagOn = ENGLAND.toBuilder()
            .featureFlags(FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.YES).build())
            .build();

        assertThat(ClaimTaskListSections.aboutYou().entryPageFor(flagOn)).isEqualTo("claimMadeForPage");
        assertThat(ClaimTaskListSections.aboutYou().entryPageFor(ENGLAND)).isEqualTo("claimantInformation");
    }

    @Test
    void shouldEnterTenancySectionByCountry() {
        assertThat(ClaimTaskListSections.aboutTheTenancy().entryPageFor(ENGLAND)).isEqualTo("tenancyLicenceDetails");
        assertThat(ClaimTaskListSections.aboutTheTenancy().entryPageFor(WALES))
            .isEqualTo("OccupationLicenceDetailsWales");
    }

    @Test
    void shouldEnterNoticeSectionByCountry() {
        assertThat(ClaimTaskListSections.aboutTheNotice().entryPageFor(ENGLAND)).isEqualTo("checkingNotice");
        assertThat(ClaimTaskListSections.aboutTheNotice().entryPageFor(WALES)).isEqualTo("walesCheckingNotice");
    }

    @Test
    void shouldCompleteNoticeSectionAtNoticeDetailsOnlyWhenNoticeWasServed() {
        TaskListSection<PCSCase> notice = ClaimTaskListSections.aboutTheNotice();

        PCSCase served = ENGLAND.toBuilder().noticeServed(YesOrNo.YES).build();
        PCSCase notServed = ENGLAND.toBuilder().noticeServed(YesOrNo.NO).build();
        PCSCase walesServed = WALES.toBuilder()
            .walesNoticeDetails(WalesNoticeDetails.builder().noticeServed(YesOrNo.YES).build())
            .build();

        assertThat(notice.terminalPagesFor(served)).containsExactly("noticeDetails");
        assertThat(notice.terminalPagesFor(walesServed)).containsExactly("noticeDetails");
        assertThat(notice.terminalPagesFor(notServed)).containsExactlyInAnyOrder("checkingNotice",
                                                                                 "walesCheckingNotice");
    }

    @Test
    void shouldShowProofOfRentArrearsOnlyWhenTheAnswersClaimRentArrears() {
        TaskListSection<PCSCase> applies = ClaimTaskListSections.proofOfRentArrears(data -> true);
        TaskListSection<PCSCase> doesNotApply = ClaimTaskListSections.proofOfRentArrears(data -> false);

        assertThat(applies.appliesTo(ENGLAND)).isTrue();
        assertThat(doesNotApply.appliesTo(ENGLAND)).isFalse();
        assertThat(applies.entryPageFor(ENGLAND)).isEqualTo("rentDetails");
    }

    @Test
    void shouldCompleteCircumstancesAtTheLastPageThatAppliesToTheClaimantType() {
        TaskListSection<PCSCase> circumstances = ClaimTaskListSections.circumstances();

        PCSCase privateLandlord = ENGLAND.toBuilder().claimantTypePrivateLandlord(YesOrNo.YES).build();
        PCSCase withUnderlessee = ENGLAND.toBuilder().hasUnderlesseeOrMortgagee(VerticalYesNo.YES).build();

        assertThat(circumstances.terminalPagesFor(privateLandlord)).containsExactly("additionalReasonsForPossession");
        assertThat(circumstances.terminalPagesFor(withUnderlessee)).containsExactly("underlesseeMortgageeDetails");
        assertThat(circumstances.terminalPagesFor(ENGLAND))
            .containsExactly("underlesseeMortgageeEntitledToClaimRelief");
    }

    @Test
    void shouldCompleteUploadDocumentsAtTheLastPageThatAppliesToTheClaim() {
        TaskListSection<PCSCase> uploads = ClaimTaskListSections.uploadDocuments();

        PCSCase englandUploading = ENGLAND.toBuilder().wantToUploadDocuments(VerticalYesNo.YES).build();
        PCSCase englandNotUploading = ENGLAND.toBuilder().wantToUploadDocuments(VerticalYesNo.NO).build();

        assertThat(uploads.terminalPagesFor(englandUploading)).containsExactly("uploadAdditionalDocuments");
        assertThat(uploads.terminalPagesFor(englandNotUploading)).containsExactly("wantToUploadDocuments");
        assertThat(uploads.terminalPagesFor(WALES)).containsExactly("documentsYouveUploadedChecklist");
        assertThat(uploads.entryPageFor(WALES)).isEqualTo("uploadRequiredDocumentsWales");
        assertThat(uploads.entryPageFor(ENGLAND)).isEqualTo("wantToUploadDocuments");
    }

    @Test
    void shouldHoldSectionsUntilTheSectionsTheyRequireHaveAllTheirQuestionsAnswered() {
        // Given
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", "resumePossessionClaim");
        TaskListSection<PCSCase> aboutYou = ClaimTaskListSections.aboutYou();
        taskList.addSection(aboutYou);
        aboutYou.addPage("claimantInformation");
        aboutYou.addPage("contactPreferences");
        List.of(ClaimTaskListSections.aboutTheDefendants(), ClaimTaskListSections.aboutTheTenancy(),
                ClaimTaskListSections.aboutTheNotice(), ClaimTaskListSections.proofOfRentArrears(data -> true),
                ClaimTaskListSections.circumstances(), ClaimTaskListSections.uploadDocuments())
            .forEach(section -> {
                taskList.addSection(section);
                section.addPage(section.getId() + "-page");
            });
        PCSCase rentApplies = ENGLAND;

        // When
        List<TaskStatus> beforeAboutYou = statusesOf(taskList, rentApplies, Set.of("claimantInformation"));
        List<TaskStatus> afterAboutYou = statusesOf(taskList, rentApplies, Set.of("contactPreferences"));
        List<TaskStatus> afterTenancy = statusesOf(taskList, rentApplies,
                                                   Set.of("contactPreferences", "mediationAndSettlement"));
        List<TaskStatus> afterNotice = statusesOf(taskList, rentApplies,
            Set.of("contactPreferences", "mediationAndSettlement", "checkingNotice"));

        // Then: sections are defendants, tenancy, notice, rent arrears, circumstances and upload documents
        assertThat(beforeAboutYou).containsExactly(
            TaskStatus.IN_PROGRESS, TaskStatus.AVAILABLE, TaskStatus.AVAILABLE, TaskStatus.NOT_AVAILABLE_YET,
            TaskStatus.NOT_AVAILABLE_YET, TaskStatus.AVAILABLE, TaskStatus.AVAILABLE);
        assertThat(afterAboutYou).containsExactly(
            TaskStatus.DONE, TaskStatus.AVAILABLE, TaskStatus.AVAILABLE, TaskStatus.NOT_AVAILABLE_YET,
            TaskStatus.NOT_AVAILABLE_YET, TaskStatus.AVAILABLE, TaskStatus.AVAILABLE);
        assertThat(afterTenancy).containsExactly(
            TaskStatus.DONE, TaskStatus.AVAILABLE, TaskStatus.DONE, TaskStatus.AVAILABLE,
            TaskStatus.NOT_AVAILABLE_YET, TaskStatus.AVAILABLE, TaskStatus.AVAILABLE);
        assertThat(afterNotice).containsExactly(
            TaskStatus.DONE, TaskStatus.AVAILABLE, TaskStatus.DONE, TaskStatus.DONE,
            TaskStatus.AVAILABLE, TaskStatus.AVAILABLE, TaskStatus.AVAILABLE);
    }

    @Test
    void shouldDeclareEveryTerminalPageOfASectionWhoseTerminalPageDependsOnTheData() {
        List<TaskListSection<PCSCase>> sections = List.of(
            ClaimTaskListSections.aboutYou(), ClaimTaskListSections.aboutTheDefendants(),
            ClaimTaskListSections.aboutTheTenancy(), ClaimTaskListSections.aboutTheNotice(),
            ClaimTaskListSections.proofOfRentArrears(data -> true), ClaimTaskListSections.circumstances(),
            ClaimTaskListSections.uploadDocuments(), ClaimTaskListSections.checkYourAnswersAndSubmit());
        FeatureFlags liveFlags = FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.YES).build();

        Map<String, Set<Set<String>>> declared = new HashMap<>();
        for (LegislativeCountry country : List.of(LegislativeCountry.ENGLAND, LegislativeCountry.WALES)) {
            for (YesOrNo privateLandlord : java.util.Arrays.asList(YesOrNo.YES, null)) {
                for (YesOrNo noticeServed : java.util.Arrays.asList(YesOrNo.YES, YesOrNo.NO, null)) {
                    for (VerticalYesNo underlessee : java.util.Arrays.asList(VerticalYesNo.YES, VerticalYesNo.NO)) {
                        for (VerticalYesNo upload : java.util.Arrays.asList(VerticalYesNo.YES, VerticalYesNo.NO)) {
                            for (FeatureFlags flags : java.util.Arrays.asList(liveFlags, null)) {
                                PCSCase data = PCSCase.builder().legislativeCountry(country)
                                    .claimantTypePrivateLandlord(privateLandlord).noticeServed(noticeServed)
                                    .walesNoticeDetails(WalesNoticeDetails.builder().noticeServed(noticeServed)
                                                            .build())
                                    .hasUnderlesseeOrMortgagee(underlessee).wantToUploadDocuments(upload)
                                    .featureFlags(flags).build();
                                sections.forEach(section -> declared
                                    .computeIfAbsent(section.getId(), id -> new HashSet<>())
                                    .add(section.allTerminalPagesFor(data)));
                            }
                        }
                    }
                }
            }
        }
        declared.forEach((sectionId, pages) -> assertThat(pages).as("section %s", sectionId).hasSize(1));
    }

    private static final TaskList.QuestionProgress ANSWERED = new TaskList.QuestionProgress(1, 1);

    private static List<TaskStatus> statusesOf(TaskList<PCSCase> taskList, PCSCase data,
                                               Set<String> savedPageIds) {
        return sectionStatuses(taskList, data, savedPageIds).stream().map(status -> status.status()).toList();
    }

    private static List<SectionStatus<PCSCase>> sectionStatuses(TaskList<PCSCase> taskList, PCSCase data,
                                                                Set<String> savedPageIds) {
        return taskList.statuses(
            data, savedPageIds,
            section -> section.getPageIds().stream().anyMatch(savedPageIds::contains)
                    || section.allTerminalPagesFor(data).stream().anyMatch(savedPageIds::contains)
                ? ANSWERED : new TaskList.QuestionProgress(1, 0));
    }

    @Test
    void shouldHoldSubmitSectionUntilEveryOtherApplicableSectionIsDone() {
        // Given
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", "resumePossessionClaim");
        TaskListSection<PCSCase> defendants = ClaimTaskListSections.aboutTheDefendants();
        TaskListSection<PCSCase> submit = ClaimTaskListSections.checkYourAnswersAndSubmit();
        taskList.addSection(defendants);
        defendants.addPage("defendantsDetails");
        taskList.addSection(submit);
        submit.addPage("generalApplication");

        // Then
        assertThat(sectionStatuses(taskList, ENGLAND, Set.of()).getLast().status())
            .isEqualTo(TaskStatus.NOT_AVAILABLE_YET);
        assertThat(sectionStatuses(taskList, ENGLAND, Set.of("defendantsDetails")).getLast().status())
            .isEqualTo(TaskStatus.AVAILABLE);
    }

    @Test
    void shouldEnterTheFinalSectionAtTheClaimSummaryAndCompleteItAtTheStatementOfTruth() {
        TaskListSection<PCSCase> submit = ClaimTaskListSections.checkYourAnswersAndSubmit();

        assertThat(submit.entryPageFor(ENGLAND)).isEqualTo("claimSummary");
        assertThat(submit.terminalPagesFor(ENGLAND)).containsExactly("statementOfTruth");
    }

    @Test
    void shouldReportEveryTerminalPageTheNoticeSectionCanHave() {
        assertThat(ClaimTaskListSections.aboutTheNotice().allTerminalPagesFor(ENGLAND))
            .containsExactlyInAnyOrder("noticeDetails", "checkingNotice", "walesCheckingNotice");
        assertThat(ClaimTaskListSections.aboutTheDefendants().allTerminalPagesFor(ENGLAND))
            .containsExactly("defendantsDetails");
    }

    @Test
    void shouldKeepCircumstancesAvailableWhenOnlyAboutYouHasBeenWorkedOn() {
        // Given
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", "resumePossessionClaim");
        TaskListSection<PCSCase> aboutYou = ClaimTaskListSections.aboutYou();
        taskList.addSection(aboutYou);
        aboutYou.addPage("contactPreferences");
        TaskListSection<PCSCase> circumstances = ClaimTaskListSections.circumstances();
        taskList.addSection(circumstances);
        circumstances.addPage("claimantCircumstances");

        // When: About you is done and has been saved, and nothing of Circumstances has
        List<SectionStatus<PCSCase>> statuses = taskList.statuses(
            ENGLAND, Set.of("contactPreferences"),
            section -> section == aboutYou ? ANSWERED : TaskList.QuestionProgress.NONE);

        // Then
        assertThat(statuses).extracting(SectionStatus::status)
            .containsExactly(TaskStatus.DONE, TaskStatus.AVAILABLE);
    }

}
