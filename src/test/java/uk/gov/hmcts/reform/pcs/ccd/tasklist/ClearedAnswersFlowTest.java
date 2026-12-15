package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalReasons;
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
        TaskList<PCSCase> taskList = new TaskList<>(resumePossessionClaim.name());
        taskList.setEventPages(() -> new EventPages(
            Map.of(CONTACT_PAGE, Set.of("claimantContactPhoneNumber", "overriddenClaimantContactEmail",
                                    "isCorrectClaimantContactEmail"),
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
            String base = existing == null || changes.replacedKeys().isEmpty()
                ? existing : merger.removeKeys(existing, changes.replacedKeys());
            String merged = base == null ? patch : merger.mergeJson(base, patch);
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

    @Test
    void shouldNotSubmitAnOverrideEmailTheUserNoLongerNeedsOnceTheyConfirmTheEmailIsCorrect() throws Exception {
        // Given: an override was saved, and the user now says the email is correct, so Manage Case drops it
        storedDraft.set("""
            {"isCorrectClaimantContactEmail":"NO","overriddenClaimantContactEmail":"rejected@example.com",
             "savedPageIds":["contactPreferences"]}""");
        PCSCase payload = PCSCase.builder().claimantContactPreferences(ClaimantContactPreferences.builder()
            .isCorrectClaimantContactEmail(VerticalYesNo.YES).build()).build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, payload);
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, true, payload,
                              underTest.snapshot(payload));
        PCSCase submitPayload = PCSCase.builder().build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, submitPayload);

        // Then
        assertThat(objectMapper.readTree(storedDraft.get()).has("overriddenClaimantContactEmail")).isFalse();
        assertThat(submitPayload.getClaimantContactPreferences().getOverriddenClaimantContactEmail()).isNull();
        assertThat(submitPayload.getClaimantContactPreferences().getIsCorrectClaimantContactEmail())
            .isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldReplaceANestedAnswerWholesaleSoPartsTheUserRemovedDoNotComeBack() throws Exception {
        // Given: the draft has the reasons; the user answers No, so Manage Case sends no reasons
        storedDraft.set("""
            {"additionalReasonsForPossession":{"hasReasons":"YES","reasons":"old reason"}}""");
        PCSCase payload = PCSCase.builder()
            .additionalReasonsForPossession(AdditionalReasons.builder().hasReasons(VerticalYesNo.NO).build())
            .build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, REASONS_PAGE, payload);
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, REASONS_PAGE, true, payload,
                              underTest.snapshot(payload));
        PCSCase submitPayload = PCSCase.builder().build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, submitPayload);

        // Then
        assertThat(objectMapper.readTree(storedDraft.get()).get("additionalReasonsForPossession").has("reasons"))
            .isFalse();
        assertThat(submitPayload.getAdditionalReasonsForPossession().getHasReasons()).isEqualTo(VerticalYesNo.NO);
        assertThat(submitPayload.getAdditionalReasonsForPossession().getReasons()).isNull();
    }

    @Test
    void shouldReopenLaterSectionsButKeepTheirAnswersWhenAnEarlierAnswerChanges() {
        // Given: the user finished About you and Notice with an answer each
        TaskList<PCSCase> taskList = new TaskList<>(resumePossessionClaim.name());
        TaskListSection<PCSCase> aboutYou = TaskListSection.<PCSCase>builder("about", "About you", "G")
            .terminalPages(CONTACT_PAGE).build();
        TaskListSection<PCSCase> notice = TaskListSection.<PCSCase>builder("notice", "Notice", "G")
            .terminalPages("noticeLast").build();
        taskList.addSection(aboutYou);
        aboutYou.addPage(CONTACT_PAGE);
        taskList.addSection(notice);
        notice.addPage(WANT_TO_UPLOAD_PAGE);
        notice.addPage("noticeLast");
        taskList.setEventPages(() -> new EventPages(
            Map.of(CONTACT_PAGE, Set.of("claimantContactPhoneNumber"), WANT_TO_UPLOAD_PAGE,
                   Set.of("wantToUploadDocuments")), Map.of()));
        taskListRegistry.register(resumePossessionClaim, taskList);
        storedDraft.set("""
            {"claimantContactPhoneNumber":"0123","wantToUploadDocuments":"YES",
             "savedPageIds":["contactPreferences","wantToUploadDocuments","noticeLast"]}""");
        PCSCase answers = PCSCase.builder().build();
        assertThat(taskList.statuses(answers, underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim), Set.of()))
            .extracting(SectionStatus::status).containsExactly(TaskStatus.DONE, TaskStatus.DONE);

        // When: the user changes the phone number on About you and continues
        PCSCase payload = PCSCase.builder().claimantContactPreferences(ClaimantContactPreferences.builder()
            .claimantContactPhoneNumber("0456").build()).build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, payload);
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, true, payload,
                              underTest.snapshot(payload));

        // Then: Notice is In progress, not Available, because it still has its answer
        PCSCase draftAnswers = PCSCase.builder().wantToUploadDocuments(VerticalYesNo.YES).build();
        assertThat(taskList.statuses(draftAnswers, underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim),
                                     underTest.sectionIdsWithAnswers(resumePossessionClaim, draftAnswers)))
            .extracting(SectionStatus::status).containsExactly(TaskStatus.DONE, TaskStatus.IN_PROGRESS);
    }

    @Test
    void shouldNotReopenALaterSectionWhenAnEarlierSectionIsAnsweredForTheFirstTime() {
        // Given: notice is done, and defendants has no answer in the draft yet
        givenDefendantsTenancyAndNoticeSections();
        storedDraft.set("{\"savedPageIds\":[\"tenancyLast\",\"noticeLast\"]}");

        // When: the user answers defendants for the first time
        PCSCase payload = PCSCase.builder().noticeServed(YesOrNo.YES).build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, "defendantsPage", payload);
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "defendantsPage", true, payload,
                              underTest.snapshot(payload));

        // Then
        assertThat(underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim))
            .containsExactlyInAnyOrder("tenancyLast", "noticeLast", "defendantsPage");
    }

    @Test
    void shouldReopenNoticeWhenAnAnswerInTheTenancySectionChanges() {
        // Given
        givenDefendantsTenancyAndNoticeSections();
        storedDraft.set("{\"wantToUploadDocuments\":\"YES\",\"savedPageIds\":[\"tenancyLast\",\"noticeLast\"]}");

        // When: the user changes the tenancy answer
        PCSCase payload = PCSCase.builder().wantToUploadDocuments(VerticalYesNo.NO).build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, "tenancyPage", payload);
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "tenancyPage", true, payload,
                              underTest.snapshot(payload));

        // Then
        assertThat(underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim))
            .containsExactly("tenancyPage");
        TaskList<PCSCase> taskList = taskListRegistry.find(resumePossessionClaim).orElseThrow();
        assertThat(taskList.statuses(PCSCase.builder().build(),
                                     underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim), Set.of()))
            .extracting(SectionStatus::status)
            .containsExactly(TaskStatus.AVAILABLE, TaskStatus.IN_PROGRESS, TaskStatus.AVAILABLE);
    }

    private void givenDefendantsTenancyAndNoticeSections() {
        TaskList<PCSCase> taskList = new TaskList<>(resumePossessionClaim.name());
        TaskListSection<PCSCase> defendants = TaskListSection.<PCSCase>builder("defendants", "Defendants", "G")
            .terminalPages("defendantsPage").build();
        TaskListSection<PCSCase> tenancy = TaskListSection.<PCSCase>builder("tenancy", "Tenancy", "G")
            .terminalPages("tenancyLast").build();
        taskList.addSection(defendants);
        defendants.addPage("defendantsPage");
        taskList.addSection(tenancy);
        tenancy.addPage("tenancyPage");
        tenancy.addPage("tenancyLast");
        TaskListSection<PCSCase> notice = TaskListSection.<PCSCase>builder("notice", "Notice", "G")
            .terminalPages("noticeLast").build();
        taskList.addSection(notice);
        notice.addPage("noticeLast");
        taskList.setEventPages(() -> new EventPages(
            Map.of("defendantsPage", Set.of("noticeServed"), "tenancyPage", Set.of("wantToUploadDocuments")),
            Map.of()));
        taskListRegistry.register(resumePossessionClaim, taskList);
    }

}
