package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.paperscan.ScanExtractedField;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Sets what was read from the scan a case was made from on the case, for the "Extracted from scan" tab.
 */
@Component
@RequiredArgsConstructor
public class PaperScanView {

    private final PaperScanService paperScanService;

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        paperScanService.snapshotOf(pcsCaseEntity).ifPresent(scan -> {
            pcsCase.setPaperScanId(scan.id().toString());
            pcsCase.setPaperScanExtractedFields(toListValues(scan.fields()));
        });
    }

    private static List<ListValue<ScanExtractedField>> toListValues(List<ExtractedField> fields) {
        if (fields.isEmpty()) {
            return null;
        }
        return fields.stream()
            .sorted(Comparator.comparing(field -> field.field().ordinal()))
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
