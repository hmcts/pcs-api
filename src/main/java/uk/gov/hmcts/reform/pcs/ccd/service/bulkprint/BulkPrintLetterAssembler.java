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
        PdfRequest.Builder request = PdfRequest.builder(title)
            .document(PdfPart.builder(DocSource.bytes(coversheet, "coversheet.pdf")).unchanged().build())
            .print(printOptions);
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
            return Files.readAllBytes(letter.file());
        } catch (DocToolkitException e) {
            throw new BulkPrintMergeException(
                "Failed to convert bulk-print letter " + title + ": " + e.getMessage(), e);
        } catch (IOException e) {
            throw new BulkPrintMergeException("Failed to assemble bulk-print letter " + title, e);
        }
    }

    /**
     * The claimant's supporting evidence for a claim pack, as one print-ready PDF: PDFs as they are (rendered only
     * when their fonts are not embedded, which the SDK does), anything else converted, each document padded to whole
     * sheets.
     *
     * @throws DocToolkitException when the evidence cannot be made print-ready; {@code isTransient()} says whether a
     *     retry may succeed
     */
    public byte[] assembleEvidence(String letterTitle, List<LetterDocument> evidence) {
        PdfRequest.Builder request = PdfRequest.builder(letterTitle + " evidence").print(printOptions);
        for (int i = 0; i < evidence.size(); i++) {
            LetterDocument document = evidence.get(i);
            PdfPart.Builder part = PdfPart.builder(
                DocSource.bytes(document.content(), nameOf(document, i), document.contentType()));
            if (isPdf(document.content())) {
                part.unchanged();
            }
            request.document(part.build());
        }
        try (PdfResult result = docToolkit.render(request.build())) {
            return Files.readAllBytes(result.file());
        } catch (IOException e) {
            throw new BulkPrintMergeException("Failed to read the print-ready evidence for " + letterTitle, e);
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
