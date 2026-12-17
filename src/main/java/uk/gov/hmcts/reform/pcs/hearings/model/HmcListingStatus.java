package uk.gov.hmcts.reform.pcs.hearings.model;

/**
 * The HMC hearing status and List Assist listing status a hearing needs before it gets a hearing notice.
 */
public final class HmcListingStatus {

    public static final String LISTED = "LISTED";
    public static final String FIXED = "FIXED";

    private HmcListingStatus() {
    }

    public static boolean isListedAndFixed(String hmcStatus, String listingStatus) {
        return LISTED.equals(hmcStatus) && FIXED.equals(listingStatus);
    }
}
