package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType3Font;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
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
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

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
        .compactImages(true)
        .officeAsVectors(true)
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
     * One document of supporting evidence on its own, print-ready: a PDF as it is, anything else converted, padded to
     * an even page count so whatever follows starts on a new sheet. A failure is the document's own, so the caller can
     * leave it out of the letter and post the rest.
     *
     * @throws DocToolkitException when the document cannot be made print-ready; {@code isTransient()} says whether a
     *     retry may succeed
     */
    public byte[] assembleEvidence(String letterTitle, LetterDocument document) {
        DocSource source = DocSource.bytes(document.content(), nameOf(document, 0), document.contentType());
        PdfPart.Builder part = PdfPart.builder(source);
        // Xerox takes a PDF out of printing, and the whole letter with it, when a font is not embedded; such an
        // upload is rendered, which fixes its text in place, rather than posted as it is.
        if (isPdf(document.content()) && allFontsEmbedded(document.content())) {
            part.unchanged();
        }
        PdfRequest request = PdfRequest.builder(letterTitle + " evidence").document(part.build())
            .print(printOptions).build();
        try (PdfResult result = docToolkit.render(request)) {
            return Files.readAllBytes(result.file());
        } catch (IOException e) {
            throw new BulkPrintMergeException("Failed to read print-ready evidence for " + letterTitle, e);
        }
    }

    /**
     * Whether every font the PDF's pages, forms and annotations use is embedded. A PDF that cannot be read is
     * treated as having none, so it goes to the converter, which reports it as it would any other.
     */
    static boolean allFontsEmbedded(byte[] content) {
        try (PDDocument pdf = Loader.loadPDF(content)) {
            Set<COSBase> seen = new HashSet<>();
            for (PDPage page : pdf.getPages()) {
                if (!fontsEmbedded(page.getResources(), seen)) {
                    return false;
                }
                for (var annotation : page.getAnnotations()) {
                    var appearance = annotation.getNormalAppearanceStream();
                    if (appearance != null && !fontsEmbedded(appearance.getResources(), seen)) {
                        return false;
                    }
                }
            }
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private static boolean fontsEmbedded(PDResources resources,
                                         Set<COSBase> seen) throws IOException {
        if (resources == null || !seen.add(resources.getCOSObject())) {
            return true;
        }
        for (COSName name : resources.getFontNames()) {
            PDFont font = resources.getFont(name);
            if (font != null && !(font instanceof PDType3Font)
                && !font.isEmbedded()) {
                return false;
            }
            if (font instanceof PDType3Font type3
                && !fontsEmbedded(type3.getResources(), seen)) {
                return false;
            }
        }
        for (COSName name : resources.getXObjectNames()) {
            if (resources.getXObject(name) instanceof PDFormXObject form
                && !fontsEmbedded(form.getResources(), seen)) {
                return false;
            }
        }
        return true;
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
