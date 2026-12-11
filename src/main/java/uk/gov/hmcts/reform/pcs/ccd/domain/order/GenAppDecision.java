package uk.gov.hmcts.reform.pcs.ccd.domain.order;

/**
 * What an order decides about a general application it deals with. Every decision but listing it for a hearing
 * disposes of the application, which closes it.
 */
public enum GenAppDecision {
    /** Dealt with in the order's own wording, which alone says how: a freeform decision, or the applicant's wording. */
    DISPOSED,
    DISMISSED,
    STRUCK_OUT,
    /** Granted, on an application to adjourn a hearing: the hearing is adjourned. */
    HEARING_ADJOURNED,
    /** Granted, on an application to suspend enforcement: it is suspended on conditions. */
    ENFORCEMENT_SUSPENDED,
    /** Listed for a hearing, which leaves the application to be decided. */
    LISTED;

    /** Whether the decision disposes of the application, so that no other order decides it. */
    public boolean disposes() {
        return this != LISTED;
    }
}
