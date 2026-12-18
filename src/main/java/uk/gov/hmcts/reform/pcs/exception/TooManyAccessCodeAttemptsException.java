package uk.gov.hmcts.reform.pcs.exception;

import lombok.Getter;

@Getter
public class TooManyAccessCodeAttemptsException extends RuntimeException {

    private final long retryAfterSeconds;

    public TooManyAccessCodeAttemptsException(long retryAfterSeconds) {
        super("Too many access code attempts");
        this.retryAfterSeconds = retryAfterSeconds;
    }
}
