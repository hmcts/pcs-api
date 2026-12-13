package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import java.util.UUID;

/**
 * A posted letter's evidence as it was printed, as stored in CDAM before the letter was posted.
 *
 * @param letterSha256 SHA-256 of the whole letter as posted, access code letters included
 * @param evidenceSha256 SHA-256 of the stored evidence
 */
public record PostedEvidence(UUID documentId, String url, String binaryUrl, String fileName, long size,
                             String letterSha256, String evidenceSha256) {
}
