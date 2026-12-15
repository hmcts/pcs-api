package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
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
    void shouldDiscardKeysFromTheDraftWithoutChangingOtherAnswers() {
        // When
        underTest.discardFromDraft(CASE_REFERENCE, resumePossessionClaim, Set.of("claimMadeFor"));

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, Map.of(), resumePossessionClaim, new DraftChanges(Set.of(), Set.of("/claimMadeFor")));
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
