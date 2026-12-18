package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

/**
 * The kinds of document the bulk print sweep can hold back, which court staff release with the Release Pack event.
 */
public enum HeldPackType {
    CLAIM,
    RESPONSE,
    COUNTERCLAIM,
    GEN_APP
}
