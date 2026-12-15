package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseJsonMerger;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftChanges;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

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
            securityContextService, featureFlagView);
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
            CASE_REFERENCE, caseData, resumePossessionClaim, new DraftChanges(Set.of("noticeDetails"), Set.of()));
    }

    @Test
    void shouldSaveAnswersWithoutRecordingPageThatWasNotAccepted() {
        // Given
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "noticeDetails", false, caseData,
                              underTest.snapshot(caseData));

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim, DraftChanges.NONE);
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
                             Set.of("rent")));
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
    void shouldNotCountSavedPagesThatAreHidden() {
        // Given
        givenPages(Map.of(), Map.of("uploadAdditionalDocuments", "wantToUploadDocuments=\"YES\""));
        givenDraft("{\"savedPageIds\":[\"wantToUploadDocuments\",\"uploadAdditionalDocuments\"]}");
        PCSCase answers = PCSCase.builder().build();

        // When
        Set<String> saved = underTest.savedVisiblePageIds(CASE_REFERENCE, resumePossessionClaim, answers);

        // Then
        assertThat(saved).containsExactly("wantToUploadDocuments");
    }

    @Test
    void shouldChangeNothingButTheAnswersWhenThePageIsRejected() {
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
            CASE_REFERENCE, caseData, resumePossessionClaim, DraftChanges.NONE);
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
            new DraftChanges(Set.of("wantToUploadDocuments"), Set.of(), Set.of()));
    }

    @Test
    void shouldUnsaveTheTerminalPagesOfSectionsTheSavedPagesSectionInvalidates() {
        // Given
        TaskList<PCSCase> taskList = new TaskList<>(resumePossessionClaim.name());
        TaskListSection<PCSCase> tenancy = TaskListSection.<PCSCase>builder("tenancy", "Tenancy", "Group").build();
        TaskListSection<PCSCase> notice = TaskListSection.<PCSCase>builder("notice", "Notice", "Group")
            .invalidatedBy("tenancy")
            .terminalPages("noticeDetails")
            .build();
        taskList.addSection(tenancy);
        tenancy.addPage("groundsPage");
        taskList.addSection(notice);
        notice.addPage("noticeDetails");
        taskListRegistry.register(resumePossessionClaim, taskList);
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "groundsPage", true, caseData,
                              underTest.snapshot(caseData));

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("groundsPage"), Set.of(), Set.of("noticeDetails")));
    }

    @Test
    void shouldNotMergeFeatureFlagsBackFromTheDraftAndUseLiveOnesWhenThePayloadHasNone() throws Exception {
        // Given
        givenLiveFlags(VerticalYesNo.YES);
        givenDraft(objectMapper.writeValueAsString(PCSCase.builder()
            .featureFlags(FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.NO)
                              .release1dot2Enabled(VerticalYesNo.YES).build())
            .noticeServed(YesOrNo.YES)
            .build()));
        PCSCase payload = PCSCase.builder().build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload);

        // Then
        assertThat(payload.getFeatureFlags().getLrPrivateLandlordMakeAClaimEnabled()).isEqualTo(VerticalYesNo.YES);
        assertThat(payload.getFeatureFlags().getRelease1dot2Enabled()).isNull();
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
        givenPages(Map.of(), Map.of("claimMadeForPage", "featureFlags.lrPrivateLandlordMakeAClaimEnabled=\"YES\""));
        givenDraft("{\"savedPageIds\":[\"claimMadeForPage\",\"claimantInformation\"]}");
        PCSCase answers = PCSCase.builder()
            .featureFlags(FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.YES).build())
            .build();

        // When
        Set<String> saved = underTest.savedVisiblePageIds(CASE_REFERENCE, resumePossessionClaim, answers);

        // Then
        assertThat(saved).containsExactly("claimantInformation");
    }

    private void givenLiveFlags(VerticalYesNo privateLandlordMakeAClaim) {
        doAnswer(invocation -> {
            PCSCase target = invocation.getArgument(0);
            target.setFeatureFlags(FeatureFlags.builder()
                                       .lrPrivateLandlordMakeAClaimEnabled(privateLandlordMakeAClaim).build());
            return null;
        }).when(featureFlagView).setCaseFields(org.mockito.ArgumentMatchers.any(PCSCase.class));
    }

    private void givenDraft(String json) {
        when(draftCaseDataService.getUnsubmittedCaseDataJson(CASE_REFERENCE, resumePossessionClaim))
            .thenReturn(Optional.of(json));
    }

    private void givenPages(Map<String, Set<String>> ownedKeys, Map<String, String> showConditions) {
        TaskList<PCSCase> taskList = new TaskList<>(resumePossessionClaim.name());
        taskList.setEventPages(() -> new EventPages(ownedKeys, showConditions));
        taskListRegistry.register(resumePossessionClaim, taskList);
    }
}
