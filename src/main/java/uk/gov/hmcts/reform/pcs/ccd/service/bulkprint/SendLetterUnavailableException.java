package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

/**
 * Send Letter did not accept a letter, or did not confirm it was saved.
 */
public class SendLetterUnavailableException extends RuntimeException {

    public SendLetterUnavailableException(String message) {
        super(message);
    }

    public SendLetterUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
