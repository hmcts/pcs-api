package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;


import java.util.List;
import java.util.UUID;

/**
 * A letter Send Letter accepted, with the name and address lines it was sent to.
 */
public record SentLetter(UUID letterId, String recipientName, List<String> recipientAddress) {
}
