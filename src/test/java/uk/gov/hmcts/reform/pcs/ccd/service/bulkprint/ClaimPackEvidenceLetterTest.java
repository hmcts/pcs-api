package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import feign.FeignException;
import feign.Request;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.ClassPathResource;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkit;
import uk.gov.hmcts.ccd.sdk.doctoolkit.docmosis.DocmosisRenderException;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.coverletter.CoveringLetterProvider;
import uk.gov.hmcts.reform.pcs.ccd.service.coversheet.CoversheetProvider;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;
import uk.gov.hmcts.reform.sendletter.api.SendLetterApi;
import uk.gov.hmcts.reform.sendletter.api.SendLetterResponse;
import uk.gov.hmcts.reform.sendletter.api.model.v3.LetterV3;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The defendant claim pack with the claimant's supporting evidence, built for real: the SDK converter, the PDF
 * merging and the blank forms are the production ones. Only the services outside pcs-api (CDAM, Docmosis, Send Letter)
 * and the coversheet render are stood in for. Each test reads back the letter exactly as it was posted.
 */
class ClaimPackEvidenceLetterTest {

    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final long MAX_FILE_BYTES = 5L * 1024 * 1024;
    private static final AddressUK ADDRESS = AddressUK.builder()
        .addressLine1("1 High Street").postTown("London").postCode("W1 1AA").build();

    @TempDir
    private Path tempDir;

    private final Map<UUID, byte[]> store = new HashMap<>();
    private final Map<UUID, Long> storedSizes = new HashMap<>();
    private final List<UUID> downloaded = new ArrayList<>();
    private final AtomicBoolean docmosisDown = new AtomicBoolean();
    private final FeatureToggleService featureToggleService = mock(FeatureToggleService.class);
    private final SendLetterApi sendLetterApi = mock(SendLetterApi.class);
    private final PcsCaseEntity pcsCase = PcsCaseEntity.builder().caseReference(1234567890123456L).build();
    private final PartyEntity defendant = PartyEntity.builder().id(UUID.randomUUID()).build();

    private BulkPrintService underTest;
    private DocumentEntity accessCode;
    private DocumentEntity claimForm;

