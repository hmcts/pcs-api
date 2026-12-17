package uk.gov.hmcts.reform.pcs.paperscan.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterDocumentFetcher;
import uk.gov.hmcts.reform.pcs.exception.CaseNotFoundException;
import uk.gov.hmcts.reform.pcs.paperscan.client.AnalysisOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceClient;
import uk.gov.hmcts.reform.pcs.paperscan.client.DocumentIntelligenceProperties;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanFieldMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.scanExtractionCompleted;

/**
 * Reads a scanned paper claim in steps, so that waiting for Document Intelligence never holds a scheduler thread:
 * the first step sends the scan, each later step polls once. A step that finishes the extraction, successfully or
 * not, moves the case to review, where the caseworker can carry on whatever was read.
 */
@Slf4j
@Service
public class ScanExtractionService {

    public static final String EVENT_NAME = "Scan extraction completed";

    public enum Progress { POLL_AGAIN, COMPLETE }

    private final PaperScanService paperScanService;
    private final LetterDocumentFetcher documentFetcher;
    private final DocumentIntelligenceClient client;
    private final DocumentIntelligenceProperties properties;
    private final ScanFieldMapper mapper;
    private final ScanPropertyLocationService propertyLocationService;
    private final SystemEventExecutor systemEventExecutor;
    private final Duration pollTimeout;
    private final Clock utcClock;

    public ScanExtractionService(PaperScanService paperScanService,
                                 LetterDocumentFetcher documentFetcher,
                                 DocumentIntelligenceClient client,
                                 DocumentIntelligenceProperties properties,
                                 ScanFieldMapper mapper,
                                 ScanPropertyLocationService propertyLocationService,
                                 SystemEventExecutor systemEventExecutor,
                                 Clock utcClock,
                                 @Value("${document-intelligence.extraction.poll-timeout}") Duration pollTimeout) {
        this.paperScanService = paperScanService;
        this.documentFetcher = documentFetcher;
        this.client = client;
        this.properties = properties;
        this.mapper = mapper;
        this.propertyLocationService = propertyLocationService;
        this.systemEventExecutor = systemEventExecutor;
        this.utcClock = utcClock;
        this.pollTimeout = pollTimeout;
    }

    public Progress advance(long caseReference) {
        PaperScanSnapshot scan = paperScanService.findSnapshot(caseReference)
            .orElseThrow(() -> new CaseNotFoundException(caseReference));

        if (scan.status().isExtractionFinished()) {
            moveToReview(caseReference, EVENT_NAME);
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
                completeWithFields(caseReference, mapper.map(outcome.result()));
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
        moveToReview(caseReference, "Scan could not be read: " + reason);
    }

    private void startAnalysis(long caseReference, PaperScanSnapshot scan) {
        client.requireConfigured();
        byte[] content = documentFetcher.fetchBytes(scan.documentId());
        String operationLocation = client.startAnalysis(content);
        paperScanService.recordSubmitted(caseReference, operationLocation, properties.getModelId());
    }

    private void completeWithFields(long caseReference, List<ExtractedField> fields) {
        long needsAttention = fields.stream()
            .filter(field -> field.outcome() != FieldOutcome.EXTRACTED)
            .count();
        String summary = "Read %d of %d fields, %d to check".formatted(
            fields.stream().filter(field -> field.outcome().hasUsableValue()).count(), fields.size(), needsAttention);
        if (!paperScanService.recordExtraction(caseReference, fields)) {
            return;
        }
        locateProperty(caseReference, fields);
        moveToReview(caseReference, summary);
    }

    private void locateProperty(long caseReference, List<ExtractedField> fields) {
        try {
            propertyLocationService.locate(caseReference, fields);
        } catch (RuntimeException e) {
            log.warn("Could not give case {} the property location read from its scan", caseReference, e);
        }
    }

    private boolean alreadyReviewed(long caseReference) {
        return paperScanService.findSnapshot(caseReference)
            .map(scan -> scan.status() == PaperScanStatus.REVIEWED)
            .orElse(false);
    }

    private void moveToReview(long caseReference, String summary) {
        if (alreadyReviewed(caseReference)) {
            log.info("Case {} was reviewed before its scan extraction finished, so it is not moved on", caseReference);
            return;
        }
        systemEventExecutor.execute(caseReference, UUID.randomUUID(), context -> {
            if (!State.AWAITING_SCAN_EXTRACTION.name().equals(context.currentState())) {
                return null;
            }
            return SystemEventResult.withStateTransition(scanExtractionCompleted.name(), EVENT_NAME, summary,
                                                         State.AWAITING_SCAN_REVIEW);
        });
    }
}
