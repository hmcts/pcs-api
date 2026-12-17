package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskList;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimDraftDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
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
    private ClaimTaskListHooks hooks;
    @Mock
    private SecurityContextService securityContextService;

    private ClaimSummaryService underTest;

    @BeforeEach
    void setUp() {
        underTest = new ClaimSummaryService(claimTaskList, summaryRenderer, hooks, securityContextService,
                                            objectMapper);
    }

    @Test
    void shouldSetTheSummaryOfTheAnswers() {
        // Given
        TaskList<PCSCase> taskList = mock(TaskList.class);
        when(claimTaskList.find()).thenReturn(Optional.of(taskList));
        when(summaryRenderer.render(any(), any(PCSCase.class), any(JsonNode.class))).thenReturn("<dl>answers</dl>");
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.setSummary(caseData);

        // Then
        assertThat(caseData.getClaimDraftDetails().getClaimSummaryMarkdown()).isEqualTo("<dl>answers</dl>");
    }

    @Test
    void shouldSummariseTheAnswersWithTheRoutingTheTaskListDerivesAndLeaveTheCaseDataAlone() {
        // nested routing flags are derived on a copy too
        // Given
        when(claimTaskList.find()).thenReturn(Optional.of(mock(TaskList.class)));
        doAnswer(invocation -> {
            PCSCase evaluated = invocation.getArgument(0);
            evaluated.setShowRentSectionPage(YesOrNo.YES);
            return null;
        }).when(hooks).deriveRouting(any(PCSCase.class));
        when(summaryRenderer.render(any(), any(PCSCase.class), any(JsonNode.class))).thenAnswer(invocation -> {
            PCSCase evaluated = invocation.getArgument(1);
            JsonNode answers = invocation.getArgument(2);
            return evaluated.getShowRentSectionPage() + "/" + answers.get("showRentSectionPage").asText();
        });
        PCSCase caseData = PCSCase.builder().showRentSectionPage(YesOrNo.NO).build();

        // When
        underTest.setSummary(caseData);

        // Then
        assertThat(caseData.getClaimDraftDetails().getClaimSummaryMarkdown()).isEqualToIgnoringCase("YES/YES");
        assertThat(caseData.getShowRentSectionPage()).isEqualTo(YesOrNo.NO);
    }


    @Test
    void shouldNotChangeNestedObjectsOfTheCaseDataWhenDerivingTheRouting() {
        // Given
        when(claimTaskList.find()).thenReturn(Optional.of(mock(TaskList.class)));
        doAnswer(invocation -> {
            PCSCase evaluated = invocation.getArgument(0);
            evaluated.getTenancyLicenceDetails().setTypeOfTenancyLicence(TenancyLicenceType.INTRODUCTORY_TENANCY);
            return null;
        }).when(hooks).deriveRouting(any(PCSCase.class));
        when(summaryRenderer.render(any(), any(PCSCase.class), any(JsonNode.class))).thenReturn("");
        TenancyLicenceDetails tenancy = TenancyLicenceDetails.builder()
            .typeOfTenancyLicence(TenancyLicenceType.ASSURED_TENANCY).build();
        PCSCase caseData = PCSCase.builder().tenancyLicenceDetails(tenancy).build();

        // When
        underTest.setSummary(caseData);

        // Then
        assertThat(tenancy.getTypeOfTenancyLicence()).isEqualTo(TenancyLicenceType.ASSURED_TENANCY);
    }

    @Test
    void shouldLeaveOutTheSummaryWhenThereIsNothingToSummarise() {
        // Given
        when(claimTaskList.find()).thenReturn(Optional.of(mock(TaskList.class)));
        when(summaryRenderer.render(any(), any(PCSCase.class), any(JsonNode.class))).thenReturn("");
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
        when(summaryRenderer.render(any(), any(PCSCase.class), any(JsonNode.class)))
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
        verifyNoInteractions(summaryRenderer, hooks);
        assertThat(caseData.getClaimDraftDetails()).isNull();
    }

    @Test
    void shouldDoNothingWhenTheEventHasNoTaskList() {
        // Given
        lenient().when(claimTaskList.find()).thenReturn(Optional.empty());

        // When
        underTest.setSummary(PCSCase.builder().build());

        // Then
        verifyNoInteractions(summaryRenderer);
        verify(claimTaskList).find();
    }
}
