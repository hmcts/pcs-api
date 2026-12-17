package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimDraftDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;

/**
 * Sets the summary of the answers the claim summary page shows, as the make a claim event's task list sections
 * group them.
 */
@Slf4j
@Service
public class ClaimSummaryService {

    /** Shown in place of the answers when they cannot be summarised, so the page is not skipped. */
    static final String SUMMARY_UNAVAILABLE = "<p class=\"govuk-body\">Your answers cannot be shown here. "
        + "Check them in the case tabs before you continue.</p>";

    private final ClaimTaskList claimTaskList;
    private final TaskListSummaryRenderer summaryRenderer;
    private final ClaimTaskListHooks hooks;
    private final ObjectMapper objectMapper;

    public ClaimSummaryService(ClaimTaskList claimTaskList,
                               TaskListSummaryRenderer summaryRenderer,
                               ClaimTaskListHooks hooks,
                               @Qualifier("draftCaseDataObjectMapper") ObjectMapper objectMapper) {
        this.claimTaskList = claimTaskList;
        this.summaryRenderer = summaryRenderer;
        this.hooks = hooks;
        this.objectMapper = objectMapper;
    }

    /**
     * Sets the summary in {@code caseData}. Citizens have no task list, and a summary that cannot be built is left
     * out rather than stopping the user.
     */
    public void setSummary(PCSCase caseData) {
        if (!hooks.usesTaskList()) {
            return;
        }
        claimTaskList.find().ifPresent(taskList -> {
            try {
                PCSCase evaluated = objectMapper.convertValue(caseData, PCSCase.class);
                hooks.deriveRouting(evaluated);
                JsonNode answers = objectMapper.valueToTree(evaluated);
                String summary = summaryRenderer.render(taskList, evaluated, answers);
                setSummaryMarkdown(caseData, summary.isEmpty() ? null : summary);
            } catch (RuntimeException e) {
                log.warn("Could not build the summary of the answers", e);
                setSummaryMarkdown(caseData, SUMMARY_UNAVAILABLE);
            }
        });
    }

    private static void setSummaryMarkdown(PCSCase caseData, String markdown) {
        ClaimDraftDetails details = caseData.getClaimDraftDetails();
        if (details == null && markdown != null) {
            details = new ClaimDraftDetails();
            caseData.setClaimDraftDetails(details);
        }
        if (details != null) {
            details.setClaimSummaryMarkdown(markdown);
        }
    }
}
