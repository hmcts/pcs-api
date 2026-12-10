package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkit;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkitException;
import uk.gov.hmcts.ccd.sdk.doctoolkit.docmosis.DocmosisRenderService;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.imageio.ImageIO;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs the real SDK converter: only Docmosis is stubbed. What comes out is exactly what is posted to Send Letter.
 */
class BulkPrintLetterAssemblerTest {

    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final float MM = 72f / 25.4f;

    @TempDir
    private Path tempDir;

    private final List<String> docmosisCalls = new CopyOnWriteArrayList<>();

    @Test
    @DisplayName("Preserves PDFs and converts other inputs in one duplex letter")
    void shouldBuildOnePrintReadyLetterBehindTheCoversheet() throws IOException {
        byte[] coversheet = pdfSaying("Jane Doe, 1 High Street, London W1 1AA");
        BulkPrintLetterAssembler underTest = new BulkPrintLetterAssembler(toolkitWithDocmosis());

        byte[] letter = underTest.assemble("CPC-01-IN0 1234-5678-9012-3456", coversheet, List.of(
            new BulkPrintLetterAssembler.LetterDocument("photo.pdf", "application/pdf", png()),
            new BulkPrintLetterAssembler.LetterDocument("witness-statement.docx", DOCX, "docx".getBytes()),
            new BulkPrintLetterAssembler.LetterDocument("rent-schedule.pdf", "application/pdf",
                pdfSaying("Rent schedule right at the edge"))));

        try (PDDocument document = Loader.loadPDF(letter)) {
            // Coversheet, photo, statement and schedule are one page each, and each is followed by a blank page so
            // that the next starts on a new sheet when printed duplex.
            assertThat(document.getNumberOfPages()).isEqualTo(8);
            assertThat(textOf(document, 1)).contains("Jane Doe, 1 High Street, London W1 1AA");
            assertThat(textOf(document, 7)).contains("Rent schedule right at the edge");
            for (int page = 3; page <= 5; page += 2) {
                // Converted pages are CMYK images: no live text, nothing inside the 20 mm margin.
                assertThat(textOf(document, page)).isBlank();
                assertCmykImagesOnly(document, page - 1);
                assertMarginBlank(document, page - 1);
            }
            for (int page = 2; page <= 8; page += 2) {
                assertThat(document.getPage(page - 1).hasContents()).as("page %d is blank", page).isFalse();
            }
        }
        assertThat(docmosisCalls).containsExactly("witness-statement.docx " + DOCX);
    }

