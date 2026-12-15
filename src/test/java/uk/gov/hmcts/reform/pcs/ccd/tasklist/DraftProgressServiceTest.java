package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseJsonMerger;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftChanges;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;

@ExtendWith(MockitoExtension.class)
class DraftProgressServiceTest {

    private static final long CASE_REFERENCE = 1234L;

    private final ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();

    @Mock
    private DraftCaseDataService draftCaseDataService;

    private DraftProgressService underTest;

    @BeforeEach
    void setUp() {
        underTest = new DraftProgressService(
            draftCaseDataService, new DraftCaseJsonMerger(objectMapper), objectMapper);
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
        when(draftCaseDataService.getUnsubmittedCaseDataJson(CASE_REFERENCE, resumePossessionClaim))
            .thenReturn(Optional.of(objectMapper.writeValueAsString(draft)));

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
        when(draftCaseDataService.getUnsubmittedCaseDataJson(CASE_REFERENCE, resumePossessionClaim))
            .thenReturn(Optional.of(objectMapper.writeValueAsString(
                PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND).build())));
        PCSCase payload = PCSCase.builder().nextStepsMarkdown("derived").caseTitleMarkdown("title").build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload);

        // Then
        assertThat(payload.getNextStepsMarkdown()).isEqualTo("derived");
        assertThat(payload.getCaseTitleMarkdown()).isEqualTo("title");
        assertThat(payload.getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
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
    void shouldSaveAnswersAndRecordPage() {
        // Given
        PCSCase caseData = PCSCase.builder().noticeServed(YesOrNo.YES).build();
        JsonNode before = underTest.snapshot(caseData);

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "noticeDetails", caseData, before, Set.of());

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim,
            new DraftChanges(Set.of("noticeDetails"), Set.of()));
    }

    @Test
    void shouldRemoveAnswersACallbackCleared() {
        // Given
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
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "checkingNotice", caseData, before, Set.of());

        // Then
        ArgumentCaptor<DraftChanges> changes = ArgumentCaptor.forClass(DraftChanges.class);
        verify(draftCaseDataService).patchUnsubmittedEventData(
            any(Long.class), any(PCSCase.class), any(), changes.capture());
        assertThat(changes.getValue().removedPointers())
            .containsExactlyInAnyOrder("/showRentSectionPage", "/claimantContactPhoneNumber");
    }

    @Test
    void shouldSaveAnswersWithoutRecordingPageWhenPageIdIsNull() {
        // Given
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.saveAnswers(
            CASE_REFERENCE, resumePossessionClaim, null, caseData, underTest.snapshot(caseData), Set.of());

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(
            CASE_REFERENCE, caseData, resumePossessionClaim, DraftChanges.NONE);
    }

    @Test
    void shouldReadSavedPageIdsFromDraft() {
        // Given
        when(draftCaseDataService.getUnsubmittedCaseDataJson(CASE_REFERENCE, resumePossessionClaim))
            .thenReturn(Optional.of("{\"savedPageIds\":[\"a\",\"b\"],\"noticeServed\":\"Yes\"}"));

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
        verifyNoMoreInteractions(draftCaseDataService);
    }
}
