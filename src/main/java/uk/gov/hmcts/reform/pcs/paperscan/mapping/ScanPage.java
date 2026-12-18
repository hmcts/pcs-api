package uk.gov.hmcts.reform.pcs.paperscan.mapping;

/**
 * A page Document Intelligence read: the form it belongs to and its size in the unit the regions were measured in.
 */
public record ScanPage(int number, Form form, double width, double height, String unit) {
}
