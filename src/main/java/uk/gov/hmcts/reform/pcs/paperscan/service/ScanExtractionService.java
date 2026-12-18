package uk.gov.hmcts.reform.pcs.paperscan.service;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterDocumentFetcher;
import uk.gov.hmcts.reform.pcs.exception.ScanNotFoundException;
import uk.gov.hmcts.reform.pcs.paperscan.client.AnalysisOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceClient;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceException;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceProperties;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanFieldMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Reads a scanned paper claim in steps, so that waiting for Document Intelligence never holds a scheduler thread:
 * the first step sends the scan, each later step polls once. A step that finishes the extraction, successfully or
 * not, records it on the scan, where the caseworker's review picks up whatever was read.
 */
@Slf4j
@Service
public class ScanExtractionService {

    public static final String SCAN_EXPIRED = "The scan has expired or could not be found. Upload it again.";

    public enum Progress { POLL_AGAIN, COMPLETE }

    private final PaperScanService paperScanService;
    private final LetterDocumentFetcher documentFetcher;
    private final DocumentIntelligenceClient client;
    private final DocumentIntelligenceProperties properties;
    private final ScanFieldMapper mapper;
    private final Duration pollTimeout;
    private final Clock utcClock;

    public ScanExtractionService(PaperScanService paperScanService,
                                 LetterDocumentFetcher documentFetcher,
                                 DocumentIntelligenceClient client,
                                 DocumentIntelligenceProperties properties,
                                 ScanFieldMapper mapper,
                                 Clock utcClock,
                                 @Value("${document-intelligence.extraction.poll-timeout}") Duration pollTimeout) {
        this.paperScanService = paperScanService;
        this.documentFetcher = documentFetcher;
        this.client = client;
        this.properties = properties;
        this.mapper = mapper;
        this.utcClock = utcClock;
        this.pollTimeout = pollTimeout;
    }

    public Progress advance(UUID scanId) {
        PaperScanSnapshot scan = paperScanService.find(scanId)
            .orElseThrow(() -> new ScanNotFoundException(scanId));

        if (scan.status().isExtractionFinished()) {
            return Progress.COMPLETE;
        }

        if (scan.operationLocation() == null) {
            startAnalysis(scanId, scan);
            return Progress.POLL_AGAIN;
        }

        AnalysisOutcome outcome = client.getResult(scan.operationLocation());
        switch (outcome.state()) {
            case SUCCEEDED -> {
                paperScanService.recordExtraction(scanId, mapper.map(outcome.result()), mapper.pages(outcome.result()));
                return Progress.COMPLETE;
            }
            case FAILED -> {
                completeWithFailure(scanId, outcome.failureReason());
                return Progress.COMPLETE;
            }
            default -> {
                if (pollTimedOut(scan)) {
                    completeWithFailure(scanId, "Document Intelligence did not finish reading the scan in time");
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
     * Whether the scan is already read or failed, which is what a task that lost a race finds on looking again.
     */
    public boolean extractionFinished(UUID scanId) {
        return paperScanService.find(scanId)
            .map(scan -> scan.status().isExtractionFinished())
            .orElse(true);
    }

    public void completeWithFailure(UUID scanId, String reason) {
        log.warn("Reading paper scan {} failed: {}", scanId, reason);
        paperScanService.recordFailure(scanId, reason);
    }

    private byte[] download(PaperScanSnapshot scan) {
        try {
            return documentFetcher.fetchBytes(scan.documentId());
        } catch (FeignException.NotFound | FeignException.Forbidden e) {
            throw new DocumentIntelligenceException(SCAN_EXPIRED, false, e);
        }
    }

    private void startAnalysis(UUID scanId, PaperScanSnapshot scan) {
        client.requireConfigured();
        byte[] content = download(scan);
        String operationLocation = client.startAnalysis(content);
        paperScanService.recordSubmitted(scanId, operationLocation, properties.getModelId());
    }
}
