package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkit;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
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
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * A defendant claim pack with the claimant's evidence, built by the real SDK converter, against a 20 page limit.
 * Without evidence the pack is 8 pages: coversheet, claim form and the two blank forms, each padded to a sheet.
 */
@ExtendWith(MockitoExtension.class)
class ClaimPackEvidenceLimitTest {

    private static final int MAX_PAGES = 20;
    private static final int PAGES_WITHOUT_EVIDENCE = 8;

    @TempDir
    private Path tempDir;

    @Mock
    private CoversheetProvider coversheetProvider;
    @Mock
    private CoveringLetterProvider coveringLetterProvider;
    @Mock
    private LetterDocumentFetcher letterDocumentFetcher;
    @Mock
    private SendLetterApi sendLetterApi;
    @Mock
    private AuthTokenGenerator authTokenGenerator;
    @Mock
    private CaseReferenceFormatter caseReferenceFormatter;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private BlankClaimPackFormsProvider blankClaimPackFormsProvider;

    @Captor
    private ArgumentCaptor<LetterV3> letterCaptor;

    private BulkPrintService underTest;

    private final PcsCaseEntity pcsCase = PcsCaseEntity.builder().caseReference(1234567890123456L).build();
    private final PartyEntity defendant = PartyEntity.builder().id(UUID.randomUUID()).build();
    private final AddressUK address = AddressUK.builder()
        .addressLine1("1 High Street").postTown("London").postCode("W1 1AA").build();
    private final DocumentEntity claimForm = document("claim-form.pdf", null);

    @BeforeEach
    void setUp() throws IOException {
        underTest = new BulkPrintService(coversheetProvider, coveringLetterProvider, letterDocumentFetcher,
            new BulkPrintLetterAssembler(DocToolkit.builder().tempDirectory(tempDir).build()), new PdfMerger(),
            sendLetterApi, authTokenGenerator, caseReferenceFormatter, featureToggleService,
            blankClaimPackFormsProvider);
        ReflectionTestUtils.setField(underTest, "claimPackMaxPages", MAX_PAGES);
        lenient().when(featureToggleService.isEnabled(FeatureFlag.CLAIM_PACK_EVIDENCE)).thenReturn(true);
        when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseReferenceFormatter.formatCaseReferenceWithDashes(any())).thenReturn("1234-5678-9012-3456");
        when(coversheetProvider.render(any(), any(), any())).thenReturn(pdfOfPages(1));
        when(blankClaimPackFormsProvider.getBlankResponseForm()).thenReturn(pdfOfPages(1));
        when(blankClaimPackFormsProvider.getBlankCounterclaimForm()).thenReturn(pdfOfPages(1));
        when(sendLetterApi.sendLetter(eq("s2s"), any(LetterV3.class)))
            .thenReturn(new SendLetterResponse(UUID.randomUUID()));
        when(letterDocumentFetcher.fetchBytes(claimForm.getDocumentId())).thenReturn(pdfOfPages(1));
    }

    @Test
    @DisplayName("Sends the evidence when the pack stays within the page limit")
    void shouldSendEvidenceWithinThePageLimit() throws IOException {
        DocumentEntity statement = document("statement.pdf", null);
        when(letterDocumentFetcher.fetchBytes(statement.getDocumentId())).thenReturn(pdfOfPages(12));

        SentLetter sent = send(statement);

        assertThat(sent.leftOut()).isEmpty();
        assertThat(postedPages()).isEqualTo(MAX_PAGES);
    }

    @Test
    @DisplayName("Sends the pack without its evidence when the evidence takes it over the page limit")
    void shouldSendWithoutEvidenceOverThePageLimit() throws IOException {
        DocumentEntity statement = document("statement.pdf", null);
        when(letterDocumentFetcher.fetchBytes(statement.getDocumentId())).thenReturn(pdfOfPages(13));

        SentLetter sent = send(statement);

        assertThat(sent.leftOut()).containsExactly(statement);
        assertThat(postedPages()).isEqualTo(PAGES_WITHOUT_EVIDENCE);
    }

    @Test
    @DisplayName("Sends the pack without evidence stored over the letter size cap, never downloading it")
    void shouldSendWithoutOversizeEvidenceWithoutDownloadingIt() throws IOException {
        DocumentEntity photos = document("photos.pdf", BulkPrintLetterAssembler.MAX_LETTER_BYTES + 1);

        SentLetter sent = send(photos);

        assertThat(sent.leftOut()).containsExactly(photos);
        assertThat(postedPages()).isEqualTo(PAGES_WITHOUT_EVIDENCE);
        verify(letterDocumentFetcher, never()).fetchBytes(photos.getDocumentId());
    }

    @Test
    @DisplayName("Sends the pack without evidence that cannot be printed")
    void shouldSendWithoutEvidenceThatCannotBePrinted() throws IOException {
        DocumentEntity corrupt = document("statement.pdf", null);
        when(letterDocumentFetcher.fetchBytes(corrupt.getDocumentId())).thenReturn("%PDF-1.7 not a pdf".getBytes());

        SentLetter sent = send(corrupt);

        assertThat(sent.leftOut()).containsExactly(corrupt);
        assertThat(postedPages()).isEqualTo(PAGES_WITHOUT_EVIDENCE);
    }

    @Test
    @DisplayName("Prints the claimant's converted evidence in greyscale")
    void shouldPrintConvertedEvidenceInGreyscale() throws IOException {
        DocumentEntity photo = DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID())
            .fileName("photo.png").contentType("image/png").build();
        when(letterDocumentFetcher.fetchBytes(photo.getDocumentId())).thenReturn(png());

        send(photo);

        // Coversheet and claim form, each padded to a sheet, then the photo.
        assertThat(postedImageColourSpaces(4)).containsExactly("DeviceGray");
    }

    private SentLetter send(DocumentEntity evidence) {
        return underTest.sendPack(pcsCase, defendant, LetterType.DEFENDANT_CLAIM_PACK, "Jane Doe", address,
            List.of(claimForm, evidence), List.of(evidence));
    }

    private int postedPages() throws IOException {
        verify(sendLetterApi).sendLetter(eq("s2s"), letterCaptor.capture());
        byte[] pdf = Base64.getDecoder().decode(letterCaptor.getValue().documents.getFirst().content);
        try (PDDocument letter = Loader.loadPDF(pdf)) {
            return letter.getNumberOfPages();
        }
    }

    private List<String> postedImageColourSpaces(int pageIndex) throws IOException {
        verify(sendLetterApi).sendLetter(eq("s2s"), letterCaptor.capture());
        byte[] pdf = Base64.getDecoder().decode(letterCaptor.getValue().documents.getFirst().content);
        try (PDDocument letter = Loader.loadPDF(pdf)) {
            PDResources resources = letter.getPage(pageIndex).getResources();
            List<String> colourSpaces = new ArrayList<>();
            for (COSName name : resources.getXObjectNames()) {
                if (resources.getXObject(name) instanceof PDImageXObject image) {
                    colourSpaces.add(image.getColorSpace().getName());
                }
            }
            return colourSpaces;
        }
    }

    private static byte[] png() throws IOException {
        BufferedImage image = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.RED);
        graphics.fillRect(0, 0, 200, 100);
        graphics.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private static DocumentEntity document(String fileName, Long size) {
        return DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID())
            .fileName(fileName).contentType("application/pdf").size(size).build();
    }

    private static byte[] pdfOfPages(int pages) throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int i = 0; i < pages; i++) {
                document.addPage(new PDPage(PDRectangle.A4));
            }
            document.save(out);
            return out.toByteArray();
        }
    }
}
