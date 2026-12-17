package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskList;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimDraftDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings("unchecked")
class ClaimSummaryServiceTest {

    private final ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();

    @Mock
    private ClaimTaskList claimTaskList;
    @Mock
    private TaskListSummaryRenderer summaryRenderer;
    @Mock
    private FeatureFlagView featureFlagView;
    @Mock
    private SecurityContextService securityContextService;

    private ClaimSummaryService underTest;

    @BeforeEach
    void setUp() {
        underTest = new ClaimSummaryService(
            claimTaskList, summaryRenderer, featureFlagView, securityContextService, objectMapper);
    }

    @Test
    void shouldSetTheSummaryOfTheAnswers() {
        // Given
        TaskList<PCSCase> taskList = mock(TaskList.class);
        when(claimTaskList.find()).thenReturn(Optional.of(taskList));
        when(claimTaskList.pageLabels()).thenReturn(Map.of("page", "Label"));
        PCSCase caseData = PCSCase.builder().build();
        when(summaryRenderer.render(eq(taskList), eq(Map.of("page", "Label")), eq(caseData), any(JsonNode.class)))
            .thenReturn("<dl>answers</dl>");

        // When
        underTest.setSummary(caseData);

        // Then
        assertThat(caseData.getClaimDraftDetails().getClaimSummaryMarkdown()).isEqualTo("<dl>answers</dl>");
    }

    @Test
    void shouldEvaluateTheSummaryAgainstTheFeatureFlagsAsTheyAreNow() {
        // Given
        TaskList<PCSCase> taskList = mock(TaskList.class);
        when(claimTaskList.find()).thenReturn(Optional.of(taskList));
        doAnswer(invocation -> {
            PCSCase live = invocation.getArgument(0);
            live.setFeatureFlags(FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.YES).build());
            return null;
        }).when(featureFlagView).setCaseFields(any(PCSCase.class));
        when(summaryRenderer.render(any(), anyMap(), any(), any(JsonNode.class))).thenAnswer(invocation -> {
            JsonNode answers = invocation.getArgument(3);
            return answers.at("/featureFlags/lrPrivateLandlordMakeAClaimEnabled").asText();
        });
        PCSCase caseData = PCSCase.builder()
            .featureFlags(FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.NO).build())
            .build();

        // When
        underTest.setSummary(caseData);

        // Then
        assertThat(caseData.getClaimDraftDetails().getClaimSummaryMarkdown()).isEqualToIgnoringCase("YES");
    }

    @Test
    void shouldLeaveOutTheSummaryWhenThereIsNothingToSummarise() {
        // Given
        when(claimTaskList.find()).thenReturn(Optional.of(mock(TaskList.class)));
        when(summaryRenderer.render(any(), anyMap(), any(), any(JsonNode.class))).thenReturn("");
        PCSCase caseData = PCSCase.builder()
            .claimDraftDetails(ClaimDraftDetails.builder().claimSummaryMarkdown("old").build()).build();

        // When
        underTest.setSummary(caseData);

        // Then
        assertThat(caseData.getClaimDraftDetails().getClaimSummaryMarkdown()).isNull();
    }

    @Test
    void shouldLeaveOutTheSummaryRatherThanStopTheUserWhenItCannotBeBuilt() {
        // Given
        when(claimTaskList.find()).thenReturn(Optional.of(mock(TaskList.class)));
        when(summaryRenderer.render(any(), anyMap(), any(), any(JsonNode.class)))
            .thenThrow(new IllegalStateException("broken"));
        PCSCase caseData = PCSCase.builder()
            .claimDraftDetails(ClaimDraftDetails.builder().claimSummaryMarkdown("old").build()).build();

        // When
        underTest.setSummary(caseData);

        // Then
        assertThat(caseData.getClaimDraftDetails().getClaimSummaryMarkdown()).isNull();
    }

    @Test
    void shouldNotSummariseForCitizens() {
        // Given
        when(securityContextService.isCitizen()).thenReturn(true);
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.setSummary(caseData);

        // Then
        verifyNoInteractions(summaryRenderer);
        verify(claimTaskList, never()).find();
        assertThat(caseData.getClaimDraftDetails()).isNull();
    }

    @Test
    void shouldDoNothingWhenTheEventHasNoTaskList() {
        // Given
        lenient().when(claimTaskList.find()).thenReturn(Optional.empty());
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.setSummary(caseData);

        // Then
        verifyNoInteractions(summaryRenderer);
    }
}
