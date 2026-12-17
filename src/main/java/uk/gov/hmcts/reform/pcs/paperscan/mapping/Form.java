package uk.gov.hmcts.reform.pcs.paperscan.mapping;

/**
 * The paper form a scanned page belongs to. One upload can hold several forms, so each page is told apart by its
 * footer or title.
 */
public enum Form {
    N5,
    N119,
    OTHER
}
