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
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseJsonMerger;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftChanges;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;

/**
 * Runs what the page decorator and the submit do against a draft that is stored the way
 * {@code DraftCaseDataService} stores it.
 */
@ExtendWith(MockitoExtension.class)
class ClearedAnswersFlowTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final String CONTACT_PAGE = "contactPreferences";
    private static final String WANT_TO_UPLOAD_PAGE = "wantToUploadDocuments";
    private static final String UPLOAD_PAGE = "uploadAdditionalDocuments";
    private static final String REASONS_PAGE = "additionalReasons";

    private final ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();
    private final DraftCaseJsonMerger merger = new DraftCaseJsonMerger(objectMapper);
    private final AtomicReference<String> storedDraft = new AtomicReference<>();

    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private FeatureFlagView featureFlagView;

    private DraftProgressService underTest;

    @BeforeEach
    void setUp() {
        TaskListRegistry taskListRegistry = new TaskListRegistry();
        TaskList<PCSCase> taskList = new TaskList<>(resumePossessionClaim.name());
        taskList.setEventPages(() -> new EventPages(
            Map.of(CONTACT_PAGE, Set.of("claimantContactPhoneNumber"),
                   WANT_TO_UPLOAD_PAGE, Set.of("wantToUploadDocuments"),
                   UPLOAD_PAGE, Set.of("additionalDocuments"),
                   REASONS_PAGE, Set.of("additionalReasonsForPossession")),
            Map.of(UPLOAD_PAGE, "wantToUploadDocuments=\"YES\"")));
        taskListRegistry.register(resumePossessionClaim, taskList);
        underTest = new DraftProgressService(
            draftCaseDataService, merger, objectMapper, taskListRegistry, securityContextService, featureFlagView);

        lenient().when(draftCaseDataService.getUnsubmittedCaseDataJson(CASE_REFERENCE, resumePossessionClaim))
            .thenAnswer(invocation -> Optional.ofNullable(storedDraft.get()));
        lenient().doAnswer(invocation -> {
            String patch = objectMapper.writeValueAsString(invocation.getArgument(1));
            DraftChanges changes = invocation.getArgument(3);
            String existing = storedDraft.get();
            String merged = existing == null ? patch : merger.mergeJson(existing, patch);
            storedDraft.set(merger.applyChanges(merged, changes));
            return null;
        }).when(draftCaseDataService).patchUnsubmittedEventData(anyLong(), any(), any(), any(DraftChanges.class));
    }

    @Test
    void shouldNotRestoreAValueTheUserClearedOnThePageWhenSubmittingFromADeepLinkToAnotherSection() throws Exception {
        // Given: the user opens the page, clears the optional phone number and continues
        storedDraft.set("""
            {"claimantContactPhoneNumber":"0123","noticeServed":"YES","savedPageIds":["contactPreferences"]}""");
        PCSCase payload = PCSCase.builder().claimantContactPreferences(ClaimantContactPreferences.builder().build())
            .build();

        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, payload);
        JsonNode before = underTest.snapshot(payload);
        assertThat(payload.getClaimantContactPreferences().getClaimantContactPhoneNumber())
            .as("the page's own answer is not filled from the draft before the callback")
            .isNull();
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, true, payload, before);

        // When: a later session enters at the final section and submits
        PCSCase submitPayload = PCSCase.builder().build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, submitPayload);

        // Then
        assertThat(objectMapper.readTree(storedDraft.get()).has("claimantContactPhoneNumber")).isFalse();
        assertThat(submitPayload.getClaimantContactPreferences().getClaimantContactPhoneNumber()).isNull();
        assertThat(submitPayload.getNoticeServed()).isEqualTo(YesOrNo.YES);
        assertThat(underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim)).containsExactly(CONTACT_PAGE);
    }

    @Test
    void shouldLeaveOutAdditionalDocumentsOnceTheUserChangesTheirAnswerFromYesToNo() throws Exception {
        // Given: documents were uploaded when the answer was Yes
        storedDraft.set("""
            {"wantToUploadDocuments":"YES",
             "additionalDocuments":[{"id":"1","value":{"description":"Old letter"}}],
             "savedPageIds":["wantToUploadDocuments","uploadAdditionalDocuments"]}""");

        // When: the user changes the answer to No and continues; Manage Case sends no documents, as that page is hidden
        PCSCase payload = PCSCase.builder().wantToUploadDocuments(VerticalYesNo.NO).build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, WANT_TO_UPLOAD_PAGE, payload);
        assertThat(payload.getAdditionalDocuments()).as("not restored before the callback").isNull();
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, WANT_TO_UPLOAD_PAGE, true, payload,
                              underTest.snapshot(payload));
        assertThat(underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim))
            .containsExactlyInAnyOrder(WANT_TO_UPLOAD_PAGE, UPLOAD_PAGE);

        // And later submits from a deep link to the final section
        PCSCase submitPayload = PCSCase.builder().build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, submitPayload);

        // Then
        assertThat(submitPayload.getAdditionalDocuments()).isNull();
        assertThat(submitPayload.getWantToUploadDocuments()).isEqualTo(VerticalYesNo.NO);
        assertThat(underTest.savedVisiblePageIds(CASE_REFERENCE, resumePossessionClaim, submitPayload))
            .containsExactly(WANT_TO_UPLOAD_PAGE);

        // And the draft still holds the documents, in case the user changes the answer back
        assertThat(objectMapper.readTree(storedDraft.get()).has("additionalDocuments")).isTrue();
        PCSCase changedBack = PCSCase.builder().wantToUploadDocuments(VerticalYesNo.YES).build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, WANT_TO_UPLOAD_PAGE, changedBack);
        assertThat(changedBack.getAdditionalDocuments()).hasSize(1);
    }

    @Test
    void shouldLeaveOutHiddenPageAnswersAtSubmitEvenWhenTheDraftStillHoldsThem() {
        // Given: a draft saved before the answer changed
        storedDraft.set("""
            {"wantToUploadDocuments":"NO",
             "additionalDocuments":[{"id":"1","value":{"description":"Old letter"}}]}""");

        // When
        PCSCase submitPayload = PCSCase.builder().build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, submitPayload);

        // Then
        assertThat(submitPayload.getAdditionalDocuments()).isNull();
    }

    @Test
    void shouldKeepAnswersOfAPageThatIsStillShown() {
        // Given
        storedDraft.set("""
            {"wantToUploadDocuments":"YES",
             "additionalDocuments":[{"id":"1","value":{"description":"Letter"}}]}""");

        // When
        PCSCase submitPayload = PCSCase.builder().build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, submitPayload);

        // Then
        assertThat(submitPayload.getAdditionalDocuments()).hasSize(1);
    }

    @Test
    void shouldKeepAValueTheUserLeftInPlace() {
        // Given
        storedDraft.set("{\"claimantContactPhoneNumber\":\"0123\"}");
        PCSCase payload = PCSCase.builder().claimantContactPreferences(ClaimantContactPreferences.builder()
                                                                          .claimantContactPhoneNumber("0123")
                                                                          .build()).build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, payload);
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, true, payload,
                              underTest.snapshot(payload));

        // Then
        PCSCase submitPayload = PCSCase.builder().build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, submitPayload);
        assertThat(submitPayload.getClaimantContactPreferences().getClaimantContactPhoneNumber()).isEqualTo("0123");
    }

    @Test
    void shouldTreatEmptyTextAsCleared() throws Exception {
        // Given
        storedDraft.set("{\"claimantContactPhoneNumber\":\"0123\"}");
        PCSCase payload = PCSCase.builder().claimantContactPreferences(ClaimantContactPreferences.builder()
                                                                          .claimantContactPhoneNumber("")
                                                                          .build()).build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, payload);
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, true, payload,
                              underTest.snapshot(payload));

        // Then
        assertThat(objectMapper.readTree(storedDraft.get()).has("claimantContactPhoneNumber")).isFalse();
    }

    @Test
    void shouldTakeAPageOutOfSavedPagesWhenACallbackClearsItsAnswers() throws Exception {
        // Given: the reasons page is saved, then another page's callback clears its answers
        storedDraft.set("""
            {"additionalReasonsForPossession":{"hasReasons":"YES"},"noticeServed":"YES",
             "savedPageIds":["additionalReasons","checkingNotice"]}""");
        PCSCase payload = PCSCase.builder().build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, "selectClaimantType", payload);
        JsonNode before = underTest.snapshot(payload);
        payload.setAdditionalReasonsForPossession(null);

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "selectClaimantType", true, payload, before);

        // Then
        JsonNode draft = objectMapper.readTree(storedDraft.get());
        assertThat(draft.has("additionalReasonsForPossession")).isFalse();
        assertThat(underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim))
            .containsExactlyInAnyOrder("checkingNotice", "selectClaimantType");
    }

    @Test
    void shouldNotRestoreAnAnswerACallbackCleared() {
        // Given: another page's callback clears noticeServed on the merged data
        storedDraft.set("{\"noticeServed\":\"YES\"}");
        PCSCase payload = PCSCase.builder().build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, payload);
        JsonNode before = underTest.snapshot(payload);
        payload.setNoticeServed(null);

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "selectClaimantType", true, payload, before);
        PCSCase submitPayload = PCSCase.builder().build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, submitPayload);

        // Then
        assertThat(submitPayload.getNoticeServed()).isNull();
    }
}
