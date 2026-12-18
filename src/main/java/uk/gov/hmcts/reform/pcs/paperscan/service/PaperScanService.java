package uk.gov.hmcts.reform.pcs.paperscan.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.exception.ScanNotFoundException;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanEntity;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanFieldEntity;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;
import uk.gov.hmcts.reform.pcs.paperscan.repository.PaperScanRepository;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest;
import uk.gov.hmcts.reform.pcs.paperscan.task.ScanExtractionScheduler;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The scans of paper claims. A scan belongs to the caseworker who uploaded it and has no case until the claim made
 * from it is submitted.
 */
@Service
@RequiredArgsConstructor
public class PaperScanService {

    private final PaperScanRepository paperScanRepository;
    private final ScanExtractionScheduler extractionScheduler;
    private final Clock utcClock;

    /**
     * Stores a scan that has been uploaded to CDAM and schedules its reading, in one transaction so that a scan is
     * never left waiting for a task that was not scheduled.
     */
    @Transactional
    public UUID create(String createdBy, String url, String binaryUrl, String fileName, String hashToken) {
        UUID documentId = DocumentEntity.dmStoreDocumentId(url)
            .orElseThrow(() -> new IllegalArgumentException("Not a document URL: " + url));
        UUID scanId = paperScanRepository.save(PaperScanEntity.builder()
            .createdBy(createdBy)
            .documentId(documentId)
            .documentUrl(url)
            .documentBinaryUrl(binaryUrl)
            .documentFileName(fileName)
            .documentHashToken(hashToken)
            .status(PaperScanStatus.AWAITING_EXTRACTION)
            .createdAt(Instant.now(utcClock))
            .build()).getId();
        extractionScheduler.schedule(scanId);
        return scanId;
    }

    /**
     * The scan already made for a document, so that a document is never read or made into a case twice.
     */
    @Transactional(readOnly = true)
    public Optional<PaperScanSnapshot> findForDocument(UUID documentId) {
        return paperScanRepository.findByDocumentId(documentId).map(PaperScanService::toSnapshot);
    }

    @Transactional(readOnly = true)
    public Optional<PaperScanSnapshot> find(UUID scanId) {
        return paperScanRepository.findById(scanId).map(PaperScanService::toSnapshot);
    }

    @Transactional(readOnly = true)
    public Optional<PaperScanSnapshot> findOwnedBy(UUID scanId, String createdBy) {
        return find(scanId).filter(scan -> scan.createdBy().equals(createdBy));
    }

    /**
     * The scan on a case already loaded, which costs nothing for a case that has none.
     */
    public Optional<PaperScanSnapshot> snapshotOf(PcsCaseEntity pcsCaseEntity) {
        return pcsCaseEntity.getPaperScans().stream().findFirst().map(PaperScanService::toSnapshot);
    }

    @Transactional
    public void recordSubmitted(UUID scanId, String operationLocation, String modelId) {
        PaperScanEntity scan = load(scanId);
        scan.setOperationLocation(operationLocation);
        scan.setSubmittedAt(Instant.now(utcClock));
        scan.setModelId(modelId);
        scan.setStatus(PaperScanStatus.EXTRACTION_SUBMITTED);
    }

    /**
     * Records what was read, unless the scan has moved on since.
     *
     * @return whether the fields were recorded
     */
    @Transactional
    public boolean recordExtraction(UUID scanId, List<ExtractedField> extractedFields, List<ScanPage> pages) {
        PaperScanEntity scan = load(scanId);
        if (scan.getStatus().isExtractionFinished()) {
            return false;
        }
        scan.replaceFields(extractedFields.stream().map(PaperScanService::toEntity).toList());
        scan.setPages(pages);
        scan.setFailureReason(null);
        scan.setStatus(PaperScanStatus.EXTRACTED);
        scan.setExtractedAt(Instant.now(utcClock));
        return true;
    }

    /**
     * Records why the scan could not be read. What was read from a scan that was read is never discarded.
     */
    @Transactional
    public void recordFailure(UUID scanId, String reason) {
        PaperScanEntity scan = load(scanId);
        if (scan.getStatus().isExtractionFinished()) {
            return;
        }
        scan.replaceFields(List.of());
        scan.setFailureReason(reason);
        scan.setStatus(PaperScanStatus.FAILED);
        scan.setExtractedAt(Instant.now(utcClock));
    }

    public enum AnswersOutcome { SAVED, STILL_BEING_READ, ALREADY_CREATED, EXPIRED }

