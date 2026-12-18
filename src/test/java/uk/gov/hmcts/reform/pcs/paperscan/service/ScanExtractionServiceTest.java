package uk.gov.hmcts.reform.pcs.paperscan.service;

import feign.FeignException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterDocumentFetcher;
import uk.gov.hmcts.reform.pcs.exception.ScanNotFoundException;
import uk.gov.hmcts.reform.pcs.paperscan.client.AnalysisOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceClient;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceException;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceProperties;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.Form;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanFieldMapper;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanExtractionService.Progress;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.DOCUMENT_ID;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.SCAN_ID;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.snapshot;

@ExtendWith(MockitoExtension.class)
class ScanExtractionServiceTest {

    private static final String OPERATION_LOCATION = "http://document-intelligence/analyzeResults/1";
    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");
    private static final Duration POLL_TIMEOUT = Duration.ofMinutes(5);

    @Mock
    private PaperScanService paperScanService;
    @Mock
    private LetterDocumentFetcher documentFetcher;
    @Mock
    private DocumentIntelligenceClient client;
    @Mock
    private ScanFieldMapper mapper;

    private ScanExtractionService underTest;

    @BeforeEach
    void setUp() {
        DocumentIntelligenceProperties properties = new DocumentIntelligenceProperties();
        properties.setModelId("prebuilt-layout");
        underTest = new ScanExtractionService(paperScanService, documentFetcher, client, properties, mapper,
                                              Clock.fixed(NOW, ZoneOffset.UTC), POLL_TIMEOUT);
    }

    @Test
    void shouldSendTheScanAndRecordTheOperationOnTheFirstStep() {
        // Given
        when(paperScanService.find(SCAN_ID)).thenReturn(Optional.of(
            snapshot(PaperScanStatus.AWAITING_EXTRACTION).operationLocation(null).build()));
        byte[] content = {1, 2, 3};
        when(documentFetcher.fetchBytes(DOCUMENT_ID)).thenReturn(content);
        when(client.startAnalysis(content)).thenReturn(OPERATION_LOCATION);

        // When
        Progress progress = underTest.advance(SCAN_ID);

        // Then
        assertThat(progress).isEqualTo(Progress.POLL_AGAIN);
        verify(paperScanService).recordSubmitted(SCAN_ID, OPERATION_LOCATION, "prebuilt-layout");
    }

    @Test
    void shouldPollAgainWhileTheAnalysisIsRunning() {
        // Given
        when(paperScanService.find(SCAN_ID)).thenReturn(Optional.of(
            snapshot(PaperScanStatus.EXTRACTION_SUBMITTED).build()));
        when(client.getResult(OPERATION_LOCATION)).thenReturn(AnalysisOutcome.running());

        // When / Then
        assertThat(underTest.advance(SCAN_ID)).isEqualTo(Progress.POLL_AGAIN);
    }

    @Test
    void shouldRecordTheExtractedFieldsAndPagesWhenTheAnalysisSucceeds() {
        // Given
        AnalyzeResult result = new AnalyzeResult("prebuilt-layout", List.of(), List.of(), List.of());
        List<ExtractedField> fields = List.of(
            new ExtractedField(ScanField.CLAIMANT_NAME, "Claimant name", "Acme", 0.95, 1, FieldOutcome.EXTRACTED),
            ExtractedField.missing(ScanField.TOTAL_ARREARS, null, null));
        List<ScanPage> pages = List.of(new ScanPage(1, Form.N5, 8.2639, 11.6944, "inch"));
        when(paperScanService.find(SCAN_ID)).thenReturn(Optional.of(
            snapshot(PaperScanStatus.EXTRACTION_SUBMITTED).build()));
        when(client.getResult(OPERATION_LOCATION)).thenReturn(AnalysisOutcome.succeeded(result));
        when(mapper.map(result)).thenReturn(fields);
        when(mapper.pages(result)).thenReturn(pages);

        // When
        Progress progress = underTest.advance(SCAN_ID);

        // Then
        assertThat(progress).isEqualTo(Progress.COMPLETE);
        verify(paperScanService).recordExtraction(SCAN_ID, fields, pages);
    }

    @Test
    void shouldRecordTheFailureWhenTheAnalysisFails() {
        // Given
        when(paperScanService.find(SCAN_ID)).thenReturn(Optional.of(
            snapshot(PaperScanStatus.EXTRACTION_SUBMITTED).build()));
        when(client.getResult(OPERATION_LOCATION)).thenReturn(AnalysisOutcome.failed("InvalidContent: corrupt"));

        // When
        Progress progress = underTest.advance(SCAN_ID);

        // Then
        assertThat(progress).isEqualTo(Progress.COMPLETE);
        verify(paperScanService).recordFailure(SCAN_ID, "InvalidContent: corrupt");
    }

