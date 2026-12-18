package uk.gov.hmcts.reform.pcs.ccd.event;

import lombok.experimental.UtilityClass;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;

import java.util.EnumSet;

@UtilityClass
public class EventStates {

    /** Every state except unsubmitted drafts and cases pending disposal, including any states added later. */
    public static State[] addCaseNote() {
        return allStatesExcept(
            State.AWAITING_SUBMISSION_TO_HMCTS,
            State.AWAITING_RESUBMISSION_TO_HMCTS,
            State.PendingDisposal
        );
    }

    public static State[] createCaseLink() {
        return new State[] {
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.CASE_STAYED,
            State.BREATHING_SPACE,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.DECISION_OUTCOME,
            State.ALL_FINAL_ORDERS_ISSUED
        };
    }

    public static State[] createFlags() {
        return new State[] {
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.CASE_STAYED,
            State.BREATHING_SPACE,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.DECISION_OUTCOME,
            State.ALL_FINAL_ORDERS_ISSUED,
            State.CLOSED
        };
    }

    public static State[] enterGenApp() {
        return new State[] {
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.CASE_STAYED,
            State.BREATHING_SPACE,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.DECISION_OUTCOME,
            State.ALL_FINAL_ORDERS_ISSUED
        };
    }

    public static State[] makeAnApplication() {
        return createFlags();
    }

    public static State[] legalRepUploadDocuments() {
        return new State[] {
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.CASE_STAYED,
            State.BREATHING_SPACE,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.DECISION_OUTCOME,
            State.ALL_FINAL_ORDERS_ISSUED
        };
    }

    public static State[] respondPossessionClaim() {
        return createCaseLink();
    }

    public static State[] claimantMakeAnApplication() {
        return new State[] {
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.CASE_STAYED,
            State.BREATHING_SPACE,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.DECISION_OUTCOME,
            State.ALL_FINAL_ORDERS_ISSUED,
            State.CLOSED
        };
    }

    public static State[] manageHearing() {
        return new State[] {
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.BREATHING_SPACE,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.DECISION_OUTCOME,
            State.ALL_FINAL_ORDERS_ISSUED
        };
    }

    public static State[] resumePossessionClaim() {
        return new State[] {
            State.AWAITING_SUBMISSION_TO_HMCTS
        };
    }

    public static State[] uploadDocuments() {
        return new State[] {
            State.AWAITING_RESUBMISSION_TO_HMCTS,
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.CASE_STAYED,
            State.BREATHING_SPACE,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.DECISION_OUTCOME,
            State.ALL_FINAL_ORDERS_ISSUED,
            State.CLOSED
        };
    }

    public static State[] amendFlags() {
        return new State[] {
            State.PENDING_CASE_ISSUED,
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.CASE_STAYED,
            State.BREATHING_SPACE,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.DECISION_OUTCOME,
            State.ALL_FINAL_ORDERS_ISSUED,
            State.CLOSED
        };
    }

    public static State[] paperResponseDefendant() {
        return createFlags();
    }

    public static State[] maintainCaseLink() {
        return amendFlags();
    }

    public static State[] requestSupport() {
        return new State[] {
            State.PENDING_CASE_ISSUED,
            State.CASE_ISSUED,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.DECISION_OUTCOME,
            State.CASE_PROGRESSION,
            State.ALL_FINAL_ORDERS_ISSUED,
            State.CASE_STAYED,
            State.BREATHING_SPACE
        };
    }

    public static State[] manageSupport() {
        return requestSupport();
    }

    public static State[] reviewSupportRequest() {
        return requestSupport();
    }

    /** The states a judge can make an order in, and so a party can file the order it proposes. */
    public static State[] makeOrder() {
        return new State[] {
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.DECISION_OUTCOME
        };
    }

    public static State[] addJudicialNote() {
        return new State[] {
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.CASE_STAYED,
            State.BREATHING_SPACE,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.DECISION_OUTCOME,
            State.ALL_FINAL_ORDERS_ISSUED
        };
    }

    public static State[] addBailiffNoteStates() {
        return new State[] {
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.CASE_STAYED,
            State.BREATHING_SPACE,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.DECISION_OUTCOME,
            State.ALL_FINAL_ORDERS_ISSUED,
            State.CLOSED
        };
    }

    public static State[] recordWarrantOutcome() {
        return new State[] {
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.CASE_STAYED,
            State.BREATHING_SPACE,
            State.CLOSED
        };
    }

    private static State[] allStatesExcept(State first, State... rest) {
        return EnumSet.complementOf(EnumSet.of(first, rest)).toArray(State[]::new);
    }
}