    @BeforeEach
    void setUp() throws IOException {
        final LetterDocumentFetcher fetcher = new LetterDocumentFetcher(null, null, null) {
            @Override
            public long sizeOf(UUID documentId) {
                if (!store.containsKey(documentId)) {
                    throw notFound();
                }
                return storedSizes.getOrDefault(documentId, (long) store.get(documentId).length);
            }

            @Override
            public byte[] fetchBytes(UUID documentId) {
                if (!store.containsKey(documentId)) {
                    throw notFound();
                }
                downloaded.add(documentId);
                return store.get(documentId);
            }
        };
        DocToolkit toolkit = DocToolkit.builder().tempDirectory(tempDir).docmosis((source, fileName, mediaType) -> {
            if (docmosisDown.get()) {
                throw new DocmosisRenderException("Docmosis unavailable", true);
            }
            try {
                return Files.write(Files.createTempFile(tempDir, "docmosis-", ".pdf"),
                    pdfSaying("Converted " + fileName));
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }).build();
        final BulkPrintLetterAssembler assembler = new BulkPrintLetterAssembler(toolkit);
        CoversheetProvider coversheetProvider = mock(CoversheetProvider.class);
        when(coversheetProvider.render(any(), any(), any())).thenReturn(pdfSaying("Coversheet"));
        CaseReferenceFormatter formatter = mock(CaseReferenceFormatter.class);
        when(formatter.formatCaseReferenceWithDashes(any())).thenReturn("1234-5678-9012-3456");
        when(sendLetterApi.sendLetter(any(), any(LetterV3.class)))
            .thenReturn(new SendLetterResponse(UUID.randomUUID()));
        BlankClaimPackFormsProvider blankForms = new BlankClaimPackFormsProvider(
            new ClassPathResource("forms/ONC-002R-defence-form.pdf"),
            new ClassPathResource("forms/ONC-003-counterclaim.pdf"),
            new ClassPathResource("forms/ONC-002RW-defence-form-welsh.pdf"),
            new ClassPathResource("forms/ONC-003-counterclaim-welsh.pdf"));
        underTest = new BulkPrintService(coversheetProvider, mock(CoveringLetterProvider.class), fetcher, assembler,
            new PdfMerger(), sendLetterApi, () -> "s2s", formatter, featureToggleService, blankForms,
            new ClaimPackEvidence(fetcher, assembler, MAX_FILE_BYTES));
        accessCode = stored("access-code.pdf", "application/pdf", pdfSaying("Access code letter"));
        claimForm = stored("claim-form.pdf", "application/pdf", pdfPages("Claim form", 3));
    }

    @Test
    @DisplayName("A pack with no evidence is posted exactly as before, whatever the evidence flag")
    void shouldPostAPackWithoutEvidenceExactlyAsBefore() throws IOException {
        byte[] flagOff = send(List.of(accessCode, claimForm), Set.of()).letter();
        when(featureToggleService.isEnabled(FeatureFlag.CLAIM_PACK_EVIDENCE)).thenReturn(true);
        byte[] flagOn = send(List.of(accessCode, claimForm), Set.of()).letter();

        // PDFBox numbers merged objects differently from run to run, so two identical merges are not byte for byte
        // the same; every page, as drawn, is.
        assertThat(pageContents(flagOn)).isEqualTo(pageContents(flagOff));
        assertThat(flagOn).hasSameSizeAs(flagOff);
    }

    @Test
    @DisplayName("Posts the evidence after the claim form, each document on a new sheet, before the blank forms")
    void shouldPostEvidenceInOrderEachOnANewSheet() throws IOException {
        when(featureToggleService.isEnabled(FeatureFlag.CLAIM_PACK_EVIDENCE)).thenReturn(true);
        DocumentEntity photo = stored("photo.jpg", "image/jpeg", jpeg());
        DocumentEntity statement = stored("statement.docx", DOCX, "docx".getBytes(StandardCharsets.UTF_8));
        DocumentEntity notice = stored("notice.pdf", null, embeddedPdfSaying("Section 8 notice"));
        byte[] withoutEvidence = send(List.of(accessCode, claimForm), Set.of()).letter();

        Posted posted = send(List.of(accessCode, claimForm, photo, statement, notice),
            Set.of(photo.getId(), statement.getId(), notice.getId()));

        assertThat(posted.sent().omittedEvidence()).isEmpty();
        try (PDDocument letter = Loader.loadPDF(posted.letter());
             PDDocument before = Loader.loadPDF(withoutEvidence)) {
            List<String> pages = pageTexts(letter);
            // Coversheet, access code letter and the 3-page claim form are exactly as before...
            assertThat(pages.subList(0, 5)).containsExactly("Coversheet", "Access code letter", "Claim form page 1",
                "Claim form page 2", "Claim form page 3");
            // ...then a blank page, so the evidence starts a new sheet, then each document padded to a whole sheet.
            assertThat(pages.subList(5, 12)).containsExactly("", "", "", "Converted statement.docx", "",
                "Section 8 notice", "");
            assertThat(letter.getPage(6).getResources().getXObjectNames()).as("the photo page").isNotEmpty();
            // ...then the blank forms, exactly as they end the pack without evidence.
            List<String> formsBefore = pageTexts(before).subList(5, before.getNumberOfPages());
            assertThat(pages.subList(12, pages.size())).isEqualTo(formsBefore);
            assertThat(letter.getNumberOfPages() % 2).isZero();
        }
    }

    @Test
    @DisplayName("Leaves out evidence that cannot be posted, and posts the claim form and the rest")
    void shouldLeaveOutEvidenceThatCannotBePostedAndPostTheRest() throws IOException {
        when(featureToggleService.isEnabled(FeatureFlag.CLAIM_PACK_EVIDENCE)).thenReturn(true);
        DocumentEntity video = stored("doorbell.mp4", "video/mp4", mp4());
        DocumentEntity locked = stored("locked.pdf", "application/pdf", encryptedPdf());
        DocumentEntity corrupt = stored("broken.pdf", "application/pdf", "%PDF-1.7 not really".getBytes());
        DocumentEntity huge = stored("huge-scan.tiff", "image/tiff", "small stand-in".getBytes());
        storedSizes.put(huge.getDocumentId(), MAX_FILE_BYTES + 1);
        DocumentEntity gone = DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID())
            .fileName("deleted.pdf").build();
        DocumentEntity fine = stored("rent-statement.pdf", "application/pdf", embeddedPdfSaying("Rent statement"));

        Posted posted = send(List.of(accessCode, claimForm, video, locked, corrupt, huge, gone, fine),
            Set.of(video.getId(), locked.getId(), corrupt.getId(), huge.getId(), gone.getId(), fine.getId()));

        assertThat(posted.sent().omittedEvidence())
            .extracting(omitted -> omitted.document().getFileName(), OmittedEvidence::reason)
            .containsExactly(
                org.assertj.core.groups.Tuple.tuple("doorbell.mp4", OmittedEvidence.Reason.NOT_PRINTABLE),
                org.assertj.core.groups.Tuple.tuple("locked.pdf", OmittedEvidence.Reason.NOT_PRINTABLE),
                org.assertj.core.groups.Tuple.tuple("broken.pdf", OmittedEvidence.Reason.NOT_PRINTABLE),
                org.assertj.core.groups.Tuple.tuple("huge-scan.tiff", OmittedEvidence.Reason.FILE_TOO_LARGE),
                org.assertj.core.groups.Tuple.tuple("deleted.pdf", OmittedEvidence.Reason.NOT_FOUND));
        assertThat(downloaded).as("a file over the limit is never downloaded").doesNotContain(huge.getDocumentId());
        try (PDDocument letter = Loader.loadPDF(posted.letter())) {
            assertThat(pageTexts(letter)).contains("Claim form page 3", "Rent statement");
        }
    }

