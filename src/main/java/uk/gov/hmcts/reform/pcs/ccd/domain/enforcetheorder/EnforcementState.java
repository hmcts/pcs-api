package uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public enum EnforcementState {

    AWAITING_SUBMISSION_TO_HMCTS,
    PENDING_CASE_ISSUED,
    CASE_PROGRESSION,
    BREATHING_SPACE,
    REQUESTED_FOR_DELETION,
    DRAFT_DISCARDED;

    /**
     * States of an application that has been submitted and not withdrawn. BREATHING_SPACE freezes a submitted
     * application rather than withdrawing it, so it still counts as submitted.
     */
    public static final Set<EnforcementState> SUBMITTED_STATES =
        Collections.unmodifiableSet(EnumSet.of(PENDING_CASE_ISSUED, CASE_PROGRESSION, BREATHING_SPACE));

}
