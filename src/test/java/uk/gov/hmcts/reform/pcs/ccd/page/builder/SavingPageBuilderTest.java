package uk.gov.hmcts.reform.pcs.ccd.page.builder;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.FieldCollection;
import uk.gov.hmcts.ccd.sdk.api.FieldCollection.FieldCollectionBuilder;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.callback.MidEvent;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.DraftProgressService;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.EventPages;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskList;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskListSection;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SavingPageBuilderTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final String TEST_PAGE_ID = "test-page";

    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private EventBuilder<PCSCase, UserRole, State> eventBuilder;
    @Mock
    private FieldCollectionBuilder<PCSCase, State, EventBuilder<PCSCase, UserRole, State>> fieldCollectionBuilder;
    @Captor
    private ArgumentCaptor<MidEvent<PCSCase, State>> midEventCaptor;

    private final EventId eventId = EventId.resumePossessionClaim;

    private SavingPageBuilder underTest;

    @BeforeEach
    void setUp() {
        when(eventBuilder.fields()).thenReturn(fieldCollectionBuilder);
        underTest = new SavingPageBuilder(draftCaseDataService, eventBuilder, eventId);
    }

    @Test
    void shouldAddMidEventToSaveUnsubmittedCaseData() {
        // Given
        underTest.page(TEST_PAGE_ID);

        PCSCase caseData = mock(PCSCase.class);

        CaseDetails<PCSCase, State> caseDetails = CaseDetails.<PCSCase, State>builder()
            .id(CASE_REFERENCE)
            .data(caseData)
            .build();

        CaseDetails<PCSCase, State> caseDetailsBefore = new CaseDetails<>();

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = getMidEventHandler()
            .handle(caseDetails, caseDetailsBefore);

        // Then
        verify(draftCaseDataService).patchUnsubmittedEventData(CASE_REFERENCE, caseData, eventId);
        assertThat(response.getData()).isEqualTo(caseData);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldWrapPageMidEventToSaveUnsubmittedCaseData() {
        // Given
        MidEvent<PCSCase, State> pageMidEvent = mock(MidEvent.class);
        AboutToStartOrSubmitResponse<PCSCase, State> pageMidEventResponse = mock(AboutToStartOrSubmitResponse.class);
        when(pageMidEvent.handle(any(), any())).thenReturn(pageMidEventResponse);

        underTest.page(TEST_PAGE_ID, pageMidEvent);

        PCSCase caseData = mock(PCSCase.class);

        CaseDetails<PCSCase, State> caseDetails = CaseDetails.<PCSCase, State>builder()
            .id(CASE_REFERENCE)
            .data(caseData)
            .build();

        CaseDetails<PCSCase, State> caseDetailsBefore = new CaseDetails<>();

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = getMidEventHandler()
            .handle(caseDetails, caseDetailsBefore);

        // Then
        InOrder inOrder = Mockito.inOrder(pageMidEvent, draftCaseDataService);
        inOrder.verify(pageMidEvent).handle(caseDetails, caseDetailsBefore);
        inOrder.verify(draftCaseDataService).patchUnsubmittedEventData(CASE_REFERENCE, caseData, eventId);
        assertThat(response).isEqualTo(pageMidEventResponse);
    }

    private MidEvent<PCSCase, State> getMidEventHandler() {
        verify(fieldCollectionBuilder).page(eq(TEST_PAGE_ID), midEventCaptor.capture());
        return midEventCaptor.getValue();
    }

    @Nested
    @SuppressWarnings("unchecked")
    class WithTaskList {

        private static final String SECTION_PAGE = "section-page";

        @Mock
        private DraftProgressService draftProgressService;

        private TaskList<PCSCase> taskList;
        private SavingPageBuilder taskListBuilder;

        @BeforeEach
        void setUpTaskList() {
            taskList = new TaskList<>("PCS", "PCS", eventId.name());
            taskListBuilder = new SavingPageBuilder(
                draftCaseDataService, eventBuilder, eventId, draftProgressService, taskList);
        }

        @Test
        void shouldCollectPagesAddedAfterASectionMarkerIntoThatSection() {
            // Given
            TaskListSection<PCSCase> first = TaskListSection.<PCSCase>builder("one", "One", "Group").build();
            MidEvent<PCSCase, State> callback = mock(MidEvent.class);

            // When
            taskListBuilder.page("before-any-section");
            taskListBuilder.section(first).page("a");
            taskListBuilder.page("b", callback);
            TaskListSection<PCSCase> second = TaskListSection.<PCSCase>builder("two", "Two", "Group").build();
            taskListBuilder.section(second).page("c");

            // Then
            assertThat(taskList.getSections()).containsExactly(first, second);
            assertThat(first.containsPage("a")).isTrue();
            assertThat(first.containsPage("b")).isTrue();
            assertThat(first.containsPage("c")).isFalse();
            assertThat(first.containsPage("before-any-section")).isFalse();
            assertThat(second.containsPage("c")).isTrue();
        }

        @Test
        void shouldIgnoreSectionMarkersWhenNotTrackingATaskList() {
            // Given
            TaskListSection<PCSCase> section = TaskListSection.<PCSCase>builder("one", "One", "Group").build();

            // When
            underTest.section(section).page("a");

            // Then
            assertThat(section.containsPage("a")).isFalse();
        }

        @Test
        void shouldMergeSavedAnswersBeforeCallbackAndRecordPageAfterIt() {
            // Given
            MidEvent<PCSCase, State> pageMidEvent = mock(MidEvent.class);
            AboutToStartOrSubmitResponse<PCSCase, State> pageResponse = mock(AboutToStartOrSubmitResponse.class);
            when(pageMidEvent.handle(any(), any())).thenReturn(pageResponse);
            JsonNode snapshot = mock(JsonNode.class);
            PCSCase caseData = mock(PCSCase.class);
            when(draftProgressService.snapshot(caseData)).thenReturn(snapshot);
            taskListBuilder.page(SECTION_PAGE, pageMidEvent);

            // When
            AboutToStartOrSubmitResponse<PCSCase, State> response = handler().handle(
                CaseDetails.<PCSCase, State>builder().id(CASE_REFERENCE).data(caseData).build(),
                new CaseDetails<>());

            // Then
            InOrder inOrder = Mockito.inOrder(draftProgressService, pageMidEvent);
            inOrder.verify(draftProgressService).mergeSavedAnswers(CASE_REFERENCE, eventId, SECTION_PAGE, caseData);
            inOrder.verify(pageMidEvent).handle(any(), any());
            inOrder.verify(draftProgressService)
                .saveAnswers(CASE_REFERENCE, eventId, SECTION_PAGE, true, caseData, snapshot, null);
            inOrder.verify(draftProgressService).setSummary(eventId, caseData);
            assertThat(response).isEqualTo(pageResponse);
            verify(draftCaseDataService, never()).patchUnsubmittedEventData(anyLong(), any(), any());
        }

        @Test
        void shouldRecordPageWhenThereIsNoPageCallback() {
            // Given
            PCSCase caseData = mock(PCSCase.class);
            JsonNode snapshot = mock(JsonNode.class);
            when(draftProgressService.snapshot(caseData)).thenReturn(snapshot);
            taskListBuilder.page(SECTION_PAGE);

            // When
            AboutToStartOrSubmitResponse<PCSCase, State> response = handler().handle(
                CaseDetails.<PCSCase, State>builder().id(CASE_REFERENCE).data(caseData).build(),
                new CaseDetails<>());

            // Then
            verify(draftProgressService)
                .saveAnswers(CASE_REFERENCE, eventId, SECTION_PAGE, true, caseData, snapshot, null);
            assertThat(response.getData()).isEqualTo(caseData);
        }

        @Test
        void shouldNotRecordPageThatFailedValidation() {
            // Given
            MidEvent<PCSCase, State> pageMidEvent = mock(MidEvent.class);
            AboutToStartOrSubmitResponse<PCSCase, State> pageResponse = AboutToStartOrSubmitResponse
                .<PCSCase, State>builder().errors(List.of("Enter a name")).build();
            when(pageMidEvent.handle(any(), any())).thenReturn(pageResponse);
            PCSCase caseData = mock(PCSCase.class);
            JsonNode snapshot = mock(JsonNode.class);
            when(draftProgressService.snapshot(caseData)).thenReturn(snapshot);
            taskListBuilder.page(SECTION_PAGE, pageMidEvent);

            // When
            handler().handle(
                CaseDetails.<PCSCase, State>builder().id(CASE_REFERENCE).data(caseData).build(),
                new CaseDetails<>());

            // Then
            verify(draftProgressService)
                .saveAnswers(CASE_REFERENCE, eventId, SECTION_PAGE, false, caseData, snapshot, null);
        }

        @Test
        void shouldNotRecordPageThatRejectedInputWithAnErrorMessageOverride() {
            // Given
            MidEvent<PCSCase, State> pageMidEvent = mock(MidEvent.class);
            AboutToStartOrSubmitResponse<PCSCase, State> pageResponse = AboutToStartOrSubmitResponse
                .<PCSCase, State>builder().errorMessageOverride("Enter a valid email").build();
            when(pageMidEvent.handle(any(), any())).thenReturn(pageResponse);
            PCSCase caseData = mock(PCSCase.class);
            JsonNode snapshot = mock(JsonNode.class);
            when(draftProgressService.snapshot(caseData)).thenReturn(snapshot);
            taskListBuilder.page(SECTION_PAGE, pageMidEvent);

            // When
            handler().handle(
                CaseDetails.<PCSCase, State>builder().id(CASE_REFERENCE).data(caseData).build(),
                new CaseDetails<>());

            // Then
            verify(draftProgressService)
                .saveAnswers(CASE_REFERENCE, eventId, SECTION_PAGE, false, caseData, snapshot, null);
        }

        @Test
        void shouldReadPageKeysAndShowConditionsFromTheEventsFieldCollection() {
            // Given
            FieldCollection fieldCollection = FieldCollection.builder()
                .fields(List.of(
                    Field.builder().id("optionalNote").page(SECTION_PAGE),
                    Field.builder().id("shownTwice").page(SECTION_PAGE),
                    Field.builder().id("shownTwice").page("other-page")))
                .pageShowConditions(Map.of("other-page", "optionalNote=\"Yes\""))
                .build();
            when(fieldCollectionBuilder.build()).thenReturn(fieldCollection);

            // When
            EventPages eventPages = taskList.getEventPages();

            // Then
            assertThat(eventPages.ownedKeys(SECTION_PAGE)).containsExactly("optionalNote");
        }

        private MidEvent<PCSCase, State> handler() {
            verify(fieldCollectionBuilder).page(eq(SECTION_PAGE), midEventCaptor.capture());
            return midEventCaptor.getValue();
        }
    }

}
