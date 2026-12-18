package uk.gov.hmcts.reform.pcs.paperscan.service;

import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PaperScanSnapshot(
    UUID id,
    String createdBy,
    PaperScanStatus status,
    String operationLocation,
    String failureReason,
    Long caseReference,
    String documentUrl,
    String documentBinaryUrl,
    String documentFileName,
    String documentHashToken,
    List<ExtractedField> fields,
    Instant submittedAt,
    List<ScanPage> pages,
    PaperClaimReviewRequest answers) {

    public UUID documentId() {
        return DocumentEntity.dmStoreDocumentId(documentUrl).orElse(null);
    }

    public Document toDocument() {
        return Document.builder()
            .url(documentUrl)
            .binaryUrl(documentBinaryUrl)
            .filename(documentFileName)
            .build();
    }
}
