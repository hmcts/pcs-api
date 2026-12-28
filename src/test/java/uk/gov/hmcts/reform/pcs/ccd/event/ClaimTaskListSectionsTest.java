package uk.gov.hmcts.reform.pcs.ccd.event;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListSection;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.common.TaskListSectionDeclaration;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;

class ClaimTaskListSectionsTest {

    private static final PCSCase ENGLAND = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND).build();
    private static final PCSCase WALES = PCSCase.builder().legislativeCountry(LegislativeCountry.WALES).build();

    @Test
    void shouldEnterAboutYouAtClaimMadeForOnlyWhenPrivateLandlordFlagIsOn() {
        PCSCase flagOn = ENGLAND.toBuilder()
            .featureFlags(FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.YES).build())
            .build();

        TaskListSection<PCSCase> aboutYou = build(ClaimTaskListSections.aboutYou(), "claimMadeForPage",
                                                  "claimantInformation", "contactPreferences");

        assertThat(aboutYou.entryPageFor(flagOn)).isEqualTo("claimMadeForPage");
        assertThat(aboutYou.entryPageFor(ENGLAND)).isEqualTo("claimantInformation");
    }

    @Test
    void shouldEnterTenancySectionByCountry() {
        TaskListSection<PCSCase> tenancy = build(ClaimTaskListSections.aboutTheTenancy(),
            "tenancyLicenceDetails", "OccupationLicenceDetailsWales", "mediationAndSettlement");

        assertThat(tenancy.entryPageFor(ENGLAND)).isEqualTo("tenancyLicenceDetails");
        assertThat(tenancy.entryPageFor(WALES)).isEqualTo("OccupationLicenceDetailsWales");
    }

    @Test
    void shouldEnterNoticeSectionByCountry() {
        TaskListSection<PCSCase> notice = noticeSection();

        assertThat(notice.entryPageFor(ENGLAND)).isEqualTo("checkingNotice");
        assertThat(notice.entryPageFor(WALES)).isEqualTo("walesCheckingNotice");
    }

    @Test
    void shouldCompleteNoticeSectionAtNoticeDetailsOnlyWhenNoticeWasServed() {
        TaskListSection<PCSCase> notice = noticeSection();

        PCSCase served = ENGLAND.toBuilder().noticeServed(YesOrNo.YES).build();
        PCSCase notServed = ENGLAND.toBuilder().noticeServed(YesOrNo.NO).build();
        PCSCase walesServed = WALES.toBuilder()
            .walesNoticeDetails(WalesNoticeDetails.builder().noticeServed(YesOrNo.YES).build())
            .build();

        assertThat(notice.completedByFor(served)).containsExactly("noticeDetails");
        assertThat(notice.completedByFor(walesServed)).containsExactly("noticeDetails");
        assertThat(notice.completedByFor(notServed)).containsExactlyInAnyOrder("checkingNotice",
                                                                               "walesCheckingNotice");
    }

    @Test
    void shouldShowProofOfRentArrearsOnlyWhenTheAnswersClaimRentArrears() {
        TaskListSection<PCSCase> applies = rentArrears(data -> true);
        TaskListSection<PCSCase> doesNotApply = rentArrears(data -> false);

        assertThat(applies.appliesTo(ENGLAND)).isTrue();
        assertThat(doesNotApply.appliesTo(ENGLAND)).isFalse();
        assertThat(applies.entryPageFor(ENGLAND)).isEqualTo("rentDetails");
        assertThat(applies.getRequiredSectionIds()).containsExactlyInAnyOrder("about-you", "tenancy-and-grounds",
                                                                              "notice");
    }

    @Test
    void shouldCompleteCircumstancesAtTheLastPageThatAppliesToTheClaimantType() {
        TaskListSection<PCSCase> circumstances = build(ClaimTaskListSections.circumstances(),
            "claimantCircumstances", "additionalReasonsForPossession",
            "underlesseeMortgageeEntitledToClaimRelief", "underlesseeMortgageeDetails");

        PCSCase privateLandlord = ENGLAND.toBuilder().claimantTypePrivateLandlord(YesOrNo.YES).build();
        PCSCase withUnderlessee = ENGLAND.toBuilder().hasUnderlesseeOrMortgagee(VerticalYesNo.YES).build();

        assertThat(circumstances.completedByFor(privateLandlord)).containsExactly("additionalReasonsForPossession");
        assertThat(circumstances.completedByFor(withUnderlessee)).containsExactly("underlesseeMortgageeDetails");
        assertThat(circumstances.completedByFor(ENGLAND))
            .containsExactly("underlesseeMortgageeEntitledToClaimRelief");
    }

    @Test
    void shouldCompleteUploadDocumentsAtTheLastPageThatAppliesToTheClaim() {
        TaskListSection<PCSCase> uploads = build(ClaimTaskListSections.uploadDocuments(),
            "uploadRequiredDocumentsWales", "wantToUploadDocuments", "uploadAdditionalDocuments",
            "documentsYouveUploadedChecklist");

        PCSCase englandUploading = ENGLAND.toBuilder().wantToUploadDocuments(VerticalYesNo.YES).build();
        PCSCase englandNotUploading = ENGLAND.toBuilder().wantToUploadDocuments(VerticalYesNo.NO).build();

        assertThat(uploads.completedByFor(englandUploading)).containsExactly("uploadAdditionalDocuments");
        assertThat(uploads.completedByFor(englandNotUploading)).containsExactly("wantToUploadDocuments");
        assertThat(uploads.completedByFor(WALES)).containsExactly("documentsYouveUploadedChecklist");
        assertThat(uploads.entryPageFor(WALES)).isEqualTo("uploadRequiredDocumentsWales");
        assertThat(uploads.entryPageFor(ENGLAND)).isEqualTo("wantToUploadDocuments");
    }

    @Test
    void shouldRequireAboutYouBeforeEverySectionButTheLastOne() {
        assertThat(build(ClaimTaskListSections.aboutYou(), "page").getRequiredSectionIds()).isEmpty();
        assertThat(build(ClaimTaskListSections.aboutTheDefendants(), "page").getRequiredSectionIds())
            .containsExactly("about-you");
        assertThat(build(ClaimTaskListSections.circumstances(), "page").getRequiredSectionIds())
            .containsExactly("about-you");
        assertThat(build(ClaimTaskListSections.uploadDocuments(), "page").getRequiredSectionIds())
            .containsExactly("about-you");
        assertThat(build(ClaimTaskListSections.checkYourAnswersAndSubmit(), "page").getRequiredSectionIds())
            .isEmpty();
    }

    @Test
    void shouldDeclareEveryCompletingPageOfASectionWhoseCompletingPageDependsOnTheData() {
        List<TaskListSectionDeclaration> declarations = List.of(
            ClaimTaskListSections.aboutYou(), ClaimTaskListSections.aboutTheDefendants(),
            ClaimTaskListSections.aboutTheTenancy(), ClaimTaskListSections.aboutTheNotice(),
            ClaimTaskListSections.proofOfRentArrears(data -> true), ClaimTaskListSections.circumstances(),
            ClaimTaskListSections.uploadDocuments(), ClaimTaskListSections.checkYourAnswersAndSubmit());
        FeatureFlags liveFlags = FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.YES).build();

        Map<String, Set<Set<String>>> declared = new HashMap<>();
        for (LegislativeCountry country : List.of(LegislativeCountry.ENGLAND, LegislativeCountry.WALES)) {
            for (YesOrNo privateLandlord : Arrays.asList(YesOrNo.YES, null)) {
                for (YesOrNo noticeServed : Arrays.asList(YesOrNo.YES, YesOrNo.NO, null)) {
                    for (VerticalYesNo underlessee : Arrays.asList(VerticalYesNo.YES, VerticalYesNo.NO)) {
                        for (VerticalYesNo upload : Arrays.asList(VerticalYesNo.YES, VerticalYesNo.NO)) {
                            for (FeatureFlags flags : Arrays.asList(liveFlags, null)) {
                                PCSCase data = PCSCase.builder().legislativeCountry(country)
                                    .claimantTypePrivateLandlord(privateLandlord).noticeServed(noticeServed)
                                    .walesNoticeDetails(WalesNoticeDetails.builder().noticeServed(noticeServed)
                                                            .build())
                                    .hasUnderlesseeOrMortgagee(underlessee).wantToUploadDocuments(upload)
                                    .featureFlags(flags).build();
                                declarations.forEach(declaration -> {
                                    TaskListSection<PCSCase> section = rules(declaration);
                                    addEveryPage(section);
                                    declared.computeIfAbsent(declaration.id(), id -> new HashSet<>())
                                        .add(section.allCompletedByFor(data, Set.of()));
                                });
                            }
                        }
                    }
                }
            }
        }
        declared.forEach((sectionId, pages) -> assertThat(pages).as("section %s", sectionId).hasSize(1));
    }

    @Test
    void shouldReportEveryCompletingPageTheNoticeSectionCanHave() {
        assertThat(noticeSection().allCompletedByFor(ENGLAND, Set.of()))
            .containsExactlyInAnyOrder("noticeDetails", "checkingNotice", "walesCheckingNotice");
        assertThat(build(ClaimTaskListSections.aboutTheDefendants(), "defendantsDetails")
                       .allCompletedByFor(ENGLAND, Set.of()))
            .containsExactly("defendantsDetails");
    }

    @Test
    void shouldEnterTheFinalSectionAtTheClaimSummaryAndNeverCompleteItBySavingAPage() {
        TaskListSection<PCSCase> submit = build(ClaimTaskListSections.checkYourAnswersAndSubmit(),
            "claimSummary", "completingYourClaim", "statementOfTruth");

        assertThat(submit.entryPageFor(ENGLAND)).isEqualTo("claimSummary");
        assertThat(submit.completedByFor(ENGLAND)).isEmpty();
        assertThat(submit.completedByFor(ENGLAND, Set.of("statementOfTruth"))).isEmpty();
    }

    private static TaskListSection<PCSCase> noticeSection() {
        return build(ClaimTaskListSections.aboutTheNotice(), "checkingNotice", "walesCheckingNotice", "noticeDetails");
    }

    private static TaskListSection<PCSCase> rentArrears(Predicate<PCSCase> claimsRentArrears) {
        return build(ClaimTaskListSections.proofOfRentArrears(claimsRentArrears), "rentDetails", "moneyJudgment");
    }

    private static TaskListSection<PCSCase> build(TaskListSectionDeclaration declaration, String... pageIds) {
        TaskListSection<PCSCase> section = rules(declaration);
        Arrays.stream(pageIds).forEach(section::addPage);
        return section;
    }

    private static TaskListSection<PCSCase> rules(TaskListSectionDeclaration declaration) {
        TaskListSection.Builder<PCSCase> builder = TaskListSection.builder(declaration.id(), declaration.title());
        declaration.rules().accept(builder);
        return builder.build();
    }

    private static void addEveryPage(TaskListSection<PCSCase> section) {
        List.of("noticeDetails", "checkingNotice", "walesCheckingNotice", "additionalReasonsForPossession",
                "underlesseeMortgageeDetails", "underlesseeMortgageeEntitledToClaimRelief",
                "documentsYouveUploadedChecklist", "uploadAdditionalDocuments", "wantToUploadDocuments",
                "contactPreferences", "defendantsDetails", "mediationAndSettlement", "moneyJudgment",
                "statementOfTruth").forEach(section::addPage);
    }
}
