package uk.gov.hmcts.reform.pcs.ccd.domain.paperscan;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;

/**
 * One value read from the scanned claim, with how sure Document Intelligence was and where on the scan it was found.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScanExtractedField {

    @CCD(label = "Field")
    private String fieldName;

    @CCD(label = "Label on the form")
    private String printedLabel;

    @CCD(label = "Extracted text")
    private String extractedText;

    @CCD(label = "Confidence")
    private String confidence;

    @CCD(label = "Page")
    private Integer pageNumber;

    @CCD(label = "Result")
    private String result;
}