    @Test
    @DisplayName("Leaves out evidence that would take the letter over its size limit, and still posts later evidence")
    void shouldLeaveOutEvidenceOverTheLetterLimit() throws IOException {
        when(featureToggleService.isEnabled(FeatureFlag.CLAIM_PACK_EVIDENCE)).thenReturn(true);
        underTest.setMaxLetterBytes(3L * 1024 * 1024);
        DocumentEntity big = stored("big-photos.pdf", "application/pdf", noisePhotoPdf("Big photos", 1100));
        DocumentEntity small = stored("small.pdf", "application/pdf", embeddedPdfSaying("Small letter from tenant"));

        Posted posted = send(List.of(accessCode, claimForm, big, small), Set.of(big.getId(), small.getId()));

        assertThat(posted.sent().omittedEvidence()).singleElement().satisfies(omitted -> {
            assertThat(omitted.document()).isEqualTo(big);
            assertThat(omitted.reason()).isEqualTo(OmittedEvidence.Reason.LETTER_TOO_LARGE);
        });
        assertThat((long) posted.letter().length).isLessThanOrEqualTo(3L * 1024 * 1024);
        try (PDDocument letter = Loader.loadPDF(posted.letter())) {
            assertThat(pageTexts(letter)).contains("Small letter from tenant").doesNotContain("Big photos");
        }
    }

    @Test
    @DisplayName("Renders an uploaded PDF whose fonts are not embedded, which Xerox refuses; posts the rest as is")
    void shouldRenderAnUploadedPdfWithFontsXeroxCannotPrint() throws IOException {
        when(featureToggleService.isEnabled(FeatureFlag.CLAIM_PACK_EVIDENCE)).thenReturn(true);
        DocumentEntity unembedded = stored("scanner-output.pdf", "application/pdf", pdfSaying("Unembedded font"));
        DocumentEntity embedded = stored("word-export.pdf", "application/pdf", embeddedPdfSaying("Embedded font"));

        Posted posted = send(List.of(accessCode, claimForm, unembedded, embedded),
            Set.of(unembedded.getId(), embedded.getId()));

        assertThat(posted.sent().omittedEvidence()).isEmpty();
        try (PDDocument letter = Loader.loadPDF(posted.letter())) {
            List<String> pages = pageTexts(letter);
            // The page with the unembedded font is now an image: nothing for a printer to substitute.
            assertThat(pages).doesNotContain("Unembedded font").contains("Embedded font");
            int rendered = pages.indexOf("Embedded font") - 2;
            assertThat(letter.getPage(rendered).getResources().getXObjectNames()).isNotEmpty();
        }
        assertThat(BulkPrintLetterAssembler.allFontsEmbedded(pdfSaying("x"))).isFalse();
        assertThat(BulkPrintLetterAssembler.allFontsEmbedded(embeddedPdfSaying("x"))).isTrue();
    }

    @Test
    @DisplayName("Posts nothing when Docmosis is down, so the next sweep retries the whole pack")
    void shouldPostNothingWhenAConversionMayWorkLater() {
        when(featureToggleService.isEnabled(FeatureFlag.CLAIM_PACK_EVIDENCE)).thenReturn(true);
        docmosisDown.set(true);
        DocumentEntity statement = stored("statement.docx", DOCX, "docx".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> send(List.of(accessCode, claimForm, statement), Set.of(statement.getId())))
            .isInstanceOf(BulkPrintMergeException.class)
            .hasMessageContaining("will retry");
        verify(sendLetterApi, never()).sendLetter(any(), any(LetterV3.class));
    }

    private record Posted(SentLetter sent, byte[] letter) {
    }

    private Posted send(List<DocumentEntity> documents, Set<UUID> evidenceIds) {
        org.mockito.Mockito.clearInvocations(sendLetterApi);
        SentLetter sent = underTest.sendPack(pcsCase, defendant, LetterType.DEFENDANT_CLAIM_PACK, "Jane Doe", ADDRESS,
            documents, evidenceIds);
        ArgumentCaptor<LetterV3> letter = ArgumentCaptor.forClass(LetterV3.class);
        verify(sendLetterApi).sendLetter(any(), letter.capture());
        return new Posted(sent, Base64.getDecoder().decode(letter.getValue().documents.getFirst().content));
    }

