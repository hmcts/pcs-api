package uk.gov.hmcts.reform.pcs.paperscan.client;

import lombok.Getter;

@Getter
public class DocumentIntelligenceException extends RuntimeException {

    private final boolean retryable;

    public DocumentIntelligenceException(String message, boolean retryable) {
        super(message);
        this.retryable = retryable;
    }

    public DocumentIntelligenceException(String message, boolean retryable, Throwable cause) {
        super(message, cause);
        this.retryable = retryable;
    }
}
