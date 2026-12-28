package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import java.util.List;

public record ExtractedField(
    ScanField field,
    String printedLabel,
    String text,
    Double confidence,
    Integer pageNumber,
    FieldOutcome outcome,
    List<ScanRegion> regions) {

    public ExtractedField(ScanField field, String printedLabel, String text, Double confidence, Integer pageNumber,
                          FieldOutcome outcome) {
        this(field, printedLabel, text, confidence, pageNumber, outcome, List.of());
    }

    public static ExtractedField missing(ScanField field, String printedLabel, Integer pageNumber) {
        return missing(field, printedLabel, pageNumber, List.of());
    }

    /**
     * A field that was not found, placed where it is printed so that it can still be outlined on its page.
     */
    public static ExtractedField missing(ScanField field, String printedLabel, Integer pageNumber,
                                         List<ScanRegion> regions) {
        return new ExtractedField(field, printedLabel, null, null, pageNumber, FieldOutcome.MISSING, regions);
    }
}
