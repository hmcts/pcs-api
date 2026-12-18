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
import uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaperScanViewTest {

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
        underTest.setCaseFields(pcsCase, new PcsCaseEntity());

        // Then
        assertThat(pcsCase.getPaperScanId()).isNull();
        assertThat(pcsCase.getPaperScanExtractedFields()).isNull();
    }

    @Test
    void shouldShowEachExtractedValueWithItsConfidencePageAndResultInTheOrderOfTheForm() {
        // Given
        when(paperScanService.snapshotOf(any(PcsCaseEntity.class))).thenReturn(Optional.of(
            PaperScanFixtures.snapshot(PaperScanStatus.CASE_CREATED).fields(List.of(
                ExtractedField.missing(ScanField.TOTAL_ARREARS, null, null),
                new ExtractedField(ScanField.TENANCY_START_DATE, "Tenancy began on", "1 March 2019", 0.712, 2,
                                   FieldOutcome.LOW_CONFIDENCE))).build()));
        PCSCase pcsCase = PCSCase.builder().build();

        // When
        underTest.setCaseFields(pcsCase, new PcsCaseEntity());

        // Then
        assertThat(pcsCase.getPaperScanId()).isEqualTo(PaperScanFixtures.SCAN_ID.toString());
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
    void shouldShowNoFieldsForAScanThatCouldNotBeRead() {
        // Given
        when(paperScanService.snapshotOf(any(PcsCaseEntity.class))).thenReturn(Optional.of(
            PaperScanFixtures.snapshot(PaperScanStatus.CASE_CREATED).failureReason("HTTP 403").build()));
        PCSCase pcsCase = PCSCase.builder().build();

        // When
        underTest.setCaseFields(pcsCase, new PcsCaseEntity());

        // Then
        assertThat(pcsCase.getPaperScanId()).isNotNull();
        assertThat(pcsCase.getPaperScanExtractedFields()).isNull();
    }
}
