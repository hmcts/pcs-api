package uk.gov.hmcts.reform.pcs.ccd.domain.genapp;

public enum GenAppState {

    PENDING_GEN_APP_ISSUED,
    GEN_APP_ISSUED,
    /** An issued order has disposed of the application, so no other order decides it. */
    GEN_APP_CLOSED;

    /** Whether an application in this state has been issued, whether or not it has since closed. */
    public static boolean isIssued(GenAppState state) {
        return state == GEN_APP_ISSUED || state == GEN_APP_CLOSED;
    }
}
