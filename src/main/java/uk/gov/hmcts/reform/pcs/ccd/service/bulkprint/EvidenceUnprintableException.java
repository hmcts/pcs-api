package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

/**
 * Thrown when a claim pack's evidence cannot go in the printed letter: too big, over the page limit, or not
 * printable. The pack is held, not posted without its evidence, and the court prints and posts it instead.
 */
public class EvidenceUnprintableException extends RuntimeException {

    public EvidenceUnprintableException(String message) {
        super(message);
    }
}
