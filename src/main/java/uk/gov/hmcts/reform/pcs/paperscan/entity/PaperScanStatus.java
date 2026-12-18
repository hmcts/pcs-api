package uk.gov.hmcts.reform.pcs.paperscan.entity;

public enum PaperScanStatus {
    AWAITING_EXTRACTION,
    EXTRACTION_SUBMITTED,
    EXTRACTED,
    FAILED,
    ANSWERS_SAVED,
    CASE_CREATED,
    EXPIRED;

    public boolean isExtractionFinished() {
        return this != AWAITING_EXTRACTION && this != EXTRACTION_SUBMITTED;
    }
}
