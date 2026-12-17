package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.paperscan.ScanExtractedField;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;

import java.util.List;
import java.util.Locale;

/**
 * Sets the scan, and what was read from it, on the case for the "Extracted from scan" tab.
 */
@Component
@RequiredArgsConstructor
public class PaperScanView {

    private final PaperScanService paperScanService;

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        paperScanService.findSnapshot(pcsCaseEntity.getCaseReference()).ifPresent(scan -> {
            pcsCase.setPaperScanDocument(scan.toDocument());
            pcsCase.setPaperScanExtractionStatus(
                scan.documentRemoved() ? "The scan has been removed from the case" : statusLabel(scan.status()));
            pcsCase.setPaperScanFailureReason(scan.failureReason());
            pcsCase.setPaperScanExtractedFields(toListValues(scan.fields()));
        });
    }

    private static String statusLabel(PaperScanStatus status) {
        return switch (status) {
            case AWAITING_EXTRACTION, EXTRACTION_SUBMITTED -> "Reading the scan";
            case EXTRACTED -> "Read - awaiting review";
            case FAILED -> "Could not be read - enter the claim details by hand";
            case REVIEWED -> "Reviewed by a caseworker";
        };
    }

    private static List<ListValue<ScanExtractedField>> toListValues(List<ExtractedField> fields) {
        if (fields.isEmpty()) {
            return null;
        }
        return fields.stream()
            .map(field -> ListValue.<ScanExtractedField>builder()
                .id(field.field().getKey())
                .value(ScanExtractedField.builder()
                           .fieldName(field.field().getDisplayName())
                           .printedLabel(field.printedLabel())
                           .extractedText(field.text())
                           .confidence(field.confidence() == null ? null
                                           : String.format(Locale.UK, "%.0f%%", field.confidence() * 100))
                           .pageNumber(field.pageNumber())
                           .result(field.outcome().getLabel())
                           .build())
                .build())
            .toList();
    }
}
