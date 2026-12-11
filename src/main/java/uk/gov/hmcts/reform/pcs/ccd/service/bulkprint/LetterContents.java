package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import java.util.UUID;

/**
 * What a posted letter carried after its coversheet, covering letter and access code letters, as stored in CDAM
 * before the letter was posted.
 *
 * @param letterSha256 SHA-256 of the whole letter as posted, access code letters included
 * @param contentsSha256 SHA-256 of the stored contents
 */
public record LetterContents(UUID documentId, String url, String binaryUrl, String fileName, long size,
                             String letterSha256, String contentsSha256) {
}
