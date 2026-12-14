package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocSource;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkit;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkitException;
import uk.gov.hmcts.ccd.sdk.doctoolkit.PdfPart;
import uk.gov.hmcts.ccd.sdk.doctoolkit.PdfRequest;
import uk.gov.hmcts.ccd.sdk.doctoolkit.PdfResult;
import uk.gov.hmcts.ccd.sdk.doctoolkit.PrintOptions;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Builds one PDF per recipient. Existing PDFs retain their page content and layout. Other inputs are converted
 * for bulk print, including office documents through Docmosis. Each part starts on a fresh duplex sheet.
 */
@Service
public class BulkPrintLetterAssembler {

    private static final String PDF_HEADER = "%PDF-";
    // Send Letter accepts letters up to 150 MB.
    static final long MAX_LETTER_BYTES = 150L * 1024 * 1024;
    // Applies to converted documents. Existing PDFs keep their original resolution.
    static final int LETTER_DPI = 200;

    private final DocToolkit docToolkit;
    private final PrintOptions printOptions = PrintOptions.bulkPrint().toBuilder()
        .maxOutputBytes(MAX_LETTER_BYTES)
        .resolutionDpi(LETTER_DPI)
        .build();

    public BulkPrintLetterAssembler(DocToolkit docToolkit) {
        this.docToolkit = docToolkit;
    }

    public byte[] assemble(String title, byte[] coversheet, List<LetterDocument> documents) {
        return assembleLetter(title, coversheet, documents).pdf();
    }

    /**
     * As {@link #assemble}, with the letter's page count.
     */
    public AssembledLetter assembleLetter(String title, byte[] coversheet, List<LetterDocument> documents) {
        return render(title, coversheet, documents, MAX_LETTER_BYTES, false);
    }

    /**
     * As {@link #assembleLetter}, with the evidence made print-ready on its own so that what was posted of it can be
     * kept: {@code evidence} is rendered alone, its PDFs fitted to the printable area without being rendered, then
     * joined unchanged between {@code before} and {@code after}.
     * Only the evidence is kept, since it is the only part of the letter changed for printing; nothing else (such as
     * an access code letter) is ever in it, and every kept page is posted exactly as kept. The letter is laid out as
     * {@link #assembleLetter} lays out the same documents in the same order.
     */
    public AssembledLetter assembleKeepingEvidence(String title, byte[] coversheet, List<LetterDocument> before,
                                                   List<LetterDocument> evidence, List<LetterDocument> after) {
        List<LetterDocument> letter = new ArrayList<>(before);
        if (evidence.isEmpty()) {
            letter.addAll(after);
            return render(title, coversheet, letter, MAX_LETTER_BYTES, false);
        }
        // The evidence leaves room for the rest of the letter, so the letter as a whole keeps to the limit.
        long rest = coversheet.length + bytes(before) + bytes(after);
        byte[] kept = render(title, null, evidence, MAX_LETTER_BYTES - rest, true).pdf();
        letter.add(new LetterDocument("evidence.pdf", "application/pdf", kept));
        letter.addAll(after);
        AssembledLetter assembled = render(title, coversheet, letter, MAX_LETTER_BYTES, false);
        return new AssembledLetter(assembled.pdf(), assembled.pageCount(), kept);
    }

    private static long bytes(List<LetterDocument> documents) {
        return documents.stream().mapToLong(document -> document.content().length).sum();
    }

