package uk.gov.hmcts.reform.pcs.paperscan.service;

import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PaperScanSnapshot(
    PaperScanStatus status,
    String operationLocation,
    String failureReason,
    UUID documentId,
    String documentUrl,
    String documentBinaryUrl,
    String documentFileName,
    String documentCategoryId,
    List<ExtractedField> fields,
    Instant submittedAt,
    List<ScanPage> pages) {

    public boolean documentRemoved() {
        return documentId == null;
    }

    public Document toDocument() {
        if (documentRemoved()) {
            return null;
        }
        return Document.builder()
            .url(documentUrl)
            .binaryUrl(documentBinaryUrl)
            .filename(documentFileName)
            .categoryId(documentCategoryId)
            .build();
    }
}
