package uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation;

/**
 * The longest answer each kind of claim field takes, for the legal representative's and the citizen's claim alike.
 */
public final class ClaimFieldLimits {

    public static final int NAME = 60;
    public static final int SHORT_TEXT = 250;
    public static final int MEDIUM_TEXT = 500;
    public static final int LONG_TEXT = 950;
    public static final int EXTRA_LONG_TEXT = 6400;
    // RFC 5321, and the party and notice email columns
    public static final int EMAIL = 254;
    // The legal representative journey keeps the notice email to a short text
    public static final int LEGAL_REP_NOTICE_EMAIL = SHORT_TEXT;
    public static final int ADDRESS_LINE = 100;
    public static final int POSTCODE = 14;
    public static final int STATEMENT_OF_TRUTH_NAME = 100;
    public static final int WALES_NOTICE_TYPE = 10;
    public static final int RENT_SMART_WALES_NUMBER = 40;

    private ClaimFieldLimits() {
    }
}
