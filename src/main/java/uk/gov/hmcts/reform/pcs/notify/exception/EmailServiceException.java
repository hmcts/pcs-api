package uk.gov.hmcts.reform.pcs.notify.exception;

public class EmailServiceException extends RuntimeException {

    public EmailServiceException(String message) {
        super(message);
    }

}
