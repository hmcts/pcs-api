package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.tasklist.SummaryField;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListHooks;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.ClaimRoutingFlags;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.exception.SecurityContextException;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.domain.CompletionNextStep.SUBMIT_AND_PAY_NOW;

/**
 * What PCS adds to the make a claim task list. Only legal representatives it is switched on for work through it;
 * everyone else keeps the journey they had.
 */
@Component
@RequiredArgsConstructor
public class ClaimTaskListHooks implements TaskListHooks<PCSCase> {

    /** Resume page routing and flags that are read live, never answers to bring back. */
    static final Set<String> TRANSIENT_KEYS = Set.of("resumeClaimKeepAnswers", "hasUnsubmittedCaseData",
                                                     "featureFlags");

    /** Answers for the private landlord journey, which the case does not use while the journey is off. */
    private static final Set<String> PRIVATE_LANDLORD_KEYS = Set.of("claimMadeFor", "clientClaimantDetails");

    private final SecurityContextService securityContextService;
    private final ClaimRoutingFlags claimRoutingFlags;
    private final FeatureFlagView featureFlagView;
    private final DraftCaseDataService draftCaseDataService;
    private final FeatureToggleService featureToggleService;
    private final ClaimSummaryFormats summaryFormats;

    @Override
    public boolean usesTaskList(long caseReference, String eventId) {
        return usesTaskList();
    }

    /**
     * Whether the current user works through the task list, which is the one rule for everything that differs
     * between them and everyone else. A request with no PCS user, such as a read by a service, does not, and the
     * flag is only evaluated for a legal representative.
     */
    public boolean usesTaskList() {
        try {
            return securityContextService.isLegalRepresentative()
                && featureToggleService.isEnabled(FeatureFlag.MAKE_A_CLAIM_LEGAL_REP_TASK_LIST);
        } catch (SecurityContextException e) {
            return false;
        }
    }

    /**
     * Show conditions and routing read the feature flags as they are now, which a saved draft's flags may no longer
     * be.
     */
    @Override
    public void deriveRouting(PCSCase data) {
        featureFlagView.setCaseFields(data);
        claimRoutingFlags.applyTo(data);
    }

    @Override
    public Set<String> ignoredDraftKeys(JsonNode draft) {
        Set<String> ignored = new HashSet<>(TRANSIENT_KEYS);
        if (!privateLandlordJourneyIsOn()) {
            ignored.addAll(PRIVATE_LANDLORD_KEYS);
        }
        return ignored;
    }

    @Override
    public boolean completesEvent(PCSCase data) {
        return data.getCompletionNextStep() == SUBMIT_AND_PAY_NOW;
    }

    /**
     * The testing support case creation and the functional tests submit with the full payload, not through the
     * pages, so there is no draft row. Any row, including one Start again emptied, means the user is working
     * through the task list.
     */
    @Override
    public boolean submitWithoutDraftAllowed(long caseReference, String eventId, PCSCase caseData) {
        return !draftCaseDataService.hasUnsubmittedCaseData(caseReference, EventId.valueOf(eventId));
    }

    @Override
    public Optional<String> formatSummaryValue(SummaryField field, JsonNode value) {
        return summaryFormats.format(field, value);
    }

    private boolean privateLandlordJourneyIsOn() {
        return featureToggleService.isEnabled(FeatureFlag.LR_PRIVATE_LANDLORD_MAKE_A_CLAIM);
    }
}
