package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import java.util.UUID;

/**
 * A posted letter's evidence as it was printed, as stored in CDAM before the letter was posted.
 */
public record PostedEvidence(UUID documentId, String url, String binaryUrl, String fileName, long size) {
}
