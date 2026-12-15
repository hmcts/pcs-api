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
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;

/**
 * Runs the pieces the page decorator and the submit use against a draft that is stored the way
 * {@code DraftCaseDataService} stores it.
 */
@ExtendWith(MockitoExtension.class)
class ClearedAnswersFlowTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final String PAGE = "contactPreferences";
    private static final Set<String> PAGE_KEYS = Set.of("claimantContactPhoneNumber");

    private final ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();
    private final DraftCaseJsonMerger merger = new DraftCaseJsonMerger(objectMapper);
    private final AtomicReference<String> storedDraft = new AtomicReference<>();

    @Mock
    private DraftCaseDataService draftCaseDataService;

    private DraftProgressService underTest;

    @BeforeEach
    void setUp() throws Exception {
        underTest = new DraftProgressService(draftCaseDataService, merger, objectMapper);

        lenient().when(draftCaseDataService.getUnsubmittedCaseDataJson(CASE_REFERENCE, resumePossessionClaim))
            .thenAnswer(invocation -> Optional.ofNullable(storedDraft.get()));
        doAnswer(invocation -> {
            String patch = objectMapper.writeValueAsString(invocation.getArgument(1));
            DraftChanges changes = invocation.getArgument(3);
            String existing = storedDraft.get();
            String merged = existing == null ? patch : merger.mergeJson(existing, patch);
            storedDraft.set(merger.applyChanges(merged, changes));
            return null;
        }).when(draftCaseDataService).patchUnsubmittedEventData(anyLong(), any(), any(), any(DraftChanges.class));

        storedDraft.set(objectMapper.writeValueAsString(PCSCase.builder()
            .claimantContactPreferences(ClaimantContactPreferences.builder()
                                            .claimantContactPhoneNumber("0123")
                                            .build())
            .noticeServed(YesOrNo.YES)
            .build()));
    }

    @Test
    void shouldNotRestoreAValueTheUserClearedOnThePageWhenSubmittingFromADeepLinkToAnotherSection() throws Exception {
        // Given: the user opens the page, clears the optional phone number and continues
        PCSCase payload = PCSCase.builder().claimantContactPreferences(ClaimantContactPreferences.builder().build())
            .build();

        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload, PAGE_KEYS);
        JsonNode before = underTest.snapshot(payload);
        assertThat(payload.getClaimantContactPreferences().getClaimantContactPhoneNumber())
            .as("the page's own answer is not filled from the draft before the callback")
            .isNull();
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, PAGE, payload, before, PAGE_KEYS);

        // When: a later session enters at the final section and submits
        PCSCase submitPayload = PCSCase.builder().completionNextStep(null).build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, submitPayload);

        // Then
        assertThat(objectMapper.readTree(storedDraft.get()).has("claimantContactPhoneNumber")).isFalse();
        assertThat(submitPayload.getClaimantContactPreferences().getClaimantContactPhoneNumber()).isNull();
        assertThat(submitPayload.getNoticeServed()).isEqualTo(YesOrNo.YES);
        assertThat(underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim)).containsExactly(PAGE);
    }

    @Test
    void shouldKeepAValueTheUserLeftInPlace() {
        // Given
        PCSCase payload = PCSCase.builder().claimantContactPreferences(ClaimantContactPreferences.builder()
                                                                          .claimantContactPhoneNumber("0123")
                                                                          .build()).build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload, PAGE_KEYS);
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, PAGE, payload,
                              underTest.snapshot(payload), PAGE_KEYS);

        // Then
        PCSCase submitPayload = PCSCase.builder().build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, submitPayload);
        assertThat(submitPayload.getClaimantContactPreferences().getClaimantContactPhoneNumber()).isEqualTo("0123");
    }

    @Test
    void shouldTreatEmptyTextAsCleared() throws Exception {
        // Given
        PCSCase payload = PCSCase.builder().claimantContactPreferences(ClaimantContactPreferences.builder()
                                                                          .claimantContactPhoneNumber("")
                                                                          .build()).build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload, PAGE_KEYS);
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, PAGE, payload,
                              underTest.snapshot(payload), PAGE_KEYS);

        // Then
        assertThat(objectMapper.readTree(storedDraft.get()).has("claimantContactPhoneNumber")).isFalse();
    }

    @Test
    void shouldKeepAnswersOfOtherPagesWhenAPageIsContinued() throws Exception {
        // Given
        PCSCase payload = PCSCase.builder().build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload, PAGE_KEYS);
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, PAGE, payload,
                              underTest.snapshot(payload), PAGE_KEYS);

        // Then
        assertThat(payload.getNoticeServed()).isEqualTo(YesOrNo.YES);
        assertThat(objectMapper.readTree(storedDraft.get()).get("noticeServed").asText()).isEqualTo("YES");
    }

    @Test
    void shouldNotRestoreAnAnswerACallbackCleared() throws Exception {
        // Given: another page's callback clears noticeServed on the merged data
        PCSCase payload = PCSCase.builder().build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload, Set.of());
        JsonNode before = underTest.snapshot(payload);
        payload.setNoticeServed(null);

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "selectClaimantType", payload, before,
                              Set.of());
        PCSCase submitPayload = PCSCase.builder().build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, submitPayload);

        // Then
        assertThat(submitPayload.getNoticeServed()).isNull();
    }
}
