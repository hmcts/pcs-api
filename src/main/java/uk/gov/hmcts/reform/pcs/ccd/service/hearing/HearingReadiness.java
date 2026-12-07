package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.camunda.CamundaService;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * Listing a hearing on the main claim moves a case to Hearing Readiness, unless the case is in
 * Breathing Space or is stayed. A hearing for an application or of another type does not move the
 * main claim. Cancelling the last main-claim hearing of a case in Hearing Readiness moves it to Case
 * Progression to wait for the next action; a case already moved on by a judicial order stays put.
 * Moving to Hearing Readiness closes the open request to list a hearing. None of this happens until
 * the updated Manage hearing is switched on, for the member of staff or by case management release 2.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class HearingReadiness {

    private static final Set<State> NOT_MOVED_BY_A_HEARING = EnumSet.of(
        State.HEARING_READINESS, State.BREATHING_SPACE, State.CASE_STAYED);
    private static final Set<HearingType> MAIN_CLAIM_HEARINGS = EnumSet.of(HearingType.POSSESSION,
                                                                           HearingType.ADJOURNED);

    private final CamundaService camundaService;
    private final FeatureToggleService featureToggleService;

    /** The state the case moves to now that this hearing has been added, if it moves at all. */
    public Optional<State> afterAdding(long caseReference, State current, HearingEntity hearing) {
        if (!movesCases()) {
            return Optional.empty();
        }
        if (!isMainClaim(hearing) || NOT_MOVED_BY_A_HEARING.contains(current)) {
            log.info("Case {} stays in {} after a {} hearing was added", caseReference, current, hearing.getType());
            return Optional.empty();
        }
        camundaService.cancelTask(caseReference, TaskType.NEW_CLAIM_CREATE_NEW_HEARING);
        return Optional.of(State.HEARING_READINESS);
    }

    /** The state the case moves to now that this hearing has been cancelled, if it moves at all. */
    public Optional<State> afterCancelling(long caseReference, State current, HearingEntity cancelled) {
        if (!movesCases()) {
            return Optional.empty();
        }
        boolean mainClaimHearingRemains = cancelled.getPcsCase().getHearings().stream()
            .anyMatch(hearing -> isMainClaim(hearing) && !Boolean.TRUE.equals(hearing.getCancelled()));
        if (mainClaimHearingRemains || current != State.HEARING_READINESS) {
            log.info("Case {} stays in {} after a {} hearing was cancelled", caseReference, current,
                     cancelled.getType());
            return Optional.empty();
        }
        return Optional.of(State.CASE_PROGRESSION);
    }

    private boolean movesCases() {
        return featureToggleService.isEnabled(FeatureFlag.MANAGE_HEARING_R2)
            || featureToggleService.isEnabled(FeatureFlag.CASE_MANAGEMENT_R2);
    }

    private static boolean isMainClaim(HearingEntity hearing) {
        return MAIN_CLAIM_HEARINGS.contains(hearing.getType());
    }
}
