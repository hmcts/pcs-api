package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.CaseStateRepository;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * Listing the first hearing on the main claim moves a case from Case Issued or Judicial Referral to
 * Hearing Readiness. A case already at Hearing Readiness or beyond stays where it is, and a hearing
 * for an application or of another type does not move the main claim.
 */
@Component
@RequiredArgsConstructor
public class HearingReadiness {

    private static final Set<State> AWAITING_A_HEARING = EnumSet.of(State.CASE_ISSUED, State.JUDICIAL_REFERRAL);
    private static final Set<HearingType> MAIN_CLAIM_HEARINGS = EnumSet.of(HearingType.POSSESSION,
                                                                           HearingType.ADJOURNED);

    private final CaseStateRepository caseStates;

    /** The state the case moves to now that this hearing has been added, if it moves at all. */
    public Optional<State> afterAdding(long caseReference, HearingEntity hearing) {
        if (!MAIN_CLAIM_HEARINGS.contains(hearing.getType())
            || !AWAITING_A_HEARING.contains(caseStates.currentState(caseReference))) {
            return Optional.empty();
        }
        return Optional.of(State.HEARING_READINESS);
    }
}
