package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.tasklist.EventPages;
import uk.gov.hmcts.ccd.sdk.tasklist.EventPages.AnswerField;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskList;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListDraftChanges;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.TestClaimRoutingFlags;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings("unchecked")
class ClaimDraftStoreTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final String EVENT = resumePossessionClaim.name();

    private static final String RENT_ARREARS = "claimDueToRentArrears";
    private static final String NOTICE_SERVED = "noticeServed";
    private static final String WANT_TO_UPLOAD = "wantToUploadDocuments";

    private final ObjectMapper objectMapper = new JacksonConfiguration().getMapper();
    private final AtomicReference<String> storedDraft = new AtomicReference<>();

    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private ClaimTaskList claimTaskList;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private FeatureFlagView featureFlagView;

    private ClaimDraftStore underTest;

    @BeforeEach
    void setUp() {
        ClaimTaskListHooks hooks =
            new ClaimTaskListHooks(
                securityContextService, TestClaimRoutingFlags.create(), featureFlagView, draftCaseDataService,
                mock(FeatureToggleService.class));
        underTest = new ClaimDraftStore(draftCaseDataService, pcsCaseService, claimTaskList, hooks, objectMapper);

        lenient().when(draftCaseDataService.getUnsubmittedCaseDataJson(CASE_REFERENCE, resumePossessionClaim))
            .thenAnswer(invocation -> Optional.ofNullable(storedDraft.get()));
        lenient().doAnswer(invocation -> {
            UnaryOperator<String> update = invocation.getArgument(2);
            storedDraft.set(update.apply(storedDraft.get() == null ? "{}" : storedDraft.get()));
            return null;
        }).when(draftCaseDataService).updateUnsubmittedCaseData(eq(CASE_REFERENCE), eq(resumePossessionClaim), any());

        PcsCaseEntity pcsCase = mock(PcsCaseEntity.class);
        lenient().when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.ENGLAND);
        lenient().when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCase);
        TaskList<PCSCase> taskList = taskList();
        lenient().when(claimTaskList.find()).thenReturn(Optional.of(taskList));
    }

    @Test
    void shouldFindNoDraftWhenNoneIsSaved() {
        assertThat(underTest.load(CASE_REFERENCE, EVENT)).isEmpty();
    }

    @Test
    void shouldLoadTheSavedDraftAsItIsWhenItRecordsItsSavedPages() {
        storedDraft.set("{\"claimDueToRentArrears\":\"Yes\",\"savedPageIds\":[\"pageA\"]}");

        assertThat(readTree(underTest.load(CASE_REFERENCE, EVENT).orElseThrow()))
            .isEqualTo(readTree(storedDraft.get()));
    }


    @Test
    void shouldLoadALegacyDraftsYesOrNoAnswersAsTheSdkWritesThemAndKeepEverythingElse() {
        // Given
        storedDraft.set("{\"claimDueToRentArrears\":\"YES\",\"wantToUploadDocuments\":\"YES\","
                            + "\"keyTheCaseDoesNotKnow\":\"YES\"}");

        // When
        JsonNode loaded = readTree(underTest.load(CASE_REFERENCE, EVENT).orElseThrow());

        // Then: YesOrNo takes the SDK's casing, the other enum and unknown values are untouched
        assertThat(loaded.get(RENT_ARREARS).asText()).isEqualTo("Yes");
        assertThat(loaded.get(WANT_TO_UPLOAD).asText()).isEqualTo("YES");
        assertThat(loaded.get("keyTheCaseDoesNotKnow").asText()).isEqualTo("YES");
        assertThat(loaded.has("savedPageIds")).isTrue();
    }

    @Test
    void shouldLeaveADraftTheSdkWroteAsItIs() {
        storedDraft.set("{\"claimDueToRentArrears\":\"YES\",\"savedPageIds\":[]}");

        assertThat(readTree(underTest.load(CASE_REFERENCE, EVENT).orElseThrow()))
            .isEqualTo(readTree(storedDraft.get()));
    }

    @Test
    void shouldStoreALegacyDraftInTheSdksCasingWhenTheFirstPatchIsSaved() {
        // Given
        storedDraft.set("{\"claimDueToRentArrears\":\"YES\"}");
        TaskListDraftChanges changes = new TaskListDraftChanges(
            Map.of(WANT_TO_UPLOAD, JsonNodeFactory.instance.textNode("YES")), Set.of(), Set.of("pageC"), Set.of());

        // When
        underTest.patch(CASE_REFERENCE, EVENT, changes);

        // Then
        assertThat(readTree(storedDraft.get()).get(RENT_ARREARS).asText()).isEqualTo("Yes");
    }

    @Test
    void shouldNotTreatAnEmptyOrRoutingOnlyDraftAsLegacy() {
        storedDraft.set("{\"hasUnsubmittedCaseData\":\"Yes\",\"featureFlags\":{}}");

        assertThat(readTree(underTest.load(CASE_REFERENCE, EVENT).orElseThrow()).has("savedPageIds")).isFalse();
    }

    @Test
    void shouldGiveALegacyDraftTheSavedPagesItsAnswersShowToBeDone() {
        // Given: a draft saved before the task list, with the first section's only mandatory answer
        storedDraft.set("{\"claimDueToRentArrears\":\"Yes\"}");

        // When
        JsonNode loaded = readTree(underTest.load(CASE_REFERENCE, EVENT).orElseThrow());

        // Then: the blank optional page counts as visited, so the section is complete, and the other is not
        assertThat(savedPages(loaded)).containsExactlyInAnyOrder("pageA", "pageB");
        assertThat(loaded.get(RENT_ARREARS).asText()).isEqualToIgnoringCase("Yes");
    }

    @Test
    void shouldGiveAFullyAnsweredLegacyDraftEverySectionDone() {
        storedDraft.set("{\"claimDueToRentArrears\":\"Yes\",\"noticeServed\":\"Yes\","
                            + "\"wantToUploadDocuments\":\"YES\"}");

        assertThat(savedPages(readTree(underTest.load(CASE_REFERENCE, EVENT).orElseThrow())))
            .containsExactlyInAnyOrder("pageA", "pageB", "pageC");
    }

    @Test
    void shouldLeaveASectionOfALegacyDraftUnconfirmedWhileItsMandatoryQuestionIsUnanswered() {
        storedDraft.set("{\"noticeServed\":\"Yes\"}");

        assertThat(savedPages(readTree(underTest.load(CASE_REFERENCE, EVENT).orElseThrow())))
            .containsExactly("pageB");
    }

    @Test
    void shouldKeepWhatALegacyDraftShowsDoneWhenItsFirstPageIsSavedAfterwards() {
        // Given
        storedDraft.set("{\"claimDueToRentArrears\":\"Yes\"}");
        TaskListDraftChanges changes = new TaskListDraftChanges(
            Map.of(WANT_TO_UPLOAD, JsonNodeFactory.instance.textNode("YES")), Set.of(), Set.of("pageC"), Set.of());

        // When
        underTest.patch(CASE_REFERENCE, EVENT, changes);

        // Then
        JsonNode stored = readTree(storedDraft.get());
        assertThat(savedPages(stored)).containsExactlyInAnyOrder("pageA", "pageB", "pageC");
        assertThat(stored.get(WANT_TO_UPLOAD).asText()).isEqualTo("YES");
    }

    @Test
    void shouldApplyAPatchToADraftTheSdkWrote() {
        // Given
        storedDraft.set("{\"claimDueToRentArrears\":\"Yes\",\"noticeServed\":\"Yes\",\"savedPageIds\":[\"pageA\"]}");
        TaskListDraftChanges changes = new TaskListDraftChanges(
            Map.of(RENT_ARREARS, JsonNodeFactory.instance.textNode("No")), Set.of(NOTICE_SERVED), Set.of("pageB"),
            Set.of("pageA"));

        // When
        underTest.patch(CASE_REFERENCE, EVENT, changes);

        // Then
        JsonNode stored = readTree(storedDraft.get());
        assertThat(stored.get(RENT_ARREARS).asText()).isEqualTo("No");
        assertThat(stored.has(NOTICE_SERVED)).isFalse();
        assertThat(savedPages(stored)).containsExactly("pageB");
    }

    @Test
    void shouldCreateTheDraftFromThePatchWhenThereIsNone() {
        // Given
        TaskListDraftChanges changes = new TaskListDraftChanges(
            Map.of(RENT_ARREARS, JsonNodeFactory.instance.textNode("Yes")), Set.of(), Set.of("pageA"), Set.of());

        // When
        underTest.patch(CASE_REFERENCE, EVENT, changes);

        // Then
        JsonNode stored = readTree(storedDraft.get());
        assertThat(stored.get(RENT_ARREARS).asText()).isEqualTo("Yes");
        assertThat(savedPages(stored)).containsExactly("pageA");
    }

    @Test
    void shouldNotSaveTheSummaryOfTheAnswers() {
        // Given
        TaskListDraftChanges changes = new TaskListDraftChanges(
            Map.of("claimSummaryMarkdown", JsonNodeFactory.instance.textNode("<dl>"),
                   RENT_ARREARS, JsonNodeFactory.instance.textNode("Yes")),
            Set.of(), Set.of("pageA"), Set.of());

        // When
        underTest.patch(CASE_REFERENCE, EVENT, changes);

        // Then
        assertThat(readTree(storedDraft.get()).has("claimSummaryMarkdown")).isFalse();
    }

    @Test
    void shouldEmptyTheDraftOfTheCurrentUsersOrganisationWhenResetting() {
        // When
        underTest.reset(CASE_REFERENCE, EVENT);

        // Then
        verify(draftCaseDataService).resetUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim);
    }

    /** Two sections: the first has a mandatory then an optional page, the second a mandatory one. */
    private TaskList<PCSCase> taskList() {
        TaskListSection<PCSCase> one = section("one", "pageA", "pageB");
        TaskListSection<PCSCase> two = section("two", "pageC");
        TaskList<PCSCase> taskList = mock(TaskList.class);
        lenient().when(taskList.getSections()).thenReturn(List.of(one, two));
        lenient().when(taskList.getEventPages()).thenReturn(new EventPages(
            Map.of("pageA", Set.of(RENT_ARREARS), "pageB", Set.of(NOTICE_SERVED), "pageC", Set.of(WANT_TO_UPLOAD)),
            Map.of(), Map.of(),
            Map.of("pageA", List.of(new AnswerField(RENT_ARREARS, "A", null, List.of(), true)),
                   "pageB", List.of(new AnswerField(NOTICE_SERVED, "B", null, List.of(), false)),
                   "pageC", List.of(new AnswerField(WANT_TO_UPLOAD, "C", null, List.of(), true))),
            Set.of(RENT_ARREARS, NOTICE_SERVED, WANT_TO_UPLOAD), null));
        return taskList;
    }

    private static TaskListSection<PCSCase> section(String id, String... pages) {
        TaskListSection<PCSCase> section = TaskListSection.<PCSCase>builder(id, id).build();
        for (String page : pages) {
            section.addPage(page);
        }
        return section;
    }

    private static Set<String> savedPages(JsonNode draft) {
        Set<String> pages = new java.util.HashSet<>();
        draft.get("savedPageIds").forEach(page -> pages.add(page.asText()));
        return pages;
    }

    private JsonNode readTree(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
