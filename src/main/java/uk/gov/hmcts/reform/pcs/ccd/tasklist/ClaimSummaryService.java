package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimDraftDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

/**
 * Sets the summary of the answers the claim summary page shows, as the make a claim event's task list sections
 * group them.
 */
@Slf4j
@Service
public class ClaimSummaryService {

    private static final String FEATURE_FLAGS_KEY = "featureFlags";

    private final ClaimTaskList claimTaskList;
    private final TaskListSummaryRenderer summaryRenderer;
    private final FeatureFlagView featureFlagView;
    private final SecurityContextService securityContextService;
    private final ObjectMapper objectMapper;

    public ClaimSummaryService(ClaimTaskList claimTaskList,
                               TaskListSummaryRenderer summaryRenderer,
                               FeatureFlagView featureFlagView,
                               SecurityContextService securityContextService,
                               @Qualifier("draftCaseDataObjectMapper") ObjectMapper objectMapper) {
        this.claimTaskList = claimTaskList;
        this.summaryRenderer = summaryRenderer;
        this.featureFlagView = featureFlagView;
        this.securityContextService = securityContextService;
        this.objectMapper = objectMapper;
    }

    /**
     * Sets the summary in {@code caseData}. Citizens have no task list, and a summary that cannot be built is left
     * out rather than stopping the user.
     */
    public void setSummary(PCSCase caseData) {
        if (securityContextService.isCitizen()) {
            return;
        }
        claimTaskList.find().ifPresent(taskList -> {
            try {
                String summary = summaryRenderer.render(
                    taskList, claimTaskList.pageLabels(), caseData, withLiveFlags(caseData));
                setSummaryMarkdown(caseData, summary.isEmpty() ? null : summary);
            } catch (RuntimeException e) {
                log.warn("Could not build the summary of the answers", e);
                setSummaryMarkdown(caseData, null);
            }
        });
    }

    /** Show conditions refer to the feature flags, so they are evaluated against the live ones. */
    private JsonNode withLiveFlags(PCSCase caseData) {
        JsonNode answers = objectMapper.valueToTree(caseData);
        PCSCase live = PCSCase.builder().build();
        featureFlagView.setCaseFields(live);
        if (!(answers instanceof ObjectNode copy) || live.getFeatureFlags() == null) {
            return answers;
        }
        copy.set(FEATURE_FLAGS_KEY, objectMapper.valueToTree(live.getFeatureFlags()));
        return copy;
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
