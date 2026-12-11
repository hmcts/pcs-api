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
    static final long MAX_LETTER_BYTES = 50L * 1024 * 1024;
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
        return render(title, coversheet, documents, MAX_LETTER_BYTES);
    }

    /**
     * As {@link #assembleLetter}, built in two steps so the letter's contents can be kept without what must not
     * be: {@code contents} are made print-ready on their own, then joined unchanged behind the coversheet and
     * {@code withheld}. Nothing in {@code withheld} (such as an access code letter) is ever in the contents, and
     * every page of the contents is posted exactly as kept. The letter is laid out as {@link #assembleLetter}
     * lays out the same documents in the same order.
     */
    public AssembledLetter assembleKeepingContents(String title, byte[] coversheet, List<LetterDocument> withheld,
                                                   List<LetterDocument> contents) {
        if (contents.isEmpty()) {
            return render(title, coversheet, withheld, MAX_LETTER_BYTES);
        }
        // The contents leave room for what goes in front of them, so the letter as a whole keeps to the limit.
        long inFront = coversheet.length + withheld.stream().mapToLong(document -> document.content().length).sum();
        byte[] kept = render(title, null, contents, MAX_LETTER_BYTES - inFront).pdf();
        List<LetterDocument> letter = new ArrayList<>(withheld);
        letter.add(new LetterDocument("contents.pdf", "application/pdf", kept));
        AssembledLetter assembled = render(title, coversheet, letter, MAX_LETTER_BYTES);
        return new AssembledLetter(assembled.pdf(), assembled.pageCount(), kept);
    }

    private AssembledLetter render(String title, byte[] coversheet, List<LetterDocument> documents, long maxBytes) {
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
            if (isPdf(document.content())) {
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
     * An assembled letter, how many pages it has and, when it was built to keep them, its contents: the pages
     * posted after the coversheet and anything withheld, as one print-ready PDF.
     */
    public record AssembledLetter(byte[] pdf, int pageCount, byte[] contents) {

        public AssembledLetter(byte[] pdf, int pageCount) {
            this(pdf, pageCount, null);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof AssembledLetter(byte[] otherPdf, int otherPageCount, byte[] otherContents)
                && pageCount == otherPageCount
                && Arrays.equals(pdf, otherPdf)
                && Arrays.equals(contents, otherContents);
        }

        @Override
        public int hashCode() {
            return 31 * (31 * Integer.hashCode(pageCount) + Arrays.hashCode(pdf)) + Arrays.hashCode(contents);
        }

        @Override
        public String toString() {
            return "AssembledLetter[pageCount=" + pageCount + ", " + (pdf == null ? 0 : pdf.length) + " bytes"
                + (contents == null ? "" : ", contents " + contents.length + " bytes") + "]";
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