    @Test
    void shouldKeepTheOriginalCompressedPhotoInAScannedPdf() throws IOException {
        var jpeg = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB), "jpeg", jpeg);
        var scan = new ByteArrayOutputStream();
        try (PDDocument pdf = new PDDocument()) {
            var page = new PDPage(PDRectangle.A4);
            pdf.addPage(page);
            try (var contents = new PDPageContentStream(pdf, page)) {
                contents.drawImage(JPEGFactory.createFromStream(pdf, new ByteArrayInputStream(jpeg.toByteArray())),
                    60, 60, 400, 300);
            }
            pdf.save(scan);
        }
        var upload = new ByteArrayOutputStream();
        upload.write("scanner preamble\n".getBytes(StandardCharsets.US_ASCII));
        scan.writeTo(upload);
        var assembler = new BulkPrintLetterAssembler(toolkitWithDocmosis());
        byte[] letter = assembler.assemble("Claim pack", pdfSaying("Cover"), List.of(
            new BulkPrintLetterAssembler.LetterDocument(null, null, upload.toByteArray())));

        try (PDDocument pdf = Loader.loadPDF(letter)) {
            assertThat(pdf.getNumberOfPages()).isEqualTo(4);
            PDResources resources = pdf.getPage(2).getResources();
            var photo = (PDImageXObject) resources.getXObject(resources.getXObjectNames().iterator().next());
            try (var raw = photo.getCOSObject().createRawInputStream()) {
                assertThat(raw.readAllBytes()).isEqualTo(jpeg.toByteArray());
            }
        }
    }

    @Test
    @DisplayName("Pads each document to an even page count so each starts on a new sheet")
    void shouldPadEachDocumentToAnEvenPageCount() throws IOException {
        BulkPrintLetterAssembler underTest = new BulkPrintLetterAssembler(toolkitWithDocmosis());

        byte[] letter = underTest.assemble("DEF-01-IN0 1234-5678-9012-3456", pdfSaying("Coversheet"), List.of(
            new BulkPrintLetterAssembler.LetterDocument("defence.pdf", "application/pdf", pdfSaying("Defence")),
            new BulkPrintLetterAssembler.LetterDocument("photo.png", "image/png", png())));

        try (PDDocument document = Loader.loadPDF(letter)) {
            // Coversheet, defence and photo, each one page and a blank.
            assertThat(document.getNumberOfPages()).isEqualTo(6);
        }
    }

    @Test
    @DisplayName("Converts a claimant's evidence in greyscale and keeps PDFs as they are")
    void shouldConvertThirdPartyEvidenceInGreyscale() throws IOException {
        BulkPrintLetterAssembler underTest = new BulkPrintLetterAssembler(toolkitWithDocmosis());
        byte[] claimForm = pdfSaying("Claim form");
        byte[] uploadedPdf = pdfSaying("Tenancy agreement");

        byte[] letter = underTest.assemble("CPD-01-IN1 1234-5678-9012-3456", pdfSaying("Coversheet"), List.of(
            new BulkPrintLetterAssembler.LetterDocument("claim-form.pdf", "application/pdf", claimForm),
            new BulkPrintLetterAssembler.LetterDocument("photo.png", "image/png", png(), true),
            new BulkPrintLetterAssembler.LetterDocument("tenancy.pdf", "application/pdf", uploadedPdf, true)));

        try (PDDocument document = Loader.loadPDF(letter)) {
            // Coversheet, claim form, photo and tenancy agreement, each one page and a blank.
            assertThat(document.getNumberOfPages()).isEqualTo(8);
            assertThat(textOf(document, 3)).contains("Claim form");
            assertThat(imageColourSpaces(document, 4)).containsExactly("DeviceGray");
            assertThat(textOf(document, 7)).contains("Tenancy agreement");
            assertThat(imageColourSpaces(document, 6)).isEmpty();
        }
    }

    @Test
    @DisplayName("Keeps converted pages in colour when the letter has no third-party documents")
    void shouldKeepColourWithoutThirdPartyDocuments() throws IOException {
        BulkPrintLetterAssembler underTest = new BulkPrintLetterAssembler(toolkitWithDocmosis());

        byte[] letter = underTest.assemble("DEF-01-IN0 1234-5678-9012-3456", pdfSaying("Coversheet"), List.of(
            new BulkPrintLetterAssembler.LetterDocument("photo.png", "image/png", png())));

        try (PDDocument document = Loader.loadPDF(letter)) {
            assertThat(imageColourSpaces(document, 2)).containsExactly("DeviceCMYK");
        }
    }

    @Test
    @DisplayName("Fails the pack with the conversion reason when a document cannot be converted")
    void shouldThrowMergeExceptionWhenADocumentCannotBeConverted() throws IOException {
        BulkPrintLetterAssembler underTest = new BulkPrintLetterAssembler(
            DocToolkit.builder().tempDirectory(tempDir).build());
        byte[] coversheet = pdfSaying("Coversheet");
        List<BulkPrintLetterAssembler.LetterDocument> documents = List.of(
            new BulkPrintLetterAssembler.LetterDocument("statement.docx", DOCX, "docx".getBytes()));

        assertThatThrownBy(() -> underTest.assemble("GEN-00-IN0 1234-5678-9012-3456", coversheet, documents))
            .isInstanceOf(BulkPrintMergeException.class)
            .hasMessageContaining("statement.docx")
            .hasCauseInstanceOf(DocToolkitException.class);
    }

    @Test
    @DisplayName("Preserves PDFs with missing or incorrect upload metadata")
    void shouldPreservePdfsWithMissingOrIncorrectMetadata() throws IOException {
        BulkPrintLetterAssembler underTest = new BulkPrintLetterAssembler(toolkitWithDocmosis());

        byte[] letter = underTest.assemble("CPD-01-IN1 1234-5678-9012-3456", pdfSaying("Coversheet"), List.of(
            new BulkPrintLetterAssembler.LetterDocument(null, "image/jpeg", pdfSaying("Your access code")),
            new BulkPrintLetterAssembler.LetterDocument(" ", null, pdfSaying("Claim form"))));

        try (PDDocument document = Loader.loadPDF(letter)) {
            // Coversheet, access code and claim, each one page and a blank.
            assertThat(document.getNumberOfPages()).isEqualTo(6);
            assertThat(textOf(document, 3)).contains("Your access code");
            assertThat(textOf(document, 5)).contains("Claim form");
        }
    }

    @Test
    @DisplayName("Compares letter documents by their content, and never logs it")
    void shouldCompareLetterDocumentsByContent() {
        BulkPrintLetterAssembler.LetterDocument document =
            new BulkPrintLetterAssembler.LetterDocument("claim.pdf", "application/pdf", "claim".getBytes());
        BulkPrintLetterAssembler.LetterDocument sameContent =
            new BulkPrintLetterAssembler.LetterDocument("claim.pdf", "application/pdf", "claim".getBytes());
        BulkPrintLetterAssembler.LetterDocument otherContent =
            new BulkPrintLetterAssembler.LetterDocument("claim.pdf", "application/pdf", "other".getBytes());

        assertThat(document).isEqualTo(sameContent).hasSameHashCodeAs(sameContent)
            .isNotEqualTo(otherContent)
            .isNotEqualTo(new BulkPrintLetterAssembler.LetterDocument("other.pdf", "application/pdf",
                "claim".getBytes()))
            .isNotEqualTo(new BulkPrintLetterAssembler.LetterDocument("claim.pdf", "image/png", "claim".getBytes()))
            .isNotEqualTo(new BulkPrintLetterAssembler.LetterDocument("claim.pdf", "application/pdf",
                "claim".getBytes(), true))
            .isNotEqualTo("claim.pdf")
            .hasToString("LetterDocument[fileName=claim.pdf, contentType=application/pdf, 5 bytes, thirdParty=false]");
        assertThat(new BulkPrintLetterAssembler.LetterDocument(null, null, null))
            .hasToString("LetterDocument[fileName=null, contentType=null, 0 bytes, thirdParty=false]");
    }

    private DocToolkit toolkitWithDocmosis() {
        DocmosisRenderService docmosis = (source, fileName, mediaType) -> {
            docmosisCalls.add(fileName + " " + mediaType);
            try {
                return Files.write(Files.createTempFile(tempDir, "docmosis-", ".pdf"),
                    pdfSaying("Converted " + fileName));
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        };
        return DocToolkit.builder().docmosis(docmosis).tempDirectory(tempDir).build();
    }

    private static String textOf(PDDocument document, int page) throws IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(page);
        stripper.setEndPage(page);
        return stripper.getText(document);
    }

    private static List<String> imageColourSpaces(PDDocument document, int pageIndex) throws IOException {
        PDResources resources = document.getPage(pageIndex).getResources();
        List<String> colourSpaces = new ArrayList<>();
        for (COSName name : resources.getXObjectNames()) {
            if (resources.getXObject(name) instanceof PDImageXObject image) {
                colourSpaces.add(image.getColorSpace().getName());
            }
        }
        return colourSpaces;
    }

    private static void assertCmykImagesOnly(PDDocument document, int pageIndex) throws IOException {
        assertThat(imageColourSpaces(document, pageIndex)).as("image colour spaces on page %d", pageIndex + 1)
            .containsExactly("DeviceCMYK");
    }

    private static void assertMarginBlank(PDDocument document, int pageIndex) throws IOException {
        float dpi = 50;
        BufferedImage page = new PDFRenderer(document)
            .renderImageWithDPI(pageIndex, dpi, ImageType.GRAY);
        int band = (int) Math.floor(20 * MM / 72 * dpi) - 1;
        for (int y = 0; y < page.getHeight(); y++) {
            for (int x = 0; x < page.getWidth(); x++) {
                boolean inMargin = x < band || y < band || x >= page.getWidth() - band || y >= page.getHeight() - band;
                if (inMargin) {
                    assertThat(page.getRGB(x, y) & 0xFF).as("ink within 20mm on page %d", pageIndex + 1)
                        .isGreaterThanOrEqualTo(250);
                }
            }
        }
    }

    private static byte[] pdfSaying(String text) throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream contents = new PDPageContentStream(document, page)) {
                contents.setNonStrokingColor(0.9f, 0.1f, 0.1f);
                contents.addRect(0, 0, PDRectangle.A4.getWidth(), 40);
                contents.fill();
                contents.beginText();
                contents.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                contents.newLineAtOffset(5, PDRectangle.A4.getHeight() - 15);
                contents.showText(text);
                contents.endText();
            }
            document.save(out);
            return out.toByteArray();
        }
    }

    private static byte[] png() throws IOException {
        BufferedImage image = new BufferedImage(1200, 900, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(20, 120, 200));
        g.fillOval(100, 100, 1000, 700);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
