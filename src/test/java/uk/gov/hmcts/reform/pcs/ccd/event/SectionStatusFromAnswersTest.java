package uk.gov.hmcts.reform.pcs.ccd.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseJsonMerger;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftChanges;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.ClaimRoutingFlags;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.TestClaimRoutingFlags;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.DraftProgressService;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.EventPages;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.EventPages.AnswerField;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskList;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskListRegistry;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskListSection;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskListSummaryRenderer;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskStatus;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;
import static uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskStatus.AVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskStatus.DONE;
import static uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskStatus.IN_PROGRESS;
import static uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskStatus.NOT_AVAILABLE_YET;

/**
 * Section statuses are worked out from the answers each time. This runs the page decorator's saving and the status
 * reading against a draft stored the way {@code DraftCaseDataService} stores it, with the claim's real sections, their
 * dependencies and the rent arrears rule.
 */
@ExtendWith(MockitoExtension.class)
class SectionStatusFromAnswersTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final String ABOUT_YOU = "about-you";
    private static final String TENANCY = "tenancy-and-grounds";
    private static final String NOTICE = "notice";
    private static final String RENT = "rent-arrears";
    private static final String CIRCUMSTANCES = "circumstances";
    private static final String SUBMIT = "check-and-submit";

    private final ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();
    private final DraftCaseJsonMerger merger = new DraftCaseJsonMerger(objectMapper);
    private final AtomicReference<String> storedDraft = new AtomicReference<>();
    private final TaskListRegistry taskListRegistry = new TaskListRegistry();

    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private FeatureFlagView featureFlagView;

    private DraftProgressService underTest;

    @BeforeEach
    void setUp() {
        ClaimRoutingFlags routingFlags = TestClaimRoutingFlags.create();
        taskListRegistry.register(resumePossessionClaim, claimTaskList(routingFlags));
        underTest = new DraftProgressService(
            draftCaseDataService, merger, objectMapper, taskListRegistry, securityContextService, featureFlagView,
            new TaskListSummaryRenderer(objectMapper, new AddressFormatter(), new MoneyFormatter()), routingFlags);

        doAnswer(invocation -> {
            PCSCase target = invocation.getArgument(0);
            target.setFeatureFlags(
                FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.YES).build());
            return null;
        }).when(featureFlagView).setCaseFields(any(PCSCase.class));
        lenient().when(draftCaseDataService.getUnsubmittedCaseDataJson(CASE_REFERENCE, resumePossessionClaim))
            .thenAnswer(invocation -> Optional.ofNullable(storedDraft.get()));
        lenient().when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim))
            .thenAnswer(invocation -> storedDraft.get() != null);
        lenient().doAnswer(invocation -> {
            String patch = objectMapper.writeValueAsString(invocation.getArgument(1));
            DraftChanges changes = invocation.getArgument(3);
            String base = changes.replacedKeys().isEmpty()
                ? storedDraft.get() : merger.removeKeys(storedDraft.get(), changes.replacedKeys());
            storedDraft.set(merger.applyChanges(merger.mergeJson(base, patch), changes));
            return null;
        }).when(draftCaseDataService).patchUnsubmittedEventData(anyLong(), any(), any(), any(DraftChanges.class));
        storedDraft.set(finishedDraft().toString());
    }

    @Test
    void shouldShowEveryApplicableSectionDoneForAFinishedClaim() {
        assertThat(statuses()).containsExactly(
            Map.entry(ABOUT_YOU, DONE), Map.entry(TENANCY, DONE), Map.entry(NOTICE, DONE),
            Map.entry(CIRCUMSTANCES, DONE), Map.entry(SUBMIT, AVAILABLE));
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, answers())).isTrue();
    }

    @Test
    void shouldLeaveEverySectionDoneWhenATypoInTheContactEmailIsFixed() throws Exception {
        PCSCase payload = PCSCase.builder()
            .claimantContactPreferences(ClaimantContactPreferences.builder()
                                            .claimantContactEmail("ann@example.com").build())
            .build();

        continueFrom("contactPreferences", payload);

        assertThat(objectMapper.readTree(storedDraft.get()).get("claimantContactEmail").asText())
            .isEqualTo("ann@example.com");
        assertThat(statuses()).containsExactly(
            Map.entry(ABOUT_YOU, DONE), Map.entry(TENANCY, DONE), Map.entry(NOTICE, DONE),
            Map.entry(CIRCUMSTANCES, DONE), Map.entry(SUBMIT, AVAILABLE));
    }

    @Test
    void shouldTurnTheSectionWithNewPrivateLandlordPagesInProgressAndLeaveTheOthersAlone() {
        // When: the claimant type becomes private landlord, which shows a page in Circumstances
        continueFrom("selectClaimantType", PCSCase.builder().claimantType(claimantType("PRIVATE_LANDLORD")).build());

        // Then: About you is withdrawn by its own page, and the sections after it keep their status, except the one
        // with a new page to answer
        assertThat(statuses()).containsExactly(
            Map.entry(ABOUT_YOU, IN_PROGRESS), Map.entry(TENANCY, DONE), Map.entry(NOTICE, DONE),
            Map.entry(CIRCUMSTANCES, IN_PROGRESS), Map.entry(SUBMIT, NOT_AVAILABLE_YET));

        // And once About you is confirmed again only Circumstances, which has a new page to answer, is not Done
        continueFrom("contactPreferences", PCSCase.builder()
            .claimantContactPreferences(ClaimantContactPreferences.builder()
                                            .claimantContactEmail("ann@exmaple.com").build()).build());
        assertThat(statuses()).containsExactly(
            Map.entry(ABOUT_YOU, DONE), Map.entry(TENANCY, DONE), Map.entry(NOTICE, DONE),
            Map.entry(CIRCUMSTANCES, IN_PROGRESS), Map.entry(SUBMIT, NOT_AVAILABLE_YET));
    }

    @Test
    void shouldShowProofOfRentArrearsOnceTheGroundsIncludeRentArrearsAndHoldSubmitUntilItIsDone() {
        // When: the grounds now include rent arrears, and the tenancy section is confirmed again
        continueFrom("rentArrearsGrounds", PCSCase.builder().claimDueToRentArrears(YesOrNo.YES).build());
        continueFrom("mediationAndSettlement", PCSCase.builder().hasUnderlesseeOrMortgagee(VerticalYesNo.NO).build());

        // Then: Proof of rent arrears is Available, and the claim cannot be submitted
        assertThat(statuses()).containsExactly(
            Map.entry(ABOUT_YOU, DONE), Map.entry(TENANCY, DONE), Map.entry(NOTICE, DONE),
            Map.entry(RENT, AVAILABLE), Map.entry(CIRCUMSTANCES, DONE), Map.entry(SUBMIT, NOT_AVAILABLE_YET));
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, answers())).isFalse();

        // And once it is answered and confirmed, the claim can be submitted
        continueFrom("rentDetails", PCSCase.builder()
            .rentDetails(uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails.builder()
                             .currentRent(new BigDecimal("1000")).build()).build());
        assertThat(sectionStatus(RENT)).isEqualTo(IN_PROGRESS);
        continueFrom("moneyJudgment", PCSCase.builder().build());
        assertThat(sectionStatus(RENT)).isEqualTo(DONE);
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, answers())).isTrue();
    }

    @Test
    void shouldHideProofOfRentArrearsAndStopWaitingForItWhenTheGroundsNoLongerIncludeRentArrears() {
        // Given: a claim for rent arrears with the section not yet answered
        continueFrom("rentArrearsGrounds", PCSCase.builder().claimDueToRentArrears(YesOrNo.YES).build());
        continueFrom("mediationAndSettlement", PCSCase.builder().hasUnderlesseeOrMortgagee(VerticalYesNo.NO).build());
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, answers())).isFalse();

        // When
        continueFrom("rentArrearsGrounds", PCSCase.builder().claimDueToRentArrears(YesOrNo.NO).build());
        continueFrom("mediationAndSettlement", PCSCase.builder().hasUnderlesseeOrMortgagee(VerticalYesNo.NO).build());

        // Then
        assertThat(statuses()).doesNotContainKey(RENT);
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, answers())).isTrue();
    }

    @Test
    void shouldShowTheSectionInProgressWhenAnAnswerIsChangedAndTheUserLeavesWithoutConfirming() {
        // When: a page that is not the section's last is saved with a new answer, and the user cancels
        continueFrom("claimantCircumstances", PCSCase.builder().addAnotherDefendant(VerticalYesNo.YES).build());

        // Then
        assertThat(statuses()).containsExactly(
            Map.entry(ABOUT_YOU, DONE), Map.entry(TENANCY, DONE), Map.entry(NOTICE, DONE),
            Map.entry(CIRCUMSTANCES, IN_PROGRESS), Map.entry(SUBMIT, NOT_AVAILABLE_YET));
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, answers())).isFalse();
    }

    @Test
    void shouldKeepLaterSectionsAsTheyAreWhenAboutYouIsEditedAndTheUserCancels() {
        // When: a page of About you that is not its last is saved with a new answer, and the user cancels
        continueFrom("selectClaimantType", PCSCase.builder().claimantType(claimantType("OTHER")).build());

        // Then
        assertThat(statuses()).containsExactly(
            Map.entry(ABOUT_YOU, IN_PROGRESS), Map.entry(TENANCY, DONE), Map.entry(NOTICE, DONE),
            Map.entry(CIRCUMSTANCES, DONE), Map.entry(SUBMIT, NOT_AVAILABLE_YET));
    }

    @Test
    void shouldShowALegacyDraftDoneAndKeepItDoneAfterTheFinalSectionIsContinuedThrough() {
        // Given: a draft with every section answered that was written before pages were recorded
        ObjectNode legacy = finishedDraft();
        legacy.remove("savedPageIds");
        storedDraft.set(legacy.toString());

        // Then
        assertThat(statuses()).containsExactly(
            Map.entry(ABOUT_YOU, DONE), Map.entry(TENANCY, DONE), Map.entry(NOTICE, DONE),
            Map.entry(CIRCUMSTANCES, DONE), Map.entry(SUBMIT, AVAILABLE));
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, answers())).isTrue();

        // When: the final section's pages are continued through
        continueFrom("claimSummary", PCSCase.builder().build());
        continueFrom("statementOfTruth", PCSCase.builder().build());

        // Then
        assertThat(statuses()).containsExactly(
            Map.entry(ABOUT_YOU, DONE), Map.entry(TENANCY, DONE), Map.entry(NOTICE, DONE),
            Map.entry(CIRCUMSTANCES, DONE), Map.entry(SUBMIT, DONE));
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, answers())).isTrue();
    }

    @Test
    void shouldShowOnlyTheAnsweredSectionsOfAPartlyAnsweredLegacyDraftDone() {
        // Given
        ObjectNode partial = objectMapper.valueToTree(PCSCase.builder()
            .claimantType(claimantType("OTHER"))
            .claimantContactPreferences(ClaimantContactPreferences.builder()
                                            .claimantContactEmail("ann@exmaple.com").build())
            .claimDueToRentArrears(YesOrNo.NO)
            .build());
        partial.put("tenancy_TypeOfTenancyLicence", "ASSURED_TENANCY");
        storedDraft.set(partial.toString());

        // Then: About you has its terminal page answered; Tenancy has answers but not its terminal page
        assertThat(sectionStatus(ABOUT_YOU)).isEqualTo(DONE);
        assertThat(sectionStatus(TENANCY)).isEqualTo(IN_PROGRESS);
        assertThat(sectionStatus(NOTICE)).isEqualTo(NOT_AVAILABLE_YET);

        // And it stays that way once a page is continued through
        continueFrom("checkingNotice", PCSCase.builder().noticeServed(YesOrNo.NO).build());
        assertThat(sectionStatus(ABOUT_YOU)).isEqualTo(DONE);
        assertThat(sectionStatus(TENANCY)).isEqualTo(IN_PROGRESS);
    }

    @Test
    void shouldKeepAnEmptyDraftNonLegacyAfterItsFirstPageIsSaved() {
        // Given
        storedDraft.set("{}");

        // When
        continueFrom("checkingNotice", PCSCase.builder().noticeServed(YesOrNo.NO).build());

        // Then
        assertThat(sectionStatus(ABOUT_YOU)).isEqualTo(AVAILABLE);
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, answers())).isFalse();
    }

    @Test
    void shouldFindNothingAnsweredWithoutADraft() {
        storedDraft.set(null);

        assertThat(statuses().get(ABOUT_YOU)).isEqualTo(AVAILABLE);
    }

    private void continueFrom(String pageId, PCSCase payload) {
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, pageId, payload);
        JsonNode before = underTest.snapshot(payload);
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, pageId, true, payload, before, null);
    }

    private PCSCase answers() {
        try {
            ObjectNode draft = storedDraft.get() == null
                ? objectMapper.createObjectNode() : (ObjectNode) objectMapper.readTree(storedDraft.get());
            draft.remove("savedPageIds");
            return objectMapper.treeToValue(draft, PCSCase.class).toBuilder()
                .legislativeCountry(LegislativeCountry.ENGLAND)
                .featureFlags(FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.YES).build())
                .build();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Map<String, TaskStatus> statuses() {
        Map<String, TaskStatus> statuses = new java.util.LinkedHashMap<>();
        underTest.sectionStatuses(CASE_REFERENCE, resumePossessionClaim, answers())
            .forEach(status -> statuses.put(status.section().getId(), status.status()));
        return statuses;
    }

    private TaskStatus sectionStatus(String sectionId) {
        return statuses().get(sectionId);
    }

    private ObjectNode finishedDraft() {
        PCSCase answers = PCSCase.builder()
            .claimantType(claimantType("PROVIDER_OF_SOCIAL_HOUSING"))
            .claimantContactPreferences(ClaimantContactPreferences.builder()
                                            .claimantContactEmail("ann@exmaple.com").build())
            .claimDueToRentArrears(YesOrNo.NO)
            .hasUnderlesseeOrMortgagee(VerticalYesNo.NO)
            .noticeServed(YesOrNo.NO)
            .addAnotherDefendant(VerticalYesNo.NO)
            .build();
        ObjectNode draft = objectMapper.valueToTree(answers);
        draft.put("tenancy_TypeOfTenancyLicence", "ASSURED_TENANCY");
        draft.putArray("savedPageIds")
            .add("selectClaimantType").add("contactPreferences").add("mediationAndSettlement")
            .add("checkingNotice").add("underlesseeMortgageeEntitledToClaimRelief").add("claimantCircumstances");
        return draft;
    }

    private static DynamicStringList claimantType(String code) {
        return DynamicStringList.builder()
            .value(DynamicStringListElement.builder().code(code).label(code).build())
            .build();
    }

    private static TaskList<PCSCase> claimTaskList(ClaimRoutingFlags routingFlags) {
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        TaskListSection<PCSCase> aboutYou = ClaimTaskListSections.aboutYou();
        TaskListSection<PCSCase> tenancy = ClaimTaskListSections.aboutTheTenancy();
        TaskListSection<PCSCase> notice = ClaimTaskListSections.aboutTheNotice();
        TaskListSection<PCSCase> rent = ClaimTaskListSections.proofOfRentArrears(routingFlags::claimsRentArrears);
        TaskListSection<PCSCase> circumstances = ClaimTaskListSections.circumstances();
        TaskListSection<PCSCase> submit = ClaimTaskListSections.checkYourAnswersAndSubmit();
        List.of(aboutYou, tenancy, notice, rent, circumstances, submit).forEach(taskList::addSection);
        aboutYou.addPage("selectClaimantType");
        aboutYou.addPage("contactPreferences");
        tenancy.addPage("tenancyLicenceDetails");
        tenancy.addPage("rentArrearsGrounds");
        tenancy.addPage("mediationAndSettlement");
        notice.addPage("checkingNotice");
        rent.addPage("rentDetails");
        rent.addPage("moneyJudgment");
        circumstances.addPage("claimantCircumstances");
        circumstances.addPage("underlesseeMortgageeEntitledToClaimRelief");
        circumstances.addPage("additionalReasonsForPossession");
        submit.addPage("claimSummary");
        submit.addPage("statementOfTruth");

        Map<String, Set<String>> owned = Map.of(
            "selectClaimantType", Set.of("claimantType"),
            "contactPreferences", Set.of("claimantContactEmail"),
            "tenancyLicenceDetails", Set.of("tenancy_TypeOfTenancyLicence"),
            "rentArrearsGrounds", Set.of("claimDueToRentArrears"),
            "mediationAndSettlement", Set.of("hasUnderlesseeOrMortgagee"),
            "checkingNotice", Set.of("noticeServed"),
            "rentDetails", Set.of("rentDetails_CurrentRent"),
            "claimantCircumstances", Set.of("addAnotherDefendant"),
            "additionalReasonsForPossession", Set.of("claimAgainstTrespassers"));
        Map<String, List<AnswerField>> fields = Map.of(
            "selectClaimantType", List.of(mandatory("claimantType")),
            "contactPreferences", List.of(mandatory("claimantContactEmail")),
            "tenancyLicenceDetails", List.of(mandatory("tenancy_TypeOfTenancyLicence")),
            "rentArrearsGrounds", List.of(mandatory("claimDueToRentArrears")),
            "mediationAndSettlement", List.of(mandatory("hasUnderlesseeOrMortgagee")),
            "checkingNotice", List.of(mandatory("noticeServed")),
            "rentDetails", List.of(mandatory("rentDetails_CurrentRent")),
            "claimantCircumstances", List.of(mandatory("addAnotherDefendant")),
            "additionalReasonsForPossession", List.of(mandatory("claimAgainstTrespassers")));
        Map<String, String> conditions = Map.of(
            "rentArrearsGrounds", "tenancy_TypeOfTenancyLicence=\"ASSURED_TENANCY\"",
            "underlesseeMortgageeEntitledToClaimRelief", "claimantTypePrivateLandlord!=\"Yes\"",
            "additionalReasonsForPossession", "claimantTypePrivateLandlord=\"Yes\"");
        taskList.setEventPages(() -> new EventPages(owned, conditions, Map.of(), fields, Map.of()));
        return taskList;
    }

    private static AnswerField mandatory(String id) {
        return new AnswerField(id, "", null, List.of(), true);
    }
}
