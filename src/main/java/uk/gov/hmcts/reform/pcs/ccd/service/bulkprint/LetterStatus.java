package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Send Letter's status for a letter. Only {@code PostedLocally} is settled for good: Send Letter staff can mark
 * any other letter {@code Posted} (a failed one included) and a {@code Posted} one {@code PostedLocally}, so the
 * sync keeps checking every other status. Letters still awaiting an outcome are checked first. {@code SEND_FAILED} is
 * PCS's own: Send Letter has not accepted the letter yet, and the bulk print sweep will try again.
 */
public enum LetterStatus {
    CREATED("Created", true, false),
    UPLOADED("Uploaded", true, false),
    FAILED_TO_UPLOAD("FailedToUpload", true, false),
    POSTED("Posted", false, false),
    POSTED_LOCALLY("PostedLocally", false, false),
    ABORTED("Aborted", false, true),
    NOT_SENT("NotSent", false, true),
    NO_REPORT_ABORTED("NoReportAborted", false, true),
    SKIPPED("Skipped", false, true),
    SEND_FAILED(null, false, false);

    private final String sendLetterName;
    private final boolean awaitingOutcome;
    private final boolean failed;

    LetterStatus(String sendLetterName, boolean awaitingOutcome, boolean failed) {
        this.sendLetterName = sendLetterName;
        this.awaitingOutcome = awaitingOutcome;
        this.failed = failed;
    }

    public boolean isFailed() {
        return failed;
    }

    public static Optional<LetterStatus> fromSendLetter(String sendLetterName) {
        return Arrays.stream(values())
            .filter(status -> status.sendLetterName != null && status.sendLetterName.equals(sendLetterName))
            .findFirst();
    }

    public static List<LetterStatus> awaitingOutcome() {
        return Arrays.stream(values()).filter(status -> status.awaitingOutcome).toList();
    }

    public static List<LetterStatus> changeable() {
        return Arrays.stream(values()).filter(status -> status != POSTED_LOCALLY && status != SEND_FAILED).toList();
    }
}
