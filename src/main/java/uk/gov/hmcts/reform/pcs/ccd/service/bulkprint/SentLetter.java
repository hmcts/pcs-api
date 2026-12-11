package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;

import java.util.List;
import java.util.UUID;

/**
 * A letter Send Letter accepted, with the name and address lines it was sent to, and any evidence the pack was
 * sent without.
 */
public record SentLetter(UUID letterId, String recipientName, List<String> recipientAddress,
                         List<DocumentEntity> leftOut) {

    public SentLetter(UUID letterId, String recipientName, List<String> recipientAddress) {
        this(letterId, recipientName, recipientAddress, List.of());
    }
}