    private DocumentEntity stored(String fileName, String contentType, byte[] content) {
        DocumentEntity document = DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID())
            .fileName(fileName).contentType(contentType).build();
        store.put(document.getDocumentId(), content);
        return document;
    }

    private static FeignException notFound() {
        Request request = Request.create(Request.HttpMethod.GET, "/cases/documents", Map.of(), null,
            StandardCharsets.UTF_8, null);
        return new FeignException.NotFound("not found", request, null, Map.of());
    }

    // Each page's content stream and resources, as drawn: what a printer receives, less object numbering.
    private static List<String> pageContents(byte[] pdf) throws IOException {
        List<String> pages = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(pdf)) {
            for (PDPage page : document.getPages()) {
                try (var contents = page.getContents()) {
                    pages.add(page.getMediaBox() + " " + java.util.HexFormat.of().formatHex(
                        java.security.MessageDigest.getInstance("SHA-256").digest(contents.readAllBytes())));
                } catch (java.security.NoSuchAlgorithmException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        return pages;
    }

    private static List<String> pageTexts(PDDocument document) throws IOException {
        List<String> texts = new ArrayList<>();
        PDFTextStripper stripper = new PDFTextStripper();
        for (int page = 1; page <= document.getNumberOfPages(); page++) {
            stripper.setStartPage(page);
            stripper.setEndPage(page);
            texts.add(stripper.getText(document).strip());
        }
        return texts;
    }

    private static byte[] pdfSaying(String text) {
        return pdf(List.of(text));
    }

    /** A PDF as Word or Acrobat makes one: its font is embedded. */
    private static byte[] embeddedPdfSaying(String text) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream contents = new PDPageContentStream(document, page)) {
                contents.beginText();
                contents.setFont(org.apache.pdfbox.pdmodel.font.PDType0Font.load(document,
                    PDDocument.class.getResourceAsStream(
                        "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf")), 12);
                contents.newLineAtOffset(72, 700);
                contents.showText(text);
                contents.endText();
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] pdfPages(String title, int pages) {
        List<String> texts = new ArrayList<>();
        for (int page = 1; page <= pages; page++) {
            texts.add(title + " page " + page);
        }
        return pdf(texts);
    }

    private static byte[] pdf(List<String> pageTexts) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (String text : pageTexts) {
                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                try (PDPageContentStream contents = new PDPageContentStream(document, page)) {
                    contents.beginText();
                    contents.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    contents.newLineAtOffset(72, 700);
                    contents.showText(text);
                    contents.endText();
                }
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // A page of text and a photo that cannot be compressed: about 3.6 MB for 1100 pixels square.
    private static byte[] noisePhotoPdf(String text, int pixels) throws IOException {
        BufferedImage noise = new BufferedImage(pixels, pixels, BufferedImage.TYPE_INT_RGB);
        java.util.Random random = new java.util.Random(9548);
        for (int y = 0; y < pixels; y++) {
            for (int x = 0; x < pixels; x++) {
                noise.setRGB(x, y, random.nextInt(0x1000000));
            }
        }
        try (PDDocument document = Loader.loadPDF(embeddedPdfSaying(text));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = document.getPage(0);
            try (PDPageContentStream contents = new PDPageContentStream(document, page,
                PDPageContentStream.AppendMode.APPEND, true)) {
                contents.drawImage(org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory
                    .createFromImage(document, noise), 72, 100, 450, 450);
            }
            document.save(out);
            return out.toByteArray();
        }
    }

    private static byte[] encryptedPdf() throws IOException {
        try (PDDocument document = Loader.loadPDF(pdfSaying("Secret")); ByteArrayOutputStream out =
            new ByteArrayOutputStream()) {
            document.protect(new StandardProtectionPolicy("owner", "user", new AccessPermission()));
            document.save(out);
            return out.toByteArray();
        }
    }

    private static byte[] mp4() {
        byte[] header = {0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'm', 'p', '4', '2', 0, 0, 0, 0,
            'i', 's', 'o', 'm', 'm', 'p', '4', '2'};
        byte[] content = new byte[4096];
        System.arraycopy(header, 0, content, 0, header.length);
        return content;
    }

    private static byte[] jpeg() throws IOException {
        BufferedImage image = new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(120, 140, 90));
        g.fillRect(0, 0, 800, 600);
        g.setColor(new Color(40, 40, 40));
        g.fillOval(200, 150, 400, 300);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", out);
        return out.toByteArray();
    }
}
