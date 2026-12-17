package uk.gov.hmcts.reform.pcs.paperscan.entity;

public enum PaperScanStatus {
    AWAITING_EXTRACTION,
    EXTRACTION_SUBMITTED,
    EXTRACTED,
    FAILED,
    REVIEWED;

    public boolean isExtractionFinished() {
        return this == EXTRACTED || this == FAILED || this == REVIEWED;
    }
}