    /**
     * Renders the documents behind the coversheet. A PDF is passed through as it is or, when {@code fitPdfs}, its
     * pages are fitted to the printable area, clear of the paper's edges, without being rendered.
     */
    private AssembledLetter render(String title, byte[] coversheet, List<LetterDocument> documents, long maxBytes,
                                   boolean fitPdfs) {
        PdfRequest.Builder request = PdfRequest.builder(title)
            .print(maxBytes == MAX_LETTER_BYTES ? printOptions : printOptions.toBuilder().maxOutputBytes(maxBytes)
                .build());
        if (coversheet != null) {
            request.document(PdfPart.builder(DocSource.bytes(coversheet, "coversheet.pdf")).unchanged().build());
        }
        for (int i = 0; i < documents.size(); i++) {
            LetterDocument document = documents.get(i);
            DocSource source = DocSource.bytes(document.content(), nameOf(document, i), document.contentType());
            PdfPart.Builder part = PdfPart.builder(source);
            if (isPdf(document.content()) && fitPdfs) {
                part.fitted();
            } else if (isPdf(document.content())) {
                part.unchanged();
            }
            request.document(part.build());
        }
        try (PdfResult letter = docToolkit.render(request.build())) {
            return new AssembledLetter(Files.readAllBytes(letter.file()), letter.pageCount());
        } catch (DocToolkitException e) {
            throw new BulkPrintMergeException(
                "Failed to convert bulk-print letter " + title + ": " + e.getMessage(), e);
        } catch (IOException e) {
            throw new BulkPrintMergeException("Failed to assemble bulk-print letter " + title, e);
        }
    }

    private static boolean isPdf(byte[] content) {
        String prefix = new String(content, 0, Math.min(content.length, 1024), StandardCharsets.ISO_8859_1);
        if (prefix.startsWith(PDF_HEADER)) {
            return true;
        }
        if (!prefix.contains(PDF_HEADER)) {
            return false;
        }
        // Some scanners prepend a preamble. A header mentioned inside another file alone is insufficient.
        try (PDDocument pdf = Loader.loadPDF(content)) {
            return pdf.getNumberOfPages() > 0;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * The name the converter reports the document by. Documents PCS generates itself, such as the defendant access
     * code letter, can be stored without one; their type is then detected from the content.
     */
    private static String nameOf(LetterDocument document, int index) {
        String fileName = document.fileName();
        return fileName == null || fileName.isBlank() ? "document-" + (index + 1) : fileName;
    }

    /**
     * An assembled letter, how many pages it has and, when it was built to keep it, its evidence as posted, as one
     * print-ready PDF.
     */
    public record AssembledLetter(byte[] pdf, int pageCount, byte[] evidence) {

        public AssembledLetter(byte[] pdf, int pageCount) {
            this(pdf, pageCount, null);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof AssembledLetter(byte[] otherPdf, int otherPageCount, byte[] otherEvidence)
                && pageCount == otherPageCount
                && Arrays.equals(pdf, otherPdf)
                && Arrays.equals(evidence, otherEvidence);
        }

        @Override
        public int hashCode() {
            return 31 * (31 * Integer.hashCode(pageCount) + Arrays.hashCode(pdf)) + Arrays.hashCode(evidence);
        }

        @Override
        public String toString() {
            return "AssembledLetter[pageCount=" + pageCount + ", " + (pdf == null ? 0 : pdf.length) + " bytes"
                + (evidence == null ? "" : ", evidence " + evidence.length + " bytes") + "]";
        }
    }

    /**
     * One document of a pack, as fetched from the document store.
     *
     * @param fileName the stored file name; may be missing for documents PCS generated
     * @param contentType the stored media type; null or wrong is tolerated, the content decides
     */
    public record LetterDocument(String fileName, String contentType, byte[] content) {

        @Override
        public boolean equals(Object other) {
            return other instanceof LetterDocument(String otherName, String otherType, byte[] otherContent)
                && Objects.equals(fileName, otherName)
                && Objects.equals(contentType, otherType)
                && Arrays.equals(content, otherContent);
        }

        @Override
        public int hashCode() {
            return 31 * Objects.hash(fileName, contentType) + Arrays.hashCode(content);
        }

        @Override
        public String toString() {
            return "LetterDocument[fileName=" + fileName + ", contentType=" + contentType + ", "
                + (content == null ? 0 : content.length) + " bytes]";
        }
    }
}
