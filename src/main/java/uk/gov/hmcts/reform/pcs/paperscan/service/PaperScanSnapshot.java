package uk.gov.hmcts.reform.pcs.paperscan.service;

import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;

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
    List<ExtractedField> fields) {

    public Document toDocument() {
        return Document.builder()
            .url(documentUrl)
            .binaryUrl(documentBinaryUrl)
            .filename(documentFileName)
            .build();
    }
}
