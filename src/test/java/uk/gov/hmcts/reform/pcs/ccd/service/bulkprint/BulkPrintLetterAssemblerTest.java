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
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import feign.FeignException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkit;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkitException;
import uk.gov.hmcts.ccd.sdk.doctoolkit.PdfResult;
import uk.gov.hmcts.ccd.sdk.doctoolkit.cdam.CaseLocator;
import uk.gov.hmcts.ccd.sdk.doctoolkit.docmosis.DocmosisRenderService;
import uk.gov.hmcts.reform.ccd.document.am.feign.CaseDocumentClientApi;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.FailureReason;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.BulkPrintLetterAssembler.LetterPart;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.PrintReadyBlankForms.BlankForm;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.imageio.ImageIO;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Runs the real SDK converter: only CDAM and Docmosis are stubbed. What comes out is exactly what is posted to Send
 * Letter.
 */
class BulkPrintLetterAssemblerTest {

    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final float MM = 72f / 25.4f;

    @TempDir
    private Path tempDir;

    private final List<String> docmosisCalls = new CopyOnWriteArrayList<>();
    private final Map<UUID, ResponseEntity<Resource>> cdam = new ConcurrentHashMap<>();
    private final CaseDocumentClientApi cdamClient = mock(CaseDocumentClientApi.class);

    @BeforeEach
    void stubCdam() {
        when(cdamClient.getDocumentBinary(anyString(), anyString(), any(UUID.class)))
            .thenAnswer(call -> {
                ResponseEntity<Resource> response = cdam.get(call.getArgument(2, UUID.class));
                if (response == null) {
                    throw notFound();
                }
                return response;
            });
    }

