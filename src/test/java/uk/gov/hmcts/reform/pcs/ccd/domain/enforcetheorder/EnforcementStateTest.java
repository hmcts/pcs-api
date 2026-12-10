package uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.BREATHING_SPACE;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.CASE_PROGRESSION;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.DRAFT_DISCARDED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.PENDING_CASE_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.SUBMITTED_STATES;

class EnforcementStateTest {

    @Test
    void shouldTreatPendingCaseProgressionAndBreathingSpaceAsSubmitted() {
        assertThat(SUBMITTED_STATES).containsExactlyInAnyOrder(PENDING_CASE_ISSUED, CASE_PROGRESSION, BREATHING_SPACE);
    }

    @Test
    void shouldNotAllowSubmittedStatesToBeModified() {
        assertThatThrownBy(() -> SUBMITTED_STATES.add(DRAFT_DISCARDED))
            .isInstanceOf(UnsupportedOperationException.class);
    }
}
