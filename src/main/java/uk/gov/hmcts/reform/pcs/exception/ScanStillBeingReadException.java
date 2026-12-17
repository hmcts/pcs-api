package uk.gov.hmcts.reform.pcs.exception;

public class ScanStillBeingReadException extends RuntimeException {

    public static final String MESSAGE = "The scan is still being read. Try again in a minute.";

    public ScanStillBeingReadException() {
        super(MESSAGE);
    }
}
