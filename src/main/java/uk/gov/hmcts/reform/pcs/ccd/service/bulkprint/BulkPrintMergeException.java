package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import lombok.Getter;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.FailureReason;

/**
 * Thrown when a pack cannot be built into a print-ready letter. {@link #getReason()} says why, and whether retrying
 * can succeed without intervention.
 */
@Getter
public class BulkPrintMergeException extends RuntimeException {

    private final FailureReason reason;

    public BulkPrintMergeException(String message, Throwable cause) {
        this(FailureReason.MERGE_FAILED, message, cause);
    }

    public BulkPrintMergeException(FailureReason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }
}
