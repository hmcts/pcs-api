package uk.gov.hmcts.reform.pcs.paperscan.mapping;

public record ExtractedField(
    ScanField field,
    String printedLabel,
    String text,
    Double confidence,
    Integer pageNumber,
    FieldOutcome outcome) {

    public static ExtractedField missing(ScanField field, String printedLabel, Integer pageNumber) {
        return new ExtractedField(field, printedLabel, null, null, pageNumber, FieldOutcome.MISSING);
    }
}
