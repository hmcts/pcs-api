package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocFailure;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocSource;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkit;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkitException;
import uk.gov.hmcts.ccd.sdk.doctoolkit.PdfPart;
import uk.gov.hmcts.ccd.sdk.doctoolkit.PdfRequest;
import uk.gov.hmcts.ccd.sdk.doctoolkit.PdfResult;
import uk.gov.hmcts.ccd.sdk.doctoolkit.PrintOptions;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.FailureReason;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.PrintReadyBlankForms.BlankForm;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Builds the single PDF a pack is posted as: the coversheet exactly as rendered, then each document converted to
 * the bulk print standard (PDF/X-1a pages, A4, images at most 300 dpi, nothing within 20 mm of an edge). Each part
 * is padded to an even page count, as Send Letter pads each document it merges, so every document starts on a new
 * sheet rather than on the back of the coversheet or the document before. Documents may be any type Possessions
 * accepts as evidence (Word, Excel, PowerPoint, images, text, PDF); office formats go through Docmosis.
 *
 * <p>Stored documents are streamed from CDAM to local disk and the letter is written to local disk, so a large
 * pack is not held in memory. The caller closes the result to delete it.
 *
 * <p>One even-page document is what Send Letter forwards to Xerox untouched; it re-saves anything else as PDF 1.6,
 * which would undo the print standard. Send Letter's duplicate check hashes each page's content stream, not the
 * file, so a letter built again from the same pack matches the first even though its file identifier and
 * timestamps differ; genuinely different packs to the same recipient differ in their pages.
 */
@Service
public class BulkPrintLetterAssembler {

    /**
     * Above the SDK's 20 MiB default: every page is rasterised, so a pack of several documents can pass 20 MiB
     * even when the uploads are small. Send Letter has no request size limit of its own.
     */
    static final long MAX_LETTER_BYTES = 50L * 1024 * 1024;

    /**
     * Below the SDK's 300 dpi default (Xerox accepts up to 300). Every page is stored as a lossless image, so 200 dpi
     * roughly halves the size of a pack with no visible loss of legibility, and keeps evidence-heavy packs under
     * {@link #MAX_LETTER_BYTES}.
     */
    static final int LETTER_DPI = 200;

    static final PrintOptions PRINT_OPTIONS = PrintOptions.bulkPrint().toBuilder()
        .maxOutputBytes(MAX_LETTER_BYTES)
        .resolutionDpi(LETTER_DPI)
        .build();

    private static final String APPLICATION_PDF = "application/pdf";
    /** A document with one of these problems cannot be converted however often it is tried. */
    private static final Set<DocFailure.Reason> UNCONVERTIBLE = Set.of(DocFailure.Reason.UNSUPPORTED_FORMAT,
        DocFailure.Reason.CONVERSION_FAILED, DocFailure.Reason.UNREADABLE, DocFailure.Reason.TOO_LARGE);

    private final DocToolkit docToolkit;
    private final PrintReadyBlankForms blankForms;

    public BulkPrintLetterAssembler(DocToolkit docToolkit, PrintReadyBlankForms blankForms) {
        this.docToolkit = docToolkit;
        this.blankForms = blankForms;
    }

    /**
     * Renders the letter to a temporary file.
     *
     * @throws BulkPrintMergeException if it cannot be built; its reason says whether retrying can succeed
     */
    public PdfResult assemble(String title, byte[] coversheet, List<LetterPart> parts) {
        PdfRequest.Builder request = PdfRequest.builder(title)
            .document(PdfPart.builder(DocSource.bytes(coversheet, "coversheet.pdf", APPLICATION_PDF))
                          .unchanged().build())
            .print(PRINT_OPTIONS);
        parts.forEach(part -> request.document(toPdfPart(part)));
        try {
            return docToolkit.render(request.build());
        } catch (DocToolkitException e) {
            throw new BulkPrintMergeException(reasonFor(e),
                "Failed to convert bulk-print letter " + title + ": " + e.getMessage(), e);
        }
    }

    private PdfPart toPdfPart(LetterPart part) {
        return switch (part) {
            case LetterPart.Stored stored -> PdfPart.of(stored.fileName() == null || stored.fileName().isBlank()
                // Documents PCS generates itself, such as the defendant access code letter, can be stored without a
                // name; CDAM's record and the content then decide the type.
                ? DocSource.cdam(stored.documentId())
                : DocSource.cdam(stored.documentId(), stored.fileName()));
            case LetterPart.Generated generated ->
                PdfPart.of(DocSource.bytes(generated.content(), generated.fileName(), APPLICATION_PDF));
            case LetterPart.Blank blank -> blankForms.part(blank.form());
        };
    }

    static FailureReason reasonFor(DocToolkitException e) {
        return switch (e.reason()) {
            case NOT_CONFIGURED -> FailureReason.CONVERSION_NOT_CONFIGURED;
            case OUTPUT_TOO_LARGE -> FailureReason.LETTER_TOO_LARGE;
            case DOCUMENTS_FAILED -> {
                if (e.isTransient()) {
                    yield FailureReason.CONVERSION_UNAVAILABLE;
                }
                boolean unconvertible = e.failures().stream()
                    .anyMatch(failure -> UNCONVERTIBLE.contains(failure.reason()));
                // Otherwise CDAM could not find a document or refused the system user.
                yield unconvertible ? FailureReason.DOCUMENT_UNCONVERTIBLE : FailureReason.DOCUMENT_FETCH_FAILED;
            }
            default -> e.isTransient() ? FailureReason.CONVERSION_UNAVAILABLE : FailureReason.MERGE_FAILED;
        };
    }

    /** One part of a pack after the coversheet. */
    public sealed interface LetterPart {

        /**
         * A document stored in CDAM, streamed from there when the letter is built.
         *
         * @param fileName the stored file name; may be missing for documents PCS generated
         */
        record Stored(UUID documentId, String fileName) implements LetterPart {
        }

        /** A PDF PCS has just generated, such as the covering letter. */
        record Generated(String fileName, byte[] content) implements LetterPart {

            @Override
            public boolean equals(Object other) {
                return other instanceof Generated(String otherName, byte[] otherContent)
                    && Objects.equals(fileName, otherName)
                    && Arrays.equals(content, otherContent);
            }

            @Override
            public int hashCode() {
                return 31 * Objects.hashCode(fileName) + Arrays.hashCode(content);
            }

            @Override
            public String toString() {
                return "Generated[fileName=" + fileName + ", " + (content == null ? 0 : content.length) + " bytes]";
            }
        }

        /** One of the static blank forms, converted once and added unchanged. */
        record Blank(BlankForm form) implements LetterPart {
        }
    }
}
