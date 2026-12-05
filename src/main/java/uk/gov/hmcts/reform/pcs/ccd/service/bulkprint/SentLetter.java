package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import java.util.List;
import java.util.UUID;

/**
 * A letter Send Letter accepted, with the name and address lines it was sent to, and any supporting evidence that was
 * meant to go in it but was left out.
 */
public record SentLetter(UUID letterId, String recipientName, List<String> recipientAddress,
                         List<OmittedEvidence> omittedEvidence) {

    public SentLetter {
        omittedEvidence = omittedEvidence == null ? List.of() : List.copyOf(omittedEvidence);
    }

    public SentLetter(UUID letterId, String recipientName, List<String> recipientAddress) {
        this(letterId, recipientName, recipientAddress, List.of());
    }
}
