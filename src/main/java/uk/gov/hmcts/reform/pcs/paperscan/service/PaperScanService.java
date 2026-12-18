package uk.gov.hmcts.reform.pcs.paperscan.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;
import uk.gov.hmcts.reform.pcs.exception.CaseNotFoundException;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanEntity;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanFieldEntity;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;
import uk.gov.hmcts.reform.pcs.paperscan.repository.PaperScanRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PaperScanService {

    private final PcsCaseService pcsCaseService;
    private final PaperScanRepository paperScanRepository;
    private final DocumentRepository documentRepository;
    private final DocumentIdExtractor documentIdExtractor;
    private final Clock utcClock;

    /**
     * Creates the case for a scanned paper claim and stores the scan as one of its documents.
     */
    @Transactional
    public void createCaseWithScan(long caseReference, Document scan) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.createCaseFromPaperScan(caseReference);

        DocumentEntity documentEntity = DocumentEntity.builder()
            .url(scan.getUrl())
            .binaryUrl(scan.getBinaryUrl())
            .documentId(documentIdExtractor.extractDocumentId(scan.getUrl()))
            .fileName(scan.getFilename())
            .type(DocumentType.OTHER)
            .categoryId(CaseFileCategory.STATEMENTS_OF_CASE.getId())
            .build();
        pcsCaseEntity.addDocument(documentEntity);
        documentRepository.save(documentEntity);

        paperScanRepository.save(PaperScanEntity.builder()
                                     .pcsCase(pcsCaseEntity)
                                     .document(documentEntity)
                                     .status(PaperScanStatus.AWAITING_EXTRACTION)
                                     .build());
    }

    @Transactional(readOnly = true)
    public Optional<PaperScanSnapshot> findSnapshot(long caseReference) {
        return paperScanRepository.findByPcsCaseCaseReference(caseReference).map(this::toSnapshot);
    }

    @Transactional
    public void recordSubmitted(long caseReference, String operationLocation, String modelId) {
        PaperScanEntity scan = load(caseReference);
        if (scan.getStatus() == PaperScanStatus.REVIEWED) {
            return;
        }
        scan.setOperationLocation(operationLocation);
        scan.setSubmittedAt(Instant.now(utcClock));
        scan.setModelId(modelId);
        scan.setStatus(PaperScanStatus.EXTRACTION_SUBMITTED);
    }

    /**
     * Returns whether the fields were recorded, which they are not for a scan a caseworker has already reviewed.
     */
    @Transactional
    public boolean recordExtraction(long caseReference, List<ExtractedField> extractedFields,
                                    List<ScanPage> pages) {
        PaperScanEntity scan = load(caseReference);
        if (scan.getStatus() == PaperScanStatus.REVIEWED) {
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
     * Records why the scan could not be read, or why the case could not be moved on. What was read from the scan is
     * never discarded: a scan that was read keeps its fields and only gains the reason.
     */
    @Transactional
    public void recordFailure(long caseReference, String reason) {
        PaperScanEntity scan = load(caseReference);
        if (scan.getStatus() == PaperScanStatus.REVIEWED) {
            return;
        }
        if (scan.getStatus() == PaperScanStatus.EXTRACTED) {
            scan.setFailureReason(reason);
            return;
        }
        scan.replaceFields(List.of());
        scan.setFailureReason(reason);
        scan.setStatus(PaperScanStatus.FAILED);
        scan.setExtractedAt(Instant.now(utcClock));
    }

    /**
     * Removes the scan record of a case that is being deleted.
     */
    @Transactional
    public void deleteScan(long caseReference) {
        paperScanRepository.findByPcsCaseCaseReference(caseReference).ifPresent(paperScanRepository::delete);
    }

    /**
     * Takes the write lock on the scan for the rest of the transaction, so that what saves the reviewed claim and
     * what locates the property from the scan cannot overwrite each other.
     */
    @Transactional
    public PaperScanStatus lockForReview(long caseReference) {
        return paperScanRepository.findWithLockByPcsCaseCaseReference(caseReference)
            .orElseThrow(() -> new CaseNotFoundException(caseReference))
            .getStatus();
    }

    @Transactional
    public void markReviewed(long caseReference) {
        paperScanRepository.findWithLockByPcsCaseCaseReference(caseReference)
            .orElseThrow(() -> new CaseNotFoundException(caseReference))
            .setStatus(PaperScanStatus.REVIEWED);
    }

    private PaperScanEntity load(long caseReference) {
        return paperScanRepository.findByPcsCaseCaseReference(caseReference)
            .orElseThrow(() -> new CaseNotFoundException(caseReference));
    }

    /**
     * The scan on a case already loaded, which costs nothing for a case that has none.
     */
    public Optional<PaperScanSnapshot> snapshotOf(PcsCaseEntity pcsCaseEntity) {
        return pcsCaseEntity.getPaperScans().stream().findFirst().map(this::toSnapshot);
    }

    private PaperScanSnapshot toSnapshot(PaperScanEntity scan) {
        DocumentEntity document = scan.getDocument();
        List<ExtractedField> fields = scan.getFields().stream()
            .map(PaperScanService::toExtractedField)
            .flatMap(Optional::stream)
            .toList();
        return new PaperScanSnapshot(scan.getStatus(), scan.getOperationLocation(), scan.getFailureReason(),
                                     document == null ? null : document.getDocumentId(),
                                     document == null ? null : document.getUrl(),
                                     document == null ? null : document.getBinaryUrl(),
                                     document == null ? null : document.getFileName(),
                                     document == null ? null : document.getCategoryId(), fields,
                                     scan.getSubmittedAt(),
                                     scan.getPages() == null ? List.of() : scan.getPages());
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
