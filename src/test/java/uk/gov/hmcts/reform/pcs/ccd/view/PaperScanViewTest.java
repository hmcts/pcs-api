package uk.gov.hmcts.reform.pcs.ccd.view;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.paperscan.ScanExtractedField;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaperScanViewTest {

    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private PaperScanService paperScanService;

    @InjectMocks
    private PaperScanView underTest;

    @Test
    void shouldLeaveACaseWithoutAScanUntouched() {
        // Given
        when(paperScanService.snapshotOf(any(PcsCaseEntity.class))).thenReturn(Optional.empty());
        PCSCase pcsCase = PCSCase.builder().build();

        // When
        underTest.setCaseFields(pcsCase, caseEntity());

        // Then
        assertThat(pcsCase.getPaperScanExtractionStatus()).isNull();
        assertThat(pcsCase.getPaperScanExtractedFields()).isNull();
    }

    @Test
    void shouldShowEachExtractedValueWithItsConfidencePageAndResult() {
        // Given
        when(paperScanService.snapshotOf(any(PcsCaseEntity.class))).thenReturn(Optional.of(snapshot(
            PaperScanStatus.EXTRACTED, null,
            new ExtractedField(ScanField.TENANCY_START_DATE, "Tenancy began on", "1 March 2019", 0.712, 2,
                               FieldOutcome.LOW_CONFIDENCE),
            ExtractedField.missing(ScanField.TOTAL_ARREARS, null, null))));
        PCSCase pcsCase = PCSCase.builder().build();

        // When
        underTest.setCaseFields(pcsCase, caseEntity());

        // Then
        assertThat(pcsCase.getPaperScanDocument().getFilename()).isEqualTo("scan.pdf");
        assertThat(pcsCase.getPaperScanExtractionStatus()).isEqualTo("Read - awaiting review");
        assertThat(pcsCase.getPaperScanExtractedFields()).extracting(ListValue::getValue)
            .containsExactly(
                ScanExtractedField.builder()
                    .fieldName("Tenancy start date")
                    .printedLabel("Tenancy began on")
                    .extractedText("1 March 2019")
                    .confidence("71%")
                    .pageNumber(2)
                    .result(FieldOutcome.LOW_CONFIDENCE.getLabel())
                    .build(),
                ScanExtractedField.builder()
                    .fieldName("Total arrears")
                    .result(FieldOutcome.MISSING.getLabel())
                    .build());
    }

    @Test
    void shouldShowWhyTheScanCouldNotBeRead() {
        // Given
        when(paperScanService.snapshotOf(any(PcsCaseEntity.class))).thenReturn(Optional.of(snapshot(
            PaperScanStatus.FAILED, "HTTP 403 (missing_role)")));
        PCSCase pcsCase = PCSCase.builder().build();

        // When
        underTest.setCaseFields(pcsCase, caseEntity());

        // Then
        assertThat(pcsCase.getPaperScanExtractionStatus()).contains("enter the claim details by hand");
        assertThat(pcsCase.getPaperScanFailureReason()).isEqualTo("HTTP 403 (missing_role)");
        assertThat(pcsCase.getPaperScanExtractedFields()).isNull();
    }

    @Test
    void shouldShowAScanWhoseDocumentWasRemovedAsRemoved() {
        // Given
        when(paperScanService.snapshotOf(any(PcsCaseEntity.class))).thenReturn(Optional.of(new PaperScanSnapshot(
            PaperScanStatus.EXTRACTED, null, null, null, null, null, null, null, List.of(), null, List.of())));
        PCSCase pcsCase = PCSCase.builder().build();

        // When
        underTest.setCaseFields(pcsCase, caseEntity());

        // Then
        assertThat(pcsCase.getPaperScanDocument()).isNull();
        assertThat(pcsCase.getPaperScanExtractionStatus()).isEqualTo("The scan has been removed from the case");
    }

    private static PcsCaseEntity caseEntity() {
        PcsCaseEntity entity = new PcsCaseEntity();
        entity.setCaseReference(CASE_REFERENCE);
        return entity;
    }

    private static PaperScanSnapshot snapshot(PaperScanStatus status, String failureReason,
                                              ExtractedField... fields) {
        return new PaperScanSnapshot(status, null, failureReason, UUID.randomUUID(), "http://dm/documents/1",
                                     "http://dm/documents/1/binary", "scan.pdf", "statementsOfCase", List.of(fields), null, List.of());
    }
}
