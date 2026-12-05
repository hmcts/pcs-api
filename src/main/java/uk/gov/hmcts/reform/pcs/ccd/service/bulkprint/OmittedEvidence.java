package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;

/**
 * A document of supporting evidence that was not posted with its claim pack, and why. The pack itself was posted.
 *
 * @param detail what went wrong, for the log and the activity row; never shown to parties
 */
public record OmittedEvidence(DocumentEntity document, Reason reason, String detail) {

    /** Why a document of evidence was left out of its pack. */
    public enum Reason {
        /** Larger as uploaded than the limit for posting; never downloaded. */
        FILE_TOO_LARGE("too large to post"),
        /** Print-ready, it would take the letter over its size limit. */
        LETTER_TOO_LARGE("too large to fit in the letter"),
        /** A type that cannot be printed (audio, video), corrupt, or password protected. */
        NOT_PRINTABLE("cannot be printed"),
        /** No longer in the document store. */
        NOT_FOUND("not found");

        private final String label;

        Reason(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }
}
