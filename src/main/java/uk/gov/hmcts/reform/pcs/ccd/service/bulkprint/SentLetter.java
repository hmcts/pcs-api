package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;

import java.util.List;
import java.util.UUID;

/**
 * A letter Send Letter accepted, with the name and address lines it was sent to, any evidence the pack was
 * sent without and, when they were kept, the letter's contents.
 */
public record SentLetter(UUID letterId, String recipientName, List<String> recipientAddress,
                         List<DocumentEntity> leftOut, LetterContents contents) {

    public SentLetter(UUID letterId, String recipientName, List<String> recipientAddress) {
        this(letterId, recipientName, recipientAddress, List.of(), null);
    }

    public SentLetter(UUID letterId, String recipientName, List<String> recipientAddress,
                      List<DocumentEntity> leftOut) {
        this(letterId, recipientName, recipientAddress, leftOut, null);
    }
}