    /**
     * Saves the answers a caseworker confirmed, for the case to be made from, unless the scan is still being read or
     * already has a case, as it is under the lock.
     */
    @Transactional
    public AnswersOutcome saveAnswers(UUID scanId, PaperClaimReviewRequest answers) {
        PaperScanEntity scan = paperScanRepository.findWithLockById(scanId)
            .orElseThrow(() -> new ScanNotFoundException(scanId));
        if (scan.getStatus() == PaperScanStatus.CASE_CREATED) {
            return AnswersOutcome.ALREADY_CREATED;
        }
        if (scan.getStatus() == PaperScanStatus.EXPIRED) {
            return AnswersOutcome.EXPIRED;
        }
        if (!scan.getStatus().isExtractionFinished()) {
            return AnswersOutcome.STILL_BEING_READ;
        }
        scan.setAnswers(answers);
        scan.setStatus(PaperScanStatus.ANSWERS_SAVED);
        return AnswersOutcome.SAVED;
    }

    /**
     * Takes the write lock on the scan for the rest of the transaction, so that two submissions cannot both make a
     * case from it.
     */
    @Transactional
    public Optional<PaperScanSnapshot> lockForCaseCreation(UUID scanId) {
        return paperScanRepository.findWithLockById(scanId).map(PaperScanService::toSnapshot);
    }

    @Transactional
    public void markCaseCreated(UUID scanId, PcsCaseEntity pcsCase) {
        PaperScanEntity scan = paperScanRepository.findWithLockById(scanId)
            .orElseThrow(() -> new ScanNotFoundException(scanId));
        scan.setPcsCase(pcsCase);
        pcsCase.getPaperScans().add(scan);
        scan.setStatus(PaperScanStatus.CASE_CREATED);
        scan.setDocumentHashToken(null);
    }

    /**
     * Marks a scan whose document CDAM no longer holds, so that the review says so.
     */
    @Transactional
    public void markExpired(UUID scanId) {
        PaperScanEntity scan = paperScanRepository.findWithLockById(scanId)
            .orElseThrow(() -> new ScanNotFoundException(scanId));
        if (scan.getStatus() != PaperScanStatus.CASE_CREATED) {
            scan.setStatus(PaperScanStatus.EXPIRED);
        }
    }

    /**
     * Deletes the scans older than the given age that never became a case. Their CDAM documents expire unattached.
     */
    @Transactional
    public int deleteUnusedOlderThan(Duration age) {
        return paperScanRepository.deleteUnusedCreatedBefore(Instant.now(utcClock).minus(age));
    }

    private PaperScanEntity load(UUID scanId) {
        return paperScanRepository.findById(scanId).orElseThrow(() -> new ScanNotFoundException(scanId));
    }

    private static PaperScanSnapshot toSnapshot(PaperScanEntity scan) {
        List<ExtractedField> fields = scan.getFields().stream()
            .map(PaperScanService::toExtractedField)
            .flatMap(Optional::stream)
            .toList();
        return new PaperScanSnapshot(scan.getId(), scan.getCreatedBy(), scan.getStatus(), scan.getOperationLocation(),
                                     scan.getFailureReason(),
                                     scan.getPcsCase() == null ? null : scan.getPcsCase().getCaseReference(),
                                     scan.getDocumentUrl(), scan.getDocumentBinaryUrl(), scan.getDocumentFileName(),
                                     scan.getDocumentHashToken(), fields, scan.getSubmittedAt(),
                                     scan.getPages() == null ? List.of() : scan.getPages(), scan.getAnswers());
    }

    private static PaperScanFieldEntity toEntity(ExtractedField field) {
        return PaperScanFieldEntity.builder()
            .fieldKey(field.field().getKey())
            .printedLabel(field.printedLabel())
            .extractedText(field.text())
            .confidence(field.confidence())
            .pageNumber(field.pageNumber())
            .outcome(field.outcome())
            .regions(field.regions())
            .build();
    }

    private static Optional<ExtractedField> toExtractedField(PaperScanFieldEntity entity) {
        try {
            return Optional.of(new ExtractedField(ScanField.fromKey(entity.getFieldKey()), entity.getPrintedLabel(),
                                                  entity.getExtractedText(), entity.getConfidence(),
                                                  entity.getPageNumber(), entity.getOutcome(),
                                                  entity.getRegions() == null ? List.of() : entity.getRegions()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
