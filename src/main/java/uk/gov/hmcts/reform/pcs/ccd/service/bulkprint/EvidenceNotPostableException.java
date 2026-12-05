package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

/**
 * A claim pack's supporting evidence cannot be posted: too large, unreadable, a type that cannot be printed, or no
 * longer stored. The pack is held rather than posted without it, and recorded as a terminal failure for staff.
 */
public class EvidenceNotPostableException extends RuntimeException {

    public EvidenceNotPostableException(String message) {
        super(message);
    }

    public EvidenceNotPostableException(String message, Throwable cause) {
        super(message, cause);
    }
}
