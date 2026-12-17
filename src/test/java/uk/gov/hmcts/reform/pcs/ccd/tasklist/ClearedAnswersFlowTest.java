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
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseJsonMerger;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftChanges;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.TestClaimRoutingFlags;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;

import java.util.List;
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
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        taskList.setEventPages(() -> new EventPages(
            Map.of(CONTACT_PAGE, Set.of("claimantContactPhoneNumber", "overriddenClaimantContactEmail",
                                    "isCorrectClaimantContactEmail"),
                   WANT_TO_UPLOAD_PAGE, Set.of("wantToUploadDocuments"),
                   UPLOAD_PAGE, Set.of("additionalDocuments"),
                   REASONS_PAGE, Set.of("additionalReasonsForPossession")),
            Map.of(UPLOAD_PAGE, "wantToUploadDocuments=\"YES\"")));
        taskListRegistry.register(resumePossessionClaim, taskList);
        underTest = new DraftProgressService(
            draftCaseDataService, merger, objectMapper, taskListRegistry, securityContextService, featureFlagView,
            new TaskListSummaryRenderer(objectMapper, new AddressFormatter(), new MoneyFormatter()),
            TestClaimRoutingFlags.create());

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
        assertThat(underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim))
            .containsExactlyInAnyOrder(WANT_TO_UPLOAD_PAGE, UPLOAD_PAGE);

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

    void shouldLeaveOutAnswersOfAPageThatOnlyBecomesHiddenOnceAnotherHiddenPageIsStripped() {
        // Given: the upload answer hides the notice page, whose answer alone shows the reasons page
        // Given: the upload answer hides the notice page, and the reasons page is shown only by the notice answer
        TaskList<PCSCase> chained = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        chained.setEventPages(() -> new EventPages(
            Map.of("noticePage", Set.of("noticeServed"),
                   REASONS_PAGE, Set.of("additionalReasonsForPossession")),
            Map.of("noticePage", "wantToUploadDocuments=\"YES\"",
                   REASONS_PAGE, "noticeServed=\"YES\"")));
        TaskListRegistry chainedRegistry = new TaskListRegistry();
        chainedRegistry.register(resumePossessionClaim, chained);
        DraftProgressService chainedService = new DraftProgressService(
            draftCaseDataService, merger, objectMapper, chainedRegistry, securityContextService, featureFlagView,
            new TaskListSummaryRenderer(objectMapper, new AddressFormatter(), new MoneyFormatter()),
            TestClaimRoutingFlags.create());
        storedDraft.set("""
            {"wantToUploadDocuments":"NO","noticeServed":"YES",
             "additionalReasonsForPossession":{"hasReasons":"YES","reasons":"old reason"}}""");

        // When
        PCSCase submitPayload = PCSCase.builder().build();
        chainedService.mergeSavedAnswersForSubmit(
            CASE_REFERENCE, resumePossessionClaim, submitPayload);

        // Then
        assertThat(submitPayload.getNoticeServed()).isNull();
        assertThat(submitPayload.getAdditionalReasonsForPossession()).isNull();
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
    void shouldLeaveLaterSectionsDoneWhenAnEarlierSectionsAnswerChanges() {
        // Given: the user finished About you and Notice with an answer each
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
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
                   Set.of("wantToUploadDocuments")), Map.of(), Map.of(),
            Map.of(CONTACT_PAGE, List.of(new EventPages.AnswerField(
                       "claimantContactPhoneNumber", "", null, List.of(), true)),
                   WANT_TO_UPLOAD_PAGE, List.of(new EventPages.AnswerField(
                       "wantToUploadDocuments", "", null, List.of(), true))),
            Map.of()));
        taskListRegistry.register(resumePossessionClaim, taskList);
        storedDraft.set("""
            {"claimantContactPhoneNumber":"0123","wantToUploadDocuments":"YES",
             "savedPageIds":["contactPreferences","wantToUploadDocuments","noticeLast"]}""");
        PCSCase answers = PCSCase.builder()
            .claimantContactPreferences(ClaimantContactPreferences.builder().claimantContactPhoneNumber("0123").build())
            .wantToUploadDocuments(VerticalYesNo.YES).build();
        assertThat(underTest.sectionStatuses(CASE_REFERENCE, resumePossessionClaim, answers))
            .extracting(SectionStatus::status).containsExactly(TaskStatus.DONE, TaskStatus.DONE);

        // When: the user changes the phone number on About you and continues
        PCSCase payload = PCSCase.builder().claimantContactPreferences(ClaimantContactPreferences.builder()
            .claimantContactPhoneNumber("0456").build()).build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, payload);
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, true, payload,
                              underTest.snapshot(payload));

        // Then: the page completes About you, which stays Done, and Notice is untouched
        assertThat(underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim))
            .containsExactlyInAnyOrder("contactPreferences", "wantToUploadDocuments", "noticeLast");
        PCSCase after = PCSCase.builder()
            .claimantContactPreferences(ClaimantContactPreferences.builder().claimantContactPhoneNumber("0456").build())
            .wantToUploadDocuments(VerticalYesNo.YES).build();
        assertThat(underTest.sectionStatuses(CASE_REFERENCE, resumePossessionClaim, after))
            .extracting(SectionStatus::status).containsExactly(TaskStatus.DONE, TaskStatus.DONE);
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
    void shouldWithdrawOnlyTheTenancySectionWhenAnAnswerInItChanges() {
        // Given
        givenDefendantsTenancyAndNoticeSections();
        storedDraft.set("{\"wantToUploadDocuments\":\"YES\",\"savedPageIds\":[\"tenancyLast\",\"noticeLast\"]}");

        // When: the user changes the tenancy answer
        PCSCase payload = PCSCase.builder().wantToUploadDocuments(VerticalYesNo.NO).build();
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, "tenancyPage", payload);
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, "tenancyPage", true, payload,
                              underTest.snapshot(payload));

        // Then: tenancy loses its terminal page, and notice keeps its own
        assertThat(underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim))
            .containsExactlyInAnyOrder("tenancyPage", "noticeLast");
    }

    private void givenDefendantsTenancyAndNoticeSections() {
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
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

    @Test
    void shouldKeepReadOnlyValuesInTheDraftAndNotCountThemOrTheListOptionsAsAChange() throws Exception {
        // Given: a first legal rep's draft, and a second rep in the same organisation, whose start fills in
        // their own email, no organisation address flag, and the list options, with the saved choice merged in
        givenOwnedKeysThenALaterSection(Map.of(CONTACT_PAGE, Set.of("isCorrectClaimantContactEmail", "claimantType")));
        storedDraft.set("""
            {"orgAddressFound":"YES","claimantContactEmail":"first@example.com",
             "isCorrectClaimantContactEmail":"YES",
             "claimantType":{"value":{"code":"A","label":"A"},"valueCode":"A",
                            "list_items":[{"code":"A","label":"A"}]},
             "savedPageIds":["contactPreferences","laterLast"]}""");
        PCSCase payload = objectMapper.readValue("""
            {"claimantContactEmail":"second@example.com","isCorrectClaimantContactEmail":"YES",
             "claimantType":{"value":{"code":"A","label":"A"},
                            "listItems":[{"code":"A","label":"A"},{"code":"B","label":"B"}]}}""",
            PCSCase.class);

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, true, payload,
                              underTest.snapshot(payload));

        // Then: nothing is withdrawn, and the read-only flag the payload lacks is still in the draft
        assertThat(underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim))
            .containsExactlyInAnyOrder(CONTACT_PAGE, "laterLast");
        assertThat(objectMapper.readTree(storedDraft.get()).get("orgAddressFound").asText()).isEqualTo("YES");
    }

    @Test
    void shouldLeaveLaterSectionsWhenTheChosenValueOfAListChanges() throws Exception {
        // Given
        givenOwnedKeysThenALaterSection(Map.of(CONTACT_PAGE, Set.of("claimantType")));
        storedDraft.set("""
            {"claimantType":{"value":{"code":"A","label":"A"},"listItems":[]},
             "savedPageIds":["contactPreferences","laterLast"]}""");
        PCSCase payload = objectMapper.readValue(
            "{\"claimantType\":{\"value\":{\"code\":\"B\",\"label\":\"B\"},\"listItems\":[]}}", PCSCase.class);

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, true, payload,
                              underTest.snapshot(payload));

        // Then
        assertThat(underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim))
            .containsExactlyInAnyOrder(CONTACT_PAGE, "laterLast");
    }

    @Test
    void shouldKeepTheReadOnlyMembersOfAComplexAnswerInTheDraftWhenTheUserChangesAnEditableOne() throws Exception {
        // Given
        givenOwnedKeysThenALaterSection(Map.of(CONTACT_PAGE, Set.of("clientClaimantDetails")),
                                        Map.of("clientClaimantDetails", Set.of("firstName")));
        storedDraft.set("""
            {"clientClaimantDetails":{"firstName":"Ann","addressSectionLabel":"worked out"},
             "savedPageIds":["contactPreferences","laterLast"]}""");
        PCSCase payload = PCSCase.builder()
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .clientClaimantDetails(ClientClaimantDetails.builder().firstName("Bob").build()).build())
            .build();

        // When
        underTest.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, payload);
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, true, payload,
                              underTest.snapshot(payload));

        // Then
        JsonNode details = objectMapper.readTree(storedDraft.get()).get("clientClaimantDetails");
        assertThat(details.get("firstName").asText()).isEqualTo("Bob");
        assertThat(details.get("addressSectionLabel").asText()).isEqualTo("worked out");
        assertThat(underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim))
            .containsExactlyInAnyOrder(CONTACT_PAGE, "laterLast");
    }

    @Test
    void shouldSaveTheAnswersButUnsaveThePageWhenTheCallbackRejectsIt() {
        // Given
        givenOwnedKeysThenALaterSection(Map.of(CONTACT_PAGE, Set.of("claimantContactPhoneNumber")));
        storedDraft.set("{\"savedPageIds\":[\"contactPreferences\",\"laterLast\"]}");
        PCSCase payload = PCSCase.builder().claimantContactPreferences(ClaimantContactPreferences.builder()
            .claimantContactPhoneNumber("not a number").build()).build();

        // When
        underTest.saveAnswers(CASE_REFERENCE, resumePossessionClaim, CONTACT_PAGE, false, payload,
                              underTest.snapshot(payload));

        // Then
        assertThat(underTest.savedPageIds(CASE_REFERENCE, resumePossessionClaim)).containsExactly("laterLast");
        assertThat(storedDraft.get()).contains("not a number");
    }

    private void givenOwnedKeysThenALaterSection(Map<String, Set<String>> ownedKeys) {
        givenOwnedKeysThenALaterSection(ownedKeys, Map.of());
    }

    private void givenOwnedKeysThenALaterSection(Map<String, Set<String>> ownedKeys,
                                                 Map<String, Set<String>> editableMembers) {
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        TaskListSection<PCSCase> first = TaskListSection.<PCSCase>builder("first", "First", "G")
            .terminalPages(CONTACT_PAGE).build();
        taskList.addSection(first);
        first.addPage(CONTACT_PAGE);
        TaskListSection<PCSCase> later = TaskListSection.<PCSCase>builder("later", "Later", "G")
            .terminalPages("laterLast").build();
        taskList.addSection(later);
        later.addPage("laterLast");
        taskList.setEventPages(() -> new EventPages(ownedKeys, Map.of(), editableMembers));
        taskListRegistry.register(resumePossessionClaim, taskList);
    }

}
