package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AlternativesToPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseJsonMerger;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftChanges;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.TestClaimRoutingFlags;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;

@ExtendWith(MockitoExtension.class)
class DraftProgressServiceTest {

    private static final long CASE_REFERENCE = 1234L;

    private final ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();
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
        underTest = new DraftProgressService(
            draftCaseDataService, new DraftCaseJsonMerger(objectMapper), objectMapper, taskListRegistry,
            securityContextService, featureFlagView,
            new TaskListSummaryRenderer(objectMapper, new AddressFormatter(), new MoneyFormatter()),
            TestClaimRoutingFlags.create());
    }

    @Test
    void shouldFillMissingAnswersFromSavedDraftAndKeepPayloadValues() throws Exception {
        // Given
        PCSCase draft = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.WALES)
            .noticeServed(YesOrNo.YES)
            .claimantContactPreferences(ClaimantContactPreferences.builder()
                                            .claimantContactEmail("draft@example.com")
                                            .claimantContactPhoneNumber("0123")
                                            .build())
            .build();
        givenDraft(objectMapper.writeValueAsString(draft));

        PCSCase payload = PCSCase.builder()
            .noticeServed(YesOrNo.NO)
            .claimantContactPreferences(ClaimantContactPreferences.builder()
                                            .claimantContactEmail("payload@example.com")
                                            .build())
            .build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload);

        // Then
        assertThat(payload.getLegislativeCountry()).isEqualTo(LegislativeCountry.WALES);
        assertThat(payload.getNoticeServed()).isEqualTo(YesOrNo.NO);
        assertThat(payload.getClaimantContactPreferences().getClaimantContactEmail())
            .isEqualTo("payload@example.com");
        assertThat(payload.getClaimantContactPreferences().getClaimantContactPhoneNumber()).isEqualTo("0123");
    }

    @Test
    void shouldKeepFieldsTheDraftDoesNotPersist() throws Exception {
        // Given
        givenDraft(objectMapper.writeValueAsString(
            PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND).build()));
        PCSCase payload = PCSCase.builder().nextStepsMarkdown("derived").caseTitleMarkdown("title").build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload);

        // Then
        assertThat(payload.getNextStepsMarkdown()).isEqualTo("derived");
        assertThat(payload.getCaseTitleMarkdown()).isEqualTo("title");
        assertThat(payload.getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
    }

    @Test
    void shouldNeverMergeTheResumePageAnswersBack() {
        // Given
        givenDraft("{\"resumeClaimKeepAnswers\":\"NO\",\"hasUnsubmittedCaseData\":\"YES\",\"noticeServed\":\"YES\"}");
        PCSCase payload = PCSCase.builder().build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload);

        // Then
        assertThat(payload.getResumeClaimKeepAnswers()).isNull();
        assertThat(payload.getHasUnsubmittedCaseData()).isNull();
        assertThat(payload.getNoticeServed()).isEqualTo(YesOrNo.YES);
    }

    @Test
    void shouldLeavePayloadUntouchedWhenThereIsNoDraft() {
        // Given
        when(draftCaseDataService.getUnsubmittedCaseDataJson(CASE_REFERENCE, resumePossessionClaim))
            .thenReturn(Optional.empty());
        PCSCase payload = PCSCase.builder().noticeServed(YesOrNo.NO).build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload);

        // Then
        assertThat(payload).isEqualTo(PCSCase.builder().noticeServed(YesOrNo.NO).build());
    }

    @Test
    void shouldNotMergeForCitizens() {
        // Given
        when(securityContextService.isCitizen()).thenReturn(true);
        PCSCase payload = PCSCase.builder().build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload);

        // Then
        verify(draftCaseDataService, never()).getUnsubmittedCaseDataJson(CASE_REFERENCE, resumePossessionClaim);
    }

    @Test
    void shouldOnlyPatchTheDraftForCitizens() {
        // Given
        when(securityContextService.isCitizen()).thenReturn(true);
        PCSCase caseData = PCSCase.builder().noticeServed(YesOrNo.YES).build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "noticeDetails", true, caseData,
                              underTest.snapshot(caseData));

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(CASE_REFERENCE, caseData, resumePossessionClaim);
    }

    @Test
    void shouldSaveAnswersAndRecordPage() {
        // Given
        PCSCase caseData = PCSCase.builder().noticeServed(YesOrNo.YES).build();
        JsonNode before = underTest.snapshot(caseData);

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "noticeDetails", true, caseData, before);

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("noticeDetails"), Set.of(), Set.of(), Set.of()));
    }

    @Test
    void shouldRemoveAnswersACallbackClearedAndUnsaveThePagesThatOwnThem() {
        // Given
        givenPages(Map.of("noticeDetails", Set.of("noticeServed"), "rent", Set.of("showRentSectionPage")),
                   Map.of());
        PCSCase caseData = PCSCase.builder()
            .noticeServed(YesOrNo.YES)
            .showRentSectionPage(YesOrNo.YES)
            .claimantContactPreferences(ClaimantContactPreferences.builder()
                                            .claimantContactEmail("a@example.com")
                                            .claimantContactPhoneNumber("0123")
                                            .build())
            .build();
        JsonNode before = underTest.snapshot(caseData);

        caseData.setShowRentSectionPage(null);
        caseData.getClaimantContactPreferences().setClaimantContactPhoneNumber(null);

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "checkingNotice", true, caseData, before);

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("checkingNotice"),
                             Set.of("/showRentSectionPage", "/claimantContactPhoneNumber"),
                             Set.of("rent"), Set.of()));
    }

    @Test
    void shouldReadSavedPageIdsFromDraft() {
        // Given
        givenDraft("{\"savedPageIds\":[\"a\",\"b\"],\"noticeServed\":\"Yes\"}");

        // When
        Set<String> savedPageIds = underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim);

        // Then
        assertThat(savedPageIds).containsExactlyInAnyOrder("a", "b");
    }

    @Test
    void shouldReturnNoSavedPagesWhenDraftHasNoneOrDoesNotExist() {
        // Given
        when(draftCaseDataService.getUnsubmittedCaseDataJson(CASE_REFERENCE, resumePossessionClaim))
            .thenReturn(Optional.of("{\"noticeServed\":\"Yes\"}"))
            .thenReturn(Optional.empty());

        // When / Then
        assertThat(underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim)).isEmpty();
        assertThat(underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim)).isEmpty();
    }

    @Test
    void shouldNotCountASavedTerminalPageThatIsHiddenAsConfirmingItsSection() {
        // Given: the upload page is hidden for the answers, and is the section's terminal page
        TaskList<PCSCase> taskList = givenUploadSection();
        taskList.setEventPages(() -> new EventPages(Map.of(), Map.of("uploadLast", "wantToUploadDocuments=\"YES\"")));
        givenDraft("{\"savedPageIds\":[\"uploadLast\"]}");

        // Then
        assertThat(underTest.sectionStatuses(CASE_REFERENCE, resumePossessionClaim, PCSCase.builder().build()))
            .extracting(SectionStatus::status).containsExactly(TaskStatus.AVAILABLE);
    }

    @Test
    void shouldSaveTheAnswersButUnsaveThePageWhenItIsRejected() {
        // Given
        givenPages(Map.of("rent", Set.of("showRentSectionPage")), Map.of());
        PCSCase caseData = PCSCase.builder().showRentSectionPage(YesOrNo.YES).noticeServed(YesOrNo.YES).build();
        JsonNode before = underTest.snapshot(caseData);
        caseData.setShowRentSectionPage(null);
        caseData.setNoticeServed(null);

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "checkingNotice", false, caseData, before);

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of(), Set.of(), Set.of("checkingNotice"), Set.of()));
    }

    @Test
    void shouldNotDeleteTheAnswersOfAHiddenPageWhenSaving() {
        // Given: wantToUploadDocuments is now No, which hides the upload page
        givenPages(Map.of("uploadAdditionalDocuments", Set.of("additionalDocuments"),
                          "wantToUploadDocuments", Set.of("wantToUploadDocuments")),
                   Map.of("uploadAdditionalDocuments", "wantToUploadDocuments=\"YES\""));
        PCSCase caseData = PCSCase.builder().wantToUploadDocuments(VerticalYesNo.NO).build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "wantToUploadDocuments", true, caseData,
                              underTest.snapshot(caseData));

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("wantToUploadDocuments"), Set.of(), Set.of(), Set.of("wantToUploadDocuments")));
    }

    @Test
    void shouldLeaveEveryLaterSectionAloneWhenAPageChangesAnAnswer() {
        // Given: the draft has Yes, and the user now answers No
        givenSectionsWithAnswerOnFirstPage();
        givenDraft("{\"noticeServed\":\"YES\"}");
        PCSCase caseData = PCSCase.builder().noticeServed(YesOrNo.NO).build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "aboutPage", true, caseData,
                              underTest.snapshot(caseData));

        // Then: no section loses its terminal pages
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("aboutPage"), Set.of(), Set.of(), Set.of("noticeServed")));
    }

    @Test
    void shouldWithdrawNothingWhenAPageIsSavedAgainWithTheSameAnswers() {
        // Given
        givenSectionsWithAnswerOnFirstPage();
        givenDraft("{\"noticeServed\":\"YES\",\"savedPageIds\":[\"aboutPage\",\"tenancyLast\"]}");
        PCSCase caseData = PCSCase.builder().noticeServed(YesOrNo.YES).build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "aboutPage", true, caseData,
                              underTest.snapshot(caseData));

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("aboutPage"), Set.of(), Set.of(), Set.of("noticeServed")));
    }

    @Test
    void shouldNotTreatTheSameSetInAnotherOrderAsAChange() {
        // Given
        TaskList<PCSCase> taskList = givenSectionsWithAnswerOnFirstPage();
        taskList.setEventPages(() -> new EventPages(
            Map.of("aboutPage", Set.of("alternativesToPossession")), Map.of(), Map.of(), Map.of(), Map.of()));
        givenDraft("{\"alternativesToPossession\":[\"SUSPENSION_OF_RIGHT_TO_BUY\",\"DEMOTION_OF_TENANCY\"],"
                   + "\"savedPageIds\":[\"aboutPage\",\"tenancyLast\"]}");
        Set<AlternativesToPossession> reordered = new LinkedHashSet<>(List.of(
            AlternativesToPossession.DEMOTION_OF_TENANCY, AlternativesToPossession.SUSPENSION_OF_RIGHT_TO_BUY));
        PCSCase caseData = PCSCase.builder().alternativesToPossession(reordered).build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "aboutPage", true, caseData,
                              underTest.snapshot(caseData));

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("aboutPage"), Set.of(), Set.of(), Set.of("alternativesToPossession")));
    }

    @Test
    void shouldNotReopenEarlierSectionsWhenALaterPageChangesAnAnswer() {
        // Given
        givenSectionsWithAnswerOnFirstPage();
        givenDraft("{\"noticeServed\":\"YES\",\"savedPageIds\":[]}");
        PCSCase caseData = PCSCase.builder().noticeServed(YesOrNo.YES).build();

        // When: a page of the last section is saved
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "circumstancesPage", true, caseData,
                              underTest.snapshot(caseData));

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("circumstancesPage"), Set.of(), Set.of(), Set.of()));
    }

    @Test
    void shouldOnlyCompareAndClearTheMembersOfAComplexKeyTheUserCanAnswer() {
        // Given: the draft holds a read-only member the payload does not carry
        givenSectionsWithAnswerOnFirstPage().setEventPages(() -> new EventPages(
            Map.of("aboutPage", Set.of("clientClaimantDetails")), Map.of(),
            Map.of("clientClaimantDetails", Set.of("firstName", "lastName"))));
        givenDraft("{\"clientClaimantDetails\":{\"firstName\":\"Ann\",\"addressSectionLabel\":\"kept\"}}");
        PCSCase caseData = PCSCase.builder()
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .clientClaimantDetails(ClientClaimantDetails.builder().firstName("Ann").build()).build())
            .build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "aboutPage", true, caseData,
                              underTest.snapshot(caseData));

        // Then: no change, the empty editable member is cleared, and nothing is replaced wholesale
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("aboutPage"), Set.of("/clientClaimantDetails/lastName"), Set.of(), Set.of()));
    }

    @Test
    void shouldSummariseTheMergedAnswersIntoTheClaimSummary() {
        // Given
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        TaskListSection<PCSCase> about = TaskListSection.<PCSCase>builder("about", "About", "Group").build();
        about.addPage("aboutPage");
        taskList.addSection(about);
        taskList.setEventPages(() -> new EventPages(
            Map.of(), Map.of(), Map.of(),
            Map.of("aboutPage", List.of(new EventPages.AnswerField(
                "claimDueToRentArrears", "Rent arrears?", null, List.of()))),
            Map.of()));
        taskListRegistry.register(resumePossessionClaim, taskList);
        PCSCase caseData = PCSCase.builder().claimDueToRentArrears(YesOrNo.YES).build();

        // When
        underTest.setSummary(resumePossessionClaim, caseData);

        // Then
        assertThat(caseData.getClaimDraftDetails().getClaimSummaryMarkdown())
            .contains("About").contains("Rent arrears?").contains("Yes");
    }

    @Test
    void shouldLeaveTheClaimSummaryEmptyWhenNothingIsAnswered() {
        // Given
        givenSectionsWithAnswerOnFirstPage();
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.setSummary(resumePossessionClaim, caseData);

        // Then
        assertThat(caseData.getClaimDraftDetails()).isNull();
    }

    @Test
    void shouldNotSummariseForCitizens() {
        // Given
        givenSectionsWithAnswerOnFirstPage();
        when(securityContextService.isCitizen()).thenReturn(true);
        PCSCase caseData = PCSCase.builder().claimDueToRentArrears(YesOrNo.YES).build();

        // When
        underTest.setSummary(resumePossessionClaim, caseData);

        // Then
        assertThat(caseData.getClaimDraftDetails()).isNull();
    }

    private TaskList<PCSCase> givenSectionsWithAnswerOnFirstPage() {
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        TaskListSection<PCSCase> about = TaskListSection.<PCSCase>builder("about", "About", "Group").build();
        TaskListSection<PCSCase> tenancy = TaskListSection.<PCSCase>builder("tenancy", "Tenancy", "Group")
            .terminalPages("tenancyLast").build();
        taskList.addSection(about);
        about.addPage("aboutPage");
        taskList.addSection(tenancy);
        tenancy.addPage("tenancyPage");
        tenancy.addPage("tenancyLast");
        TaskListSection<PCSCase> circumstances = TaskListSection
            .<PCSCase>builder("circumstances", "Circumstances", "Group").terminalPages("circumstancesLast").build();
        taskList.addSection(circumstances);
        circumstances.addPage("circumstancesPage");
        circumstances.addPage("circumstancesLast");
        taskList.setEventPages(() -> new EventPages(
            Map.of("aboutPage", Set.of("noticeServed")), Map.of(), Map.of(),
            Map.of("aboutPage", List.of(new EventPages.AnswerField("noticeServed", "", null, List.of(), true))),
            Map.of()));
        taskListRegistry.register(resumePossessionClaim, taskList);
        return taskList;
    }

    @Test
    void shouldNotMergeFeatureFlagsBackFromTheDraftAndUseLiveOnesWhenThePayloadHasNone() throws Exception {
        // Given
        givenLiveFlags(VerticalYesNo.YES);
        givenDraft(objectMapper.writeValueAsString(PCSCase.builder()
            .featureFlags(FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.NO)
                              .makeOrderEnabled(VerticalYesNo.YES).build())
            .noticeServed(YesOrNo.YES)
            .build()));
        PCSCase payload = PCSCase.builder().build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload);

        // Then
        assertThat(payload.getFeatureFlags().getLrPrivateLandlordMakeAClaimEnabled()).isEqualTo(VerticalYesNo.YES);
        assertThat(payload.getFeatureFlags().getMakeOrderEnabled()).isNull();
        assertThat(payload.getNoticeServed()).isEqualTo(YesOrNo.YES);
    }

    @Test
    void shouldKeepThePayloadsFeatureFlags() throws Exception {
        // Given
        givenLiveFlags(VerticalYesNo.YES);
        givenDraft(objectMapper.writeValueAsString(PCSCase.builder().noticeServed(YesOrNo.YES).build()));
        FeatureFlags payloadFlags = FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.NO).build();
        PCSCase payload = PCSCase.builder().featureFlags(payloadFlags).build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload);

        // Then
        assertThat(payload.getFeatureFlags()).isEqualTo(payloadFlags);
    }

    @Test
    void shouldKeepPrivateLandlordAnswersOutOfTheMergeWhileTheJourneyIsOffWithoutTouchingTheDraft()
        throws Exception {
        // Given
        givenLiveFlags(VerticalYesNo.NO);
        String saved = objectMapper.writeValueAsString(PCSCase.builder()
            .claimMadeFor(ClaimMadeFor.A_CLIENT).noticeServed(YesOrNo.YES).build());
        givenDraft(saved);
        PCSCase payload = PCSCase.builder().build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload);

        // Then
        assertThat(payload.getClaimMadeFor()).isNull();
        assertThat(payload.getNoticeServed()).isEqualTo(YesOrNo.YES);
        verify(draftCaseDataService, never()).patchUnsubmittedEventData(
            org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(DraftChanges.class));
    }

    @Test
    void shouldMergePrivateLandlordAnswersWhileTheJourneyIsOn() throws Exception {
        // Given
        givenLiveFlags(VerticalYesNo.YES);
        givenDraft(objectMapper.writeValueAsString(PCSCase.builder().claimMadeFor(ClaimMadeFor.A_CLIENT).build()));
        PCSCase payload = PCSCase.builder().build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload);

        // Then
        assertThat(payload.getClaimMadeFor()).isEqualTo(ClaimMadeFor.A_CLIENT);
    }

    @Test
    void shouldJudgePageVisibilityByLiveFeatureFlags() {
        // Given
        givenLiveFlags(VerticalYesNo.NO);
        TaskList<PCSCase> taskList = givenUploadSection();
        taskList.setEventPages(() -> new EventPages(
            Map.of(), Map.of("uploadLast", "featureFlags.lrPrivateLandlordMakeAClaimEnabled=\"YES\"")));
        givenDraft("{\"savedPageIds\":[\"uploadLast\"]}");
        PCSCase answers = PCSCase.builder()
            .featureFlags(FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.YES).build())
            .build();

        // Then: the live flag is off, so the saved terminal page is hidden and confirms nothing
        assertThat(underTest.sectionStatuses(CASE_REFERENCE, resumePossessionClaim, answers))
            .extracting(SectionStatus::status).containsExactly(TaskStatus.AVAILABLE);
    }

    private void givenLiveFlags(VerticalYesNo privateLandlordMakeAClaim) {
        doAnswer(invocation -> {
            PCSCase target = invocation.getArgument(0);
            target.setFeatureFlags(FeatureFlags.builder()
                                       .lrPrivateLandlordMakeAClaimEnabled(privateLandlordMakeAClaim).build());
            return null;
        }).when(featureFlagView).setCaseFields(org.mockito.ArgumentMatchers.any(PCSCase.class));
    }

    private TaskList<PCSCase> givenUploadSection() {
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        TaskListSection<PCSCase> upload = TaskListSection.<PCSCase>builder("upload", "Upload", "Group")
            .terminalPages("uploadLast").build();
        taskList.addSection(upload);
        upload.addPage("uploadLast");
        taskListRegistry.register(resumePossessionClaim, taskList);
        return taskList;
    }

    private void givenDraft(String json) {
        when(draftCaseDataService.getUnsubmittedCaseDataJson(CASE_REFERENCE, resumePossessionClaim))
            .thenReturn(Optional.of(json));
    }

    private void givenPages(Map<String, Set<String>> ownedKeys, Map<String, String> showConditions) {
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        taskList.setEventPages(() -> new EventPages(ownedKeys, showConditions));
        taskListRegistry.register(resumePossessionClaim, taskList);
    }

    @Test
    void shouldWithdrawNothingWhenAnAnswerIsGivenForTheFirstTime() {
        // Given: the draft holds no answer for the key
        givenSectionsWithAnswerOnFirstPage();
        givenDraft("{\"savedPageIds\":[\"tenancyLast\"]}");
        PCSCase caseData = PCSCase.builder().noticeServed(YesOrNo.YES).build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "aboutPage", true, caseData,
                              underTest.snapshot(caseData));

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("aboutPage"), Set.of(), Set.of(), Set.of("noticeServed")));
    }

    @Test
    void shouldLeaveLaterSectionsAloneWhenASavedAnswerIsCleared() {
        // Given
        givenSectionsWithAnswerOnFirstPage();
        givenDraft("{\"noticeServed\":\"YES\"}");
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "aboutPage", true, caseData,
                              underTest.snapshot(caseData));

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("aboutPage"), Set.of("/noticeServed"), Set.of(), Set.of("noticeServed")));
    }

    @Test
    void shouldNotBeReadyToSubmitWhileASectionIsNotDone() {
        // Given: about (no terminal page), tenancy (tenancyLast) and circumstances, then a final section
        TaskList<PCSCase> taskList = givenSectionsWithAnswerOnFirstPage();
        TaskListSection<PCSCase> submit = TaskListSection.<PCSCase>builder("submit", "Submit", "Group")
            .requiresOtherSectionsDone().terminalPages("sot").build();
        taskList.addSection(submit);
        submit.addPage("generalApplication");
        PCSCase answers = PCSCase.builder().build();

        // When / Then
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim)).thenReturn(true);
        givenDraft("{\"savedPageIds\":[\"tenancyLast\"]}");
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, answers)).isFalse();
    }

    @Test
    void shouldBeReadyToSubmitWithADraftWhoseSectionsAreAllDoneButTheFinalOne() {
        // Given
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        TaskListSection<PCSCase> about = TaskListSection.<PCSCase>builder("about", "About", "Group")
            .terminalPages("aboutLast").build();
        TaskListSection<PCSCase> submit = TaskListSection.<PCSCase>builder("submit", "Submit", "Group")
            .requiresOtherSectionsDone().terminalPages("sot").build();
        taskList.addSection(about);
        about.addPage("aboutLast");
        taskList.addSection(submit);
        submit.addPage("sot");
        taskListRegistry.register(resumePossessionClaim, taskList);
        PCSCase answers = PCSCase.builder().build();

        // Then
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim)).thenReturn(true);
        givenDraft("{\"savedPageIds\":[\"aboutLast\"]}");
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, answers)).isTrue();
    }

    @Test
    void shouldBeReadyToSubmitWhenThereIsNoDraft() {
        // Given: a direct API submit, as testing support and functional tests make, which no page has saved a draft for
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        TaskListSection<PCSCase> about = TaskListSection.<PCSCase>builder("about", "About", "Group")
            .terminalPages("aboutLast").build();
        taskList.addSection(about);
        about.addPage("aboutLast");
        taskListRegistry.register(resumePossessionClaim, taskList);

        // Then
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, PCSCase.builder().build()))
            .isTrue();
    }

    @Test
    void shouldNotBeReadyToSubmitWithADraftThatRecordsNoSavedPage() {
        // Given: a draft that records progress but has no saved page
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        TaskListSection<PCSCase> about = TaskListSection.<PCSCase>builder("about", "About", "Group")
            .terminalPages("aboutLast").build();
        taskList.addSection(about);
        about.addPage("aboutLast");
        taskListRegistry.register(resumePossessionClaim, taskList);
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim)).thenReturn(true);
        givenDraft("{\"noticeServed\":\"YES\",\"savedPageIds\":[]}");

        // Then
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, PCSCase.builder().build()))
            .isFalse();
    }

    @Test
    void shouldNotHoldCitizensToTheTaskList() {
        // Given
        when(securityContextService.isCitizen()).thenReturn(true);

        // Then
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, PCSCase.builder().build()))
            .isTrue();
    }

    @Test
    void shouldWithdrawOnlyAPagesOwnSectionWhenItChangesAnAnswerButNotWhenItCompletesTheSection() {
        // Given: tenancyPage is not a terminal page of its section, and tenancyLast is
        givenSectionsWithAnswerOnFirstPage();
        taskListRegistry.find(resumePossessionClaim).orElseThrow()
            .setEventPages(() -> new EventPages(
                Map.of("tenancyPage", Set.of("noticeServed"), "tenancyLast", Set.of("noticeServed")), Map.of()));
        givenDraft("{\"noticeServed\":\"YES\",\"savedPageIds\":[]}");
        PCSCase caseData = PCSCase.builder().noticeServed(YesOrNo.NO).build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "tenancyPage", true, caseData,
                              underTest.snapshot(caseData));
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "tenancyLast", true, caseData,
                              underTest.snapshot(caseData));

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("tenancyPage"), Set.of(), Set.of("tenancyLast"), Set.of("noticeServed")));
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("tenancyLast"), Set.of(), Set.of(), Set.of("noticeServed")));
    }

    @Test
    void shouldReopenASectionWhenAChangedPageDoesNotCompleteItForTheCurrentAnswers() {
        // Given: the checklist completes the section whatever the answer, and the page is only a possible end
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        TaskListSection<PCSCase> upload = TaskListSection.<PCSCase>builder("upload", "Upload", "Group")
            .terminalPages(data -> Set.of("checklist"))
            .possibleTerminalPages("checklist", "wantPage").build();
        taskList.addSection(upload);
        upload.addPage("wantPage");
        upload.addPage("checklist");
        taskList.setEventPages(() -> new EventPages(Map.of("wantPage", Set.of("wantToUploadDocuments")), Map.of()));
        taskListRegistry.register(resumePossessionClaim, taskList);
        givenDraft("{\"wantToUploadDocuments\":\"NO\"}");
        PCSCase caseData = PCSCase.builder().wantToUploadDocuments(VerticalYesNo.YES).build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "wantPage", true, caseData,
                              underTest.snapshot(caseData));

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("wantPage"), Set.of(), Set.of("checklist", "wantPage"),
                             Set.of("wantToUploadDocuments")));
    }

    @Test
    void shouldLeaveOutRoutingAnswersOfHiddenPagesAtSubmitOnly() {
        // Given: the entitled page is hidden for a private landlord, and another page's condition reads its answer
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        taskList.setEventPages(() -> new EventPages(
            Map.of("entitledPage", Set.of("hasUnderlesseeOrMortgagee")),
            Map.of("entitledPage", "claimantTypePrivateLandlord!=\"Yes\"",
                   "detailsPage", "hasUnderlesseeOrMortgagee=\"YES\"")));
        taskListRegistry.register(resumePossessionClaim, taskList);
        givenDraft("{\"hasUnderlesseeOrMortgagee\":\"YES\",\"claimantTypePrivateLandlord\":\"YES\"}");
        PCSCase midEvent = PCSCase.builder().build();
        PCSCase submit = PCSCase.builder().build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, midEvent);
        underTest.mergeSavedAnswersForSubmit(CASE_REFERENCE, resumePossessionClaim, submit);

        // Then
        assertThat(midEvent.getHasUnderlesseeOrMortgagee()).isEqualTo(VerticalYesNo.YES);
        assertThat(submit.getHasUnderlesseeOrMortgagee()).isNull();
        assertThat(submit.getClaimantTypePrivateLandlord()).isEqualTo(YesOrNo.YES);
    }

    @Test
    void shouldRemoveAnOwnedListWhenThePayloadOmitsIt() {
        // Given: the page owns the list of defendants, whose members are known
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        TaskListSection<PCSCase> section = TaskListSection.<PCSCase>builder("s", "S", "Group").build();
        section.addPage("defendantsPage");
        taskList.addSection(section);
        taskList.setEventPages(() -> new EventPages(
            Map.of("defendantsPage", Set.of("addAnotherDefendant", "additionalDefendants")), Map.of(),
            Map.of("additionalDefendants", Set.of("firstName", "lastName"))));
        taskListRegistry.register(resumePossessionClaim, taskList);
        givenDraft("{\"addAnotherDefendant\":\"YES\",\"additionalDefendants\":"
                       + "[{\"id\":\"1\",\"value\":{\"firstName\":\"Old\"}}]}");
        PCSCase caseData = PCSCase.builder().addAnotherDefendant(VerticalYesNo.NO).build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "defendantsPage", true, caseData,
                              underTest.snapshot(caseData));

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("defendantsPage"), Set.of("/additionalDefendants"), Set.of(),
                             Set.of("addAnotherDefendant", "additionalDefendants")));
    }

    @Test
    void shouldNotBringBackAnOwnedListTheCurrentPageOwns() {
        // Given
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        taskList.setEventPages(() -> new EventPages(
            Map.of("defendantsPage", Set.of("additionalDefendants")), Map.of(),
            Map.of("additionalDefendants", Set.of("firstName"))));
        taskListRegistry.register(resumePossessionClaim, taskList);
        givenDraft("{\"additionalDefendants\":[{\"id\":\"1\",\"value\":{\"firstName\":\"Old\"}}]}");
        PCSCase payload = PCSCase.builder().build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, "defendantsPage", payload);

        // Then
        assertThat(payload.getAdditionalDefendants()).isNull();
    }

    @Test
    void shouldShowALegacyDraftWithAnswersInProgressAndLetItSubmit() {
        // Given: a draft written before pages were recorded
        givenSectionsWithAnswerOnFirstPage();
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim)).thenReturn(true);
        givenDraft("{\"noticeServed\":\"YES\"}");
        PCSCase answers = PCSCase.builder().noticeServed(YesOrNo.YES).build();

        // When
        // Then: the section with answers is In progress, never Done, and the others keep their rule
        assertThat(underTest.sectionStatuses(CASE_REFERENCE, resumePossessionClaim, answers))
            .extracting(SectionStatus::status)
            .containsExactly(TaskStatus.IN_PROGRESS, TaskStatus.AVAILABLE, TaskStatus.AVAILABLE);
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, answers)).isTrue();
    }

    private void givenThreeAnsweredSections() {
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        TaskListSection<PCSCase> about = TaskListSection.<PCSCase>builder("about", "About", "Group")
            .terminalPages("aboutPage").build();
        TaskListSection<PCSCase> tenancy = TaskListSection.<PCSCase>builder("tenancy", "Tenancy", "Group")
            .terminalPages("tenancyPage").build();
        taskList.addSection(about);
        about.addPage("aboutPage");
        taskList.addSection(tenancy);
        tenancy.addPage("tenancyPage");
        TaskListSection<PCSCase> submit = TaskListSection.<PCSCase>builder("submit", "Submit", "Group")
            .terminalPages("submitPage").requiresOtherSectionsDone().build();
        taskList.addSection(submit);
        submit.addPage("submitPage");
        taskList.setEventPages(() -> new EventPages(
            Map.of("aboutPage", Set.of("noticeServed"), "tenancyPage", Set.of("claimDueToRentArrears"),
                   "submitPage", Set.of("addAnotherDefendant")),
            Map.of(), Map.of(),
            Map.of("aboutPage", List.of(new EventPages.AnswerField("noticeServed", "", null, List.of(), true)),
                   "tenancyPage",
                   List.of(new EventPages.AnswerField("claimDueToRentArrears", "", null, List.of(), true)),
                   "submitPage",
                   List.of(new EventPages.AnswerField("addAnotherDefendant", "", null, List.of(), true))),
            Map.of()));
        taskListRegistry.register(resumePossessionClaim, taskList);
    }

    @Test
    void shouldShowEverySectionOfAFullyAnsweredLegacyDraftDone() {
        // Given
        givenThreeAnsweredSections();
        givenDraft("{\"noticeServed\":\"YES\",\"claimDueToRentArrears\":\"YES\",\"addAnotherDefendant\":\"NO\"}");
        PCSCase answers = PCSCase.builder().noticeServed(YesOrNo.YES).claimDueToRentArrears(YesOrNo.YES)
            .addAnotherDefendant(VerticalYesNo.NO).build();

        // Then
        assertThat(underTest.sectionStatuses(CASE_REFERENCE, resumePossessionClaim, answers))
            .extracting(SectionStatus::status)
            .containsExactly(TaskStatus.DONE, TaskStatus.DONE, TaskStatus.DONE);
    }

    @Test
    void shouldShowALegacyDraftDoneWhenItsOnlyBlankPageHasNoMandatoryFields() {
        // Given
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        TaskListSection<PCSCase> about = TaskListSection.<PCSCase>builder("about", "About", "Group")
            .terminalPages("optionalPage").build();
        taskList.addSection(about);
        about.addPage("aboutPage");
        about.addPage("optionalPage");
        taskList.setEventPages(() -> new EventPages(
            Map.of("aboutPage", Set.of("noticeServed"), "optionalPage", Set.of("claimDueToRentArrears")),
            Map.of(), Map.of(),
            Map.of("aboutPage", List.of(new EventPages.AnswerField("noticeServed", "", null, List.of(), true)),
                   "optionalPage",
                   List.of(new EventPages.AnswerField("claimDueToRentArrears", "", null, List.of(), false))),
            Map.of()));
        taskListRegistry.register(resumePossessionClaim, taskList);
        givenDraft("{\"noticeServed\":\"YES\"}");
        PCSCase answers = PCSCase.builder().noticeServed(YesOrNo.YES).build();

        // Then
        assertThat(underTest.sectionStatuses(CASE_REFERENCE, resumePossessionClaim, answers))
            .extracting(SectionStatus::status)
            .containsExactly(TaskStatus.DONE);
    }

    @Test
    void shouldShowOnlyTheAnsweredSectionsOfAPartlyAnsweredLegacyDraftDone() {
        // Given
        givenThreeAnsweredSections();
        givenDraft("{\"noticeServed\":\"YES\"}");
        PCSCase answers = PCSCase.builder().noticeServed(YesOrNo.YES).build();

        // Then
        assertThat(underTest.sectionStatuses(CASE_REFERENCE, resumePossessionClaim, answers))
            .extracting(SectionStatus::status)
            .containsExactly(TaskStatus.DONE, TaskStatus.AVAILABLE, TaskStatus.NOT_AVAILABLE_YET);
    }

    @Test
    void shouldKeepTheAnswersOfALegacyDraftConfirmedWhenItsFirstPageIsSaved() {
        // Given
        givenThreeAnsweredSections();
        givenDraft("{\"noticeServed\":\"YES\",\"claimDueToRentArrears\":\"YES\"}");
        PCSCase caseData = PCSCase.builder().addAnotherDefendant(VerticalYesNo.NO).build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "submitPage", true, caseData,
                              underTest.snapshot(caseData));

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("aboutPage", "tenancyPage", "submitPage"), Set.of(), Set.of(),
                             Set.of("addAnotherDefendant")));
    }

    @Test
    void shouldLetAFullyAnsweredLegacyDraftSubmitOnceItIsSavedThroughTheFinalPage() {
        // Given: the draft as the first save leaves it
        givenThreeAnsweredSections();
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim)).thenReturn(true);
        givenDraft("{\"noticeServed\":\"YES\",\"claimDueToRentArrears\":\"YES\",\"addAnotherDefendant\":\"NO\","
                       + "\"savedPageIds\":[\"aboutPage\",\"tenancyPage\",\"submitPage\"]}");
        PCSCase answers = PCSCase.builder().noticeServed(YesOrNo.YES).claimDueToRentArrears(YesOrNo.YES)
            .addAnotherDefendant(VerticalYesNo.NO).build();

        // Then
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, answers)).isTrue();
    }

    @Test
    void shouldKeepAnEmptiedDraftRefusedWithNoSectionDone() {
        // Given
        givenThreeAnsweredSections();
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim)).thenReturn(true);
        givenDraft("{}");
        PCSCase answers = PCSCase.builder().build();

        // Then
        assertThat(underTest.sectionStatuses(CASE_REFERENCE, resumePossessionClaim, answers))
            .extracting(SectionStatus::status)
            .containsExactly(TaskStatus.AVAILABLE, TaskStatus.AVAILABLE, TaskStatus.NOT_AVAILABLE_YET);
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, answers)).isFalse();
    }

    @Test
    void shouldNotTreatADraftWithProgressKeysAsLegacy() {
        // Given
        givenSectionsWithAnswerOnFirstPage();
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim)).thenReturn(true);
        givenDraft("{\"noticeServed\":\"YES\",\"savedPageIds\":[]}");
        PCSCase answers = PCSCase.builder().noticeServed(YesOrNo.YES).build();

        // Then
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, answers)).isFalse();
    }

    @Test
    void shouldRefuseSubmitWhenTheDraftHasBeenEmptied() {
        // Given
        givenSectionsWithAnswerOnFirstPage();
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim)).thenReturn(true);
        givenDraft("{}");

        // Then
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, PCSCase.builder().build()))
            .isFalse();
    }

    @Test
    void shouldWriteOnlyTheKeysThatDifferFromTheDraftAsItWasRead() throws Exception {
        // Given: the draft held both answers when read; the page changes only one
        givenSectionsWithAnswerOnFirstPage();
        JsonNode draftAtRead = underTest.snapshot(PCSCase.builder()
            .noticeServed(YesOrNo.YES).claimDueToRentArrears(YesOrNo.YES).build());
        PCSCase caseData = PCSCase.builder()
            .noticeServed(YesOrNo.NO).claimDueToRentArrears(YesOrNo.YES).build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "aboutPage", true, caseData,
                              underTest.snapshot(caseData), draftAtRead);

        // Then
        org.mockito.ArgumentCaptor<String> patch = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(draftCaseDataService).patchUnsubmittedCaseData(
            org.mockito.ArgumentMatchers.eq(CASE_REFERENCE), org.mockito.ArgumentMatchers.eq(resumePossessionClaim),
            patch.capture(), org.mockito.ArgumentMatchers.any(DraftChanges.class));
        JsonNode written = objectMapper.readTree(patch.getValue());
        assertThat(written.has("noticeServed")).isTrue();
        assertThat(written.has("claimDueToRentArrears")).isFalse();
    }

    @Test
    void shouldWithdrawTheSectionAndRefuseSubmitWhenANonTerminalPageOfADoneSectionIsRejected() {
        // Given: Circumstances is done, then a non-terminal page of it is rejected
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        TaskListSection<PCSCase> circumstances = TaskListSection
            .<PCSCase>builder("circumstances", "Circumstances", "Group").terminalPages("circumstancesLast").build();
        taskList.addSection(circumstances);
        circumstances.addPage("circumstancesPage");
        circumstances.addPage("circumstancesLast");
        TaskListSection<PCSCase> submit = TaskListSection.<PCSCase>builder("submit", "Submit", "Group")
            .requiresOtherSectionsDone().terminalPages("sot").build();
        taskList.addSection(submit);
        submit.addPage("sot");
        taskListRegistry.register(resumePossessionClaim, taskList);
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "circumstancesPage", false, caseData,
                              underTest.snapshot(caseData));

        // Then: the page and the section's terminal page are unsaved, and nothing is recorded as saved
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of(), Set.of(), Set.of("circumstancesPage", "circumstancesLast"), Set.of()));

        // And with those pages unsaved, Circumstances is not Done and the claim cannot be submitted
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim)).thenReturn(true);
        givenDraft("{\"savedPageIds\":[]}");
        assertThat(underTest.sectionStatuses(CASE_REFERENCE, resumePossessionClaim, caseData))
            .extracting(SectionStatus::status).containsExactly(TaskStatus.AVAILABLE, TaskStatus.NOT_AVAILABLE_YET);
        assertThat(underTest.isReadyToSubmit(CASE_REFERENCE, resumePossessionClaim, caseData)).isFalse();
    }

}
