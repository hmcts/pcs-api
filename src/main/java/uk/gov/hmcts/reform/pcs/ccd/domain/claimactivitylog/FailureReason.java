package uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Why a generation or pack dispatch failed, persisted as a string inside {@code details} (Java-side enum
 * only — adding/removing values is a code-only change, no migration). {@code terminal} = retrying cannot
 * succeed without intervention (dead-letter); non-terminal failures are retried by the sweep/scheduler.
 */
@Getter
@RequiredArgsConstructor
public enum FailureReason {

    /** No case management location / court resolvable. Data-fixable, retried until fixed. */
    NO_COURT_LOCATION(false),
    /** Docmosis / doc-assembly render failed. */
    RENDER_FAILED(false),
    /** Storing the generated document (CDAM/dm-store) failed. */
    DOCUMENT_STORE_FAILED(false),
    /**
     * A pack document could not be fetched from CDAM at send time: it was not found, or the system user was refused.
     * Retried, as access can be granted or the document restored.
     */
    DOCUMENT_FETCH_FAILED(false),
    /** Building the print-ready letter failed for an unexpected reason (for example local disk trouble). */
    MERGE_FAILED(false),
    /** CDAM or Docmosis was temporarily unavailable while the letter was built. */
    CONVERSION_UNAVAILABLE(false),
    /**
     * A pack document cannot be converted to the print standard: its type is not supported, it is damaged or
     * password protected, or it is too large.
     */
    DOCUMENT_UNCONVERTIBLE(true),
    /** The print-ready letter is over the size limit, even in greyscale. */
    LETTER_TOO_LARGE(true),
    /** The letter needs a service that is not configured: Docmosis for office documents, or CDAM access. */
    CONVERSION_NOT_CONFIGURED(true),
    /** Send Letter service unavailable / rejected the letter. */
    SEND_LETTER_UNAVAILABLE(false),
    /** Recipient has no usable postal address — retrying cannot succeed. */
    MISSING_ADDRESS(true),
    UNKNOWN(false);

    private final boolean terminal;
}