    @Test
    void shouldKeepPollingWhileTheAnalysisIsWithinItsTimeout() {
        // Given
        when(paperScanService.find(SCAN_ID)).thenReturn(Optional.of(snapshot(PaperScanStatus.EXTRACTION_SUBMITTED)
            .submittedAt(NOW.minus(POLL_TIMEOUT).plusSeconds(1)).build()));
        when(client.getResult(OPERATION_LOCATION)).thenReturn(AnalysisOutcome.running());

        // When / Then
        assertThat(underTest.advance(SCAN_ID)).isEqualTo(Progress.POLL_AGAIN);
    }

    @Test
    void shouldGiveUpWhenTheAnalysisIsStillRunningFiveMinutesAfterItWasSubmitted() {
        // Given
        when(paperScanService.find(SCAN_ID)).thenReturn(Optional.of(snapshot(PaperScanStatus.EXTRACTION_SUBMITTED)
            .submittedAt(NOW.minus(POLL_TIMEOUT)).build()));
        when(client.getResult(OPERATION_LOCATION)).thenReturn(AnalysisOutcome.running());

        // When
        Progress progress = underTest.advance(SCAN_ID);

        // Then
        assertThat(progress).isEqualTo(Progress.COMPLETE);
        verify(paperScanService).recordFailure(eq(SCAN_ID), anyString());
    }

    @Test
    void shouldDoNothingWhenTheExtractionIsAlreadyRecorded() {
        // Given
        when(paperScanService.find(SCAN_ID)).thenReturn(Optional.of(snapshot(PaperScanStatus.FAILED).build()));

        // When
        Progress progress = underTest.advance(SCAN_ID);

        // Then
        assertThat(progress).isEqualTo(Progress.COMPLETE);
        verify(client, never()).getResult(any());
        verify(paperScanService, never()).recordFailure(any(), anyString());
    }

    @Test
    void shouldLetADocumentIntelligenceErrorPropagateSoTheTaskIsRetried() {
        // Given
        when(paperScanService.find(SCAN_ID)).thenReturn(Optional.of(
            snapshot(PaperScanStatus.EXTRACTION_SUBMITTED).build()));
        when(client.getResult(OPERATION_LOCATION)).thenThrow(new DocumentIntelligenceException("HTTP 503", true));

        // When / Then
        assertThatThrownBy(() -> underTest.advance(SCAN_ID)).isInstanceOf(DocumentIntelligenceException.class);
    }

    @Test
    void shouldFailBeforeDownloadingTheScanWhenDocumentIntelligenceIsNotConfigured() {
        // Given
        when(paperScanService.find(SCAN_ID)).thenReturn(Optional.of(
            snapshot(PaperScanStatus.AWAITING_EXTRACTION).operationLocation(null).build()));
        doThrow(new DocumentIntelligenceException("Document Intelligence is not configured in this environment", false))
            .when(client).requireConfigured();

        // When / Then
        assertThatThrownBy(() -> underTest.advance(SCAN_ID))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> assertThat(e.isRetryable()).isFalse());
        verifyNoInteractions(documentFetcher);
    }

    @Test
    void shouldFailPermanentlyWhenCdamHasExpiredTheUpload() {
        // Given
        when(paperScanService.find(SCAN_ID)).thenReturn(Optional.of(
            snapshot(PaperScanStatus.AWAITING_EXTRACTION).operationLocation(null).build()));
        when(documentFetcher.fetchBytes(DOCUMENT_ID)).thenThrow(mock(FeignException.NotFound.class));

        // When / Then
        assertThatThrownBy(() -> underTest.advance(SCAN_ID))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> {
                assertThat(e.isRetryable()).isFalse();
                assertThat(e.getMessage()).isEqualTo("The scan has expired or could not be found. Upload it again.");
            });
    }

    @Test
    void shouldFailPermanentlyWhenCdamRefusesTheDownload() {
        // Given
        when(paperScanService.find(SCAN_ID)).thenReturn(Optional.of(
            snapshot(PaperScanStatus.AWAITING_EXTRACTION).operationLocation(null).build()));
        when(documentFetcher.fetchBytes(DOCUMENT_ID)).thenThrow(mock(FeignException.Forbidden.class));

        // When / Then
        assertThatThrownBy(() -> underTest.advance(SCAN_ID))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> assertThat(e.isRetryable()).isFalse());
    }

    @Test
    void shouldFailWhenTheScanDoesNotExist() {
        // Given
        when(paperScanService.find(SCAN_ID)).thenReturn(Optional.empty());

        // When / Then
        assertThatThrownBy(() -> underTest.advance(SCAN_ID)).isInstanceOf(ScanNotFoundException.class);
    }

    @Test
    void shouldSayWhetherTheExtractionIsFinished() {
        // Given
        when(paperScanService.find(SCAN_ID))
            .thenReturn(Optional.of(snapshot(PaperScanStatus.ANSWERS_SAVED).build()))
            .thenReturn(Optional.of(snapshot(PaperScanStatus.EXTRACTION_SUBMITTED).build()));

        // When / Then
        assertThat(underTest.extractionFinished(SCAN_ID)).isTrue();
        assertThat(underTest.extractionFinished(SCAN_ID)).isFalse();
    }
}