    @Test
    @DisplayName("Keeps the coversheet as rendered and makes every stored document print-ready in one even-page PDF")
    void shouldBuildOnePrintReadyLetterBehindTheCoversheet() throws IOException {
        byte[] coversheet = pdfSaying("Jane Doe, 1 High Street, London W1 1AA");
        BulkPrintLetterAssembler underTest = assembler(toolkitWithDocmosis());

        try (PdfResult letter = underTest.assemble("CPC-01-IN0 1234-5678-9012-3456", coversheet, List.of(
                stored("photo.png", "image/png", png()),
                stored("witness-statement.docx", DOCX, "docx".getBytes()),
                stored("rent-schedule.pdf", "application/pdf", pdfSaying("Rent schedule right at the edge"))));
             PDDocument document = Loader.loadPDF(letter.file().toFile())) {
            // The coversheet is posted as rendered and need not meet the print standard, so only the documents'
            // pages are checked against it. Coversheet, photo, statement and schedule are one page each, and each is
            // followed by a blank page so that the next starts on a new sheet when printed duplex.
            assertThat(document.getNumberOfPages()).isEqualTo(8);
            assertThat(textOf(document, 1)).contains("Jane Doe, 1 High Street, London W1 1AA");
            for (int page = 3; page <= 7; page += 2) {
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
    @DisplayName("Pads a generated document and a stored one to an even page count so each starts on a new sheet")
    void shouldPadEachDocumentToAnEvenPageCount() throws IOException {
        BulkPrintLetterAssembler underTest = assembler(toolkitWithDocmosis());

        try (PdfResult letter = underTest.assemble("DEF-01-IN0 1234-5678-9012-3456", pdfSaying("Coversheet"),
                List.of(new LetterPart.Generated("covering-letter.pdf", pdfSaying("Covering letter")),
                        stored("photo.png", "image/png", png())));
             PDDocument document = Loader.loadPDF(letter.file().toFile())) {
            // Coversheet, covering letter and photo, each one page and a blank.
            assertThat(document.getNumberOfPages()).isEqualTo(6);
        }
    }

    @Test
    @DisplayName("Converts a document stored without a file name, as the defendant access code letter is")
    void shouldConvertADocumentWithNoFileName() throws IOException {
        BulkPrintLetterAssembler underTest = assembler(toolkitWithDocmosis());

        try (PdfResult letter = underTest.assemble("CPD-01-IN1 1234-5678-9012-3456", pdfSaying("Coversheet"),
                List.of(stored(null, "application/pdf", pdfSaying("Your access code")),
                        stored(" ", null, pdfSaying("Claim form"))));
             PDDocument document = Loader.loadPDF(letter.file().toFile())) {
            // Coversheet, access code and claim, each one page and a blank.
            assertThat(document.getNumberOfPages()).isEqualTo(6);
            assertCmykImagesOnly(document, 2);
            assertCmykImagesOnly(document, 4);
        }
    }

    @Test
    @DisplayName("Adds a blank form as converted once, unchanged")
    void shouldAddTheConvertedBlankFormUnchanged() throws IOException {
        DocToolkit toolkit = toolkitWithDocmosis();
        BulkPrintLetterAssembler underTest = assembler(toolkit);

        for (String recipient : List.of("Jane Doe", "John Doe")) {
            try (PdfResult letter = underTest.assemble("CPD-01-IN1 1234-5678-9012-3456", pdfSaying(recipient),
                    List.of(new LetterPart.Blank(BlankForm.DEFENCE)));
                 PDDocument document = Loader.loadPDF(letter.file().toFile())) {
                // Coversheet and blank, then the one-page form and its blank.
                assertThat(document.getNumberOfPages()).isEqualTo(4);
                assertCmykImagesOnly(document, 2);
                assertMarginBlank(document, 2);
            }
        }
    }

    @Test
    @DisplayName("Builds the same pages for the same pack, so Send Letter's duplicate check matches a retry")
    void shouldBuildTheSamePagesForTheSamePack() throws Exception {
        BulkPrintLetterAssembler underTest = assembler(toolkitWithDocmosis());
        LetterPart photo = stored("photo.png", "image/png", png());
        LetterPart schedule = stored("rent-schedule.pdf", "application/pdf", pdfSaying("Rent schedule"));

        String first = sendLetterChecksum(underTest, pdfSaying("Jane Doe"), List.of(photo, schedule));
        String retry = sendLetterChecksum(underTest, pdfSaying("Jane Doe"), List.of(photo, schedule));
        String otherPack = sendLetterChecksum(underTest, pdfSaying("Jane Doe"), List.of(schedule));

        assertThat(retry).isEqualTo(first);
        assertThat(otherPack).isNotEqualTo(first);
    }

    @Test
    @DisplayName("Fails an office document without Docmosis as not configured, which retrying cannot fix")
    void shouldFailAnOfficeDocumentWithoutDocmosisAsNotConfigured() throws IOException {
        BulkPrintLetterAssembler underTest = assembler(toolkit(null));
        byte[] coversheet = pdfSaying("Coversheet");
        List<LetterPart> parts = List.of(stored("statement.docx", DOCX, "docx".getBytes()));

        assertThatThrownBy(() -> underTest.assemble("GEN-00-IN0 1234-5678-9012-3456", coversheet, parts))
            .isInstanceOfSatisfying(BulkPrintMergeException.class, e -> {
                assertThat(e.getReason()).isEqualTo(FailureReason.CONVERSION_NOT_CONFIGURED);
                assertThat(e.getReason().isTerminal()).isTrue();
            })
            .hasMessageContaining("statement.docx")
            .hasCauseInstanceOf(DocToolkitException.class);
    }

    @Test
    @DisplayName("Fails a damaged document as unconvertible, which retrying cannot fix")
    void shouldFailADamagedDocumentAsUnconvertible() throws IOException {
        BulkPrintLetterAssembler underTest = assembler(toolkitWithDocmosis());
        byte[] coversheet = pdfSaying("Coversheet");
        List<LetterPart> parts = List.of(stored("claim.pdf", "application/pdf", "%PDF-1.7 not really".getBytes()));

        assertThatThrownBy(() -> underTest.assemble("CPC-01-IN0 1234-5678-9012-3456", coversheet, parts))
            .isInstanceOfSatisfying(BulkPrintMergeException.class, e ->
                assertThat(e.getReason()).isEqualTo(FailureReason.DOCUMENT_UNCONVERTIBLE));
    }

    @Test
    @DisplayName("Fails a document CDAM cannot find as a fetch failure, and an outage as temporary")
    void shouldClassifyCdamFailures() throws IOException {
        BulkPrintLetterAssembler underTest = assembler(toolkitWithDocmosis());
        byte[] coversheet = pdfSaying("Coversheet");
        List<LetterPart> missing = List.of(new LetterPart.Stored(UUID.randomUUID(), "gone.pdf"));

        assertThatThrownBy(() -> underTest.assemble("CPC-01-IN0 1234-5678-9012-3456", coversheet, missing))
            .isInstanceOfSatisfying(BulkPrintMergeException.class, e ->
                assertThat(e.getReason()).isEqualTo(FailureReason.DOCUMENT_FETCH_FAILED));

        UUID unavailable = UUID.randomUUID();
        when(cdamClient.getDocumentBinary(anyString(), anyString(), eq(unavailable)))
            .thenThrow(serviceUnavailable());
        List<LetterPart> outage = List.of(new LetterPart.Stored(unavailable, "claim.pdf"));
        assertThatThrownBy(() -> underTest.assemble("CPC-01-IN0 1234-5678-9012-3456", coversheet, outage))
            .isInstanceOfSatisfying(BulkPrintMergeException.class, e -> {
                assertThat(e.getReason()).isEqualTo(FailureReason.CONVERSION_UNAVAILABLE);
                assertThat(e.getReason().isTerminal()).isFalse();
            });
    }

    @Test
    @DisplayName("Classifies a letter over the size limit as too large, which retrying cannot fix")
    void shouldClassifyAnOversizedLetterAsTooLarge() {
        DocToolkitException tooLarge = new DocToolkitException(DocToolkitException.Reason.OUTPUT_TOO_LARGE,
            "too large", false, null);
        DocToolkitException diskTrouble = new DocToolkitException(DocToolkitException.Reason.IO_FAILURE,
            "disk", false, null);

        assertThat(BulkPrintLetterAssembler.reasonFor(tooLarge)).isEqualTo(FailureReason.LETTER_TOO_LARGE);
        assertThat(BulkPrintLetterAssembler.reasonFor(diskTrouble)).isEqualTo(FailureReason.MERGE_FAILED);
    }

    @Test
    @DisplayName("Compares generated documents by their content, and never logs it")
    void shouldCompareGeneratedDocumentsByContent() {
        LetterPart.Generated document = new LetterPart.Generated("covering-letter.pdf", "letter".getBytes());
        LetterPart.Generated sameContent = new LetterPart.Generated("covering-letter.pdf", "letter".getBytes());

        assertThat(document).isEqualTo(sameContent).hasSameHashCodeAs(sameContent)
            .isNotEqualTo(new LetterPart.Generated("covering-letter.pdf", "other".getBytes()))
            .isNotEqualTo(new LetterPart.Generated("other.pdf", "letter".getBytes()))
            .isNotEqualTo("covering-letter.pdf")
            .hasToString("Generated[fileName=covering-letter.pdf, 6 bytes]");
        assertThat(new LetterPart.Generated(null, null)).hasToString("Generated[fileName=null, 0 bytes]");
    }

    /** What Send Letter's duplicate check hashes: each page's content stream, not the file. */
    private static String sendLetterChecksum(BulkPrintLetterAssembler assembler, byte[] coversheet,
                                             List<LetterPart> parts) throws Exception {
        try (PdfResult letter = assembler.assemble("CPC-01-IN0 1234-5678-9012-3456", coversheet, parts);
             PDDocument document = Loader.loadPDF(letter.file().toFile())) {
            MessageDigest md5 = MessageDigest.getInstance("MD5");
            for (PDPage page : document.getPages()) {
                try (InputStream contents = page.getContents()) {
                    md5.update(contents.readAllBytes());
                }
            }
            return HexFormat.of().formatHex(md5.digest());
        }
    }

    private LetterPart stored(String fileName, String contentType, byte[] content) {
        UUID documentId = UUID.randomUUID();
        ResponseEntity.BodyBuilder response = ResponseEntity.ok();
        if (contentType != null) {
            response.header(HttpHeaders.CONTENT_TYPE, contentType);
        }
        if (fileName != null) {
            response.header("OriginalFileName", fileName);
        }
        cdam.put(documentId, response.body(new ByteArrayResource(content)));
        return new LetterPart.Stored(documentId, fileName);
    }

    private BulkPrintLetterAssembler assembler(DocToolkit toolkit) throws IOException {
        Resource form = new ByteArrayResource(pdfSaying("Blank form"));
        BlankClaimPackFormsProvider forms = new BlankClaimPackFormsProvider(form, form, form, form);
        return new BulkPrintLetterAssembler(toolkit, new PrintReadyBlankForms(forms, toolkit));
    }

    private DocToolkit toolkitWithDocmosis() {
        return toolkit((source, fileName, mediaType) -> {
            docmosisCalls.add(fileName + " " + mediaType);
            try {
                return Files.write(Files.createTempFile(tempDir, "docmosis-", ".pdf"),
                    pdfSaying("Converted " + fileName));
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private DocToolkit toolkit(DocmosisRenderService docmosis) {
        DocToolkit.Builder builder = DocToolkit.builder().tempDirectory(tempDir)
            .cdam(cdamClient, () -> "Bearer service", () -> "Bearer system-user",
                caseId -> new CaseLocator.CaseType("PCS", "PCS"));
        if (docmosis != null) {
            builder.docmosis(docmosis);
        }
        return builder.build();
    }

    private static FeignException notFound() {
        return FeignException.errorStatus("getDocumentBinary", feign.Response.builder().status(404)
            .request(request()).headers(Map.of()).build());
    }

    private static FeignException serviceUnavailable() {
        return FeignException.errorStatus("getDocumentBinary", feign.Response.builder().status(503)
            .request(request()).headers(Map.of()).build());
    }

    private static feign.Request request() {
        return feign.Request.create(feign.Request.HttpMethod.GET, "http://cdam/cases/documents", Map.of(), null,
            StandardCharsets.UTF_8, null);
    }

    private static String textOf(PDDocument document, int page) throws IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(page);
        stripper.setEndPage(page);
        return stripper.getText(document);
    }

    private static void assertCmykImagesOnly(PDDocument document, int pageIndex) throws IOException {
        PDResources resources = document.getPage(pageIndex).getResources();
        List<String> colourSpaces = new ArrayList<>();
        for (COSName name : resources.getXObjectNames()) {
            if (resources.getXObject(name) instanceof PDImageXObject image) {
                colourSpaces.add(image.getColorSpace().getName());
            }
        }
        assertThat(colourSpaces).as("image colour spaces on page %d", pageIndex + 1).containsExactly("DeviceCMYK");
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
