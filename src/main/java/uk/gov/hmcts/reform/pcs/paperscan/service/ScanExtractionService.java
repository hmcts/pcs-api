package uk.gov.hmcts.reform.pcs.paperscan.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterDocumentFetcher;
import uk.gov.hmcts.reform.pcs.exception.CaseNotFoundException;
import uk.gov.hmcts.reform.pcs.paperscan.client.AnalysisOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceClient;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceProperties;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanFieldMapper;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Reads a scanned paper claim in steps, so that waiting for Document Intelligence never holds a scheduler thread:
 * the first step sends the scan, each later step polls once. A step that finishes the extraction, successfully or
 * not, records it on the scan, where the caseworker's review picks up whatever was read.
 */
@Slf4j
@Service
public class ScanExtractionService {

    public enum Progress { POLL_AGAIN, COMPLETE }

    private final PaperScanService paperScanService;
    private final LetterDocumentFetcher documentFetcher;
    private final DocumentIntelligenceClient client;
    private final DocumentIntelligenceProperties properties;
    private final ScanFieldMapper mapper;
    private final ScanPropertyLocationService propertyLocationService;
    private final Duration pollTimeout;
    private final Clock utcClock;

    public ScanExtractionService(PaperScanService paperScanService,
                                 LetterDocumentFetcher documentFetcher,
                                 DocumentIntelligenceClient client,
                                 DocumentIntelligenceProperties properties,
                                 ScanFieldMapper mapper,
                                 ScanPropertyLocationService propertyLocationService,
                                 Clock utcClock,
                                 @Value("${document-intelligence.extraction.poll-timeout}") Duration pollTimeout) {
        this.paperScanService = paperScanService;
        this.documentFetcher = documentFetcher;
        this.client = client;
        this.properties = properties;
        this.mapper = mapper;
        this.propertyLocationService = propertyLocationService;
        this.utcClock = utcClock;
        this.pollTimeout = pollTimeout;
    }

    public Progress advance(long caseReference) {
        PaperScanSnapshot scan = paperScanService.findSnapshot(caseReference)
            .orElseThrow(() -> new CaseNotFoundException(caseReference));

        if (scan.status().isExtractionFinished()) {
            return Progress.COMPLETE;
        }

        if (scan.documentRemoved()) {
            completeWithFailure(caseReference, "The scan was removed from the case");
            return Progress.COMPLETE;
        }

        if (scan.operationLocation() == null) {
            startAnalysis(caseReference, scan);
            return Progress.POLL_AGAIN;
        }

        AnalysisOutcome outcome = client.getResult(scan.operationLocation());
        switch (outcome.state()) {
            case SUCCEEDED -> {
                completeWithFields(caseReference, mapper.map(outcome.result()), mapper.pages(outcome.result()));
                return Progress.COMPLETE;
            }
            case FAILED -> {
                completeWithFailure(caseReference, outcome.failureReason());
                return Progress.COMPLETE;
            }
            default -> {
                if (pollTimedOut(scan)) {
                    completeWithFailure(caseReference, "Document Intelligence did not finish reading the scan in time");
                    return Progress.COMPLETE;
                }
                return Progress.POLL_AGAIN;
            }
        }
    }

    private boolean pollTimedOut(PaperScanSnapshot scan) {
        return scan.submittedAt() != null
            && !Instant.now(utcClock).isBefore(scan.submittedAt().plus(pollTimeout));
    }

    /**
     * Whether the scan is already read, failed or reviewed, which is what a task that lost a race with a caseworker
     * finds on looking again.
     */
    public boolean extractionFinished(long caseReference) {
        return paperScanService.findSnapshot(caseReference)
            .map(scan -> scan.status().isExtractionFinished())
            .orElse(true);
    }

    public void completeWithFailure(long caseReference, String reason) {
        log.warn("Reading the scan for case {} failed: {}", caseReference, reason);
        paperScanService.recordFailure(caseReference, reason);
    }

    private void startAnalysis(long caseReference, PaperScanSnapshot scan) {
        client.requireConfigured();
        byte[] content = documentFetcher.fetchBytes(scan.documentId());
        String operationLocation = client.startAnalysis(content);
        paperScanService.recordSubmitted(caseReference, operationLocation, properties.getModelId());
    }

    private void completeWithFields(long caseReference, List<ExtractedField> fields, List<ScanPage> pages) {
        if (paperScanService.recordExtraction(caseReference, fields, pages)) {
            locateProperty(caseReference, fields);
        }
    }

    private void locateProperty(long caseReference, List<ExtractedField> fields) {
        try {
            propertyLocationService.locate(caseReference, fields);
        } catch (RuntimeException e) {
            log.warn("Could not give case {} the property location read from its scan", caseReference, e);
        }
    }
}
