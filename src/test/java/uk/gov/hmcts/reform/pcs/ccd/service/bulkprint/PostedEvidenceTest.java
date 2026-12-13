package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkit;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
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

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * A defendant claim pack built by the real SDK converter, keeping its evidence: what is kept is exactly the evidence
 * pages posted, and nothing else of the letter, such as the access code letter, is ever in it.
 */
@ExtendWith(MockitoExtension.class)
class PostedEvidenceTest {

    private static final String ACCESS_CODE = "ABCD1234EFGH";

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
    @Mock
    private PostedEvidenceStore postedEvidenceStore;

    private BulkPrintService underTest;

    private final PcsCaseEntity pcsCase = PcsCaseEntity.builder().caseReference(1234567890123456L).build();
    private final PartyEntity defendant = PartyEntity.builder().id(UUID.randomUUID()).build();
    private final AddressUK address = AddressUK.builder()
        .addressLine1("1 High Street").postTown("London").postCode("W1 1AA").build();
    private final DocumentEntity accessCode = document("access-code.pdf", DocumentType.DEFENDANT_ACCESS_CODE);
    private final DocumentEntity claimForm = document("claim-form.pdf", DocumentType.CLAIM);
    private final DocumentEntity rentStatement = document("rent-statement.pdf", DocumentType.RENT_STATEMENT);
    private final DocumentEntity tenancyAgreement = document("tenancy.pdf", DocumentType.TENANCY_AGREEMENT);

    @BeforeEach
    void setUp() throws IOException {
        underTest = new BulkPrintService(coversheetProvider, coveringLetterProvider, letterDocumentFetcher,
            new BulkPrintLetterAssembler(DocToolkit.builder().tempDirectory(tempDir).build()), new PdfMerger(),
            sendLetterApi, authTokenGenerator, caseReferenceFormatter, featureToggleService,
            blankClaimPackFormsProvider, postedEvidenceStore);
        lenient().when(featureToggleService.isEnabled(any())).thenReturn(false);
        lenient().when(featureToggleService.isEnabled(FeatureFlag.CLAIM_PACK_EVIDENCE)).thenReturn(true);
        lenient().when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseReferenceFormatter.formatCaseReferenceWithDashes(any())).thenReturn("1234-5678-9012-3456");
        when(coversheetProvider.render(any(), any(), any())).thenReturn(pdfSaying("Jane Doe, 1 High Street"));
        when(blankClaimPackFormsProvider.getBlankResponseForm()).thenReturn(pdfSaying("Blank defence form"));
        when(blankClaimPackFormsProvider.getBlankCounterclaimForm()).thenReturn(pdfSaying("Blank counterclaim"));
        lenient().when(sendLetterApi.sendLetter(eq("s2s"), any(LetterV3.class)))
            .thenReturn(new SendLetterResponse(UUID.randomUUID()));
        when(letterDocumentFetcher.fetchBytes(accessCode.getDocumentId()))
            .thenReturn(pdfSaying("Your access code is " + ACCESS_CODE));
        when(letterDocumentFetcher.fetchBytes(claimForm.getDocumentId())).thenReturn(pdfSaying("Claim form"));
        lenient().when(letterDocumentFetcher.fetchBytes(rentStatement.getDocumentId()))
            .thenReturn(pdfSaying("Rent statement"));
        lenient().when(letterDocumentFetcher.fetchBytes(tenancyAgreement.getDocumentId()))
            .thenReturn(pdfSaying("Tenancy agreement"));
    }

    @Test
    @DisplayName("Keeps the evidence pages exactly as posted, and nothing else of the letter")
    void shouldKeepOnlyTheEvidenceAsPosted() throws IOException {
        when(postedEvidenceStore.store(anyLong(), any(), any(), any())).thenReturn(postedEvidence());

        SentLetter sent = send();

        ArgumentCaptor<byte[]> letter = ArgumentCaptor.forClass(byte[].class);
        ArgumentCaptor<byte[]> kept = ArgumentCaptor.forClass(byte[].class);
        verify(postedEvidenceStore).store(eq(1234567890123456L), eq(LetterType.DEFENDANT_CLAIM_PACK),
            letter.capture(), kept.capture());
        assertThat(letter.getValue()).isEqualTo(posted());
        assertThat(sent.postedEvidence()).isEqualTo(postedEvidence());

        List<String> postedPages = pages(letter.getValue());
        List<String> keptPages = pages(kept.getValue());
        // Coversheet, access code letter and claim form, each on its own sheet, then the kept evidence page for
        // page, then the blank forms.
        assertThat(postedPages.get(0)).contains("Jane Doe, 1 High Street");
        assertThat(postedPages.get(2)).contains(ACCESS_CODE);
        assertThat(postedPages.get(4)).contains("Claim form");
        assertThat(postedPages.subList(6, 6 + keptPages.size())).isEqualTo(keptPages);
        assertThat(postedPages.get(6 + keptPages.size())).contains("Blank defence form");
        assertThat(String.join("\n", keptPages))
            .contains("Rent statement", "Tenancy agreement")
            .doesNotContain(ACCESS_CODE)
            .doesNotContain("Jane Doe")
            .doesNotContain("Claim form")
            .doesNotContain("Blank");
    }

    @Test
    @DisplayName("Lays the letter out as one call over all its documents would")
    void shouldPostTheSamePagesAsTheLetterBuiltInOneCall() throws IOException {
        when(postedEvidenceStore.store(anyLong(), any(), any(), any())).thenReturn(postedEvidence());
        send();
        final List<String> posted = pages(posted());

        List<BulkPrintLetterAssembler.LetterDocument> all = new ArrayList<>();
        for (DocumentEntity document : List.of(accessCode, claimForm, rentStatement, tenancyAgreement)) {
            all.add(new BulkPrintLetterAssembler.LetterDocument(document.getFileName(), document.getContentType(),
                letterDocumentFetcher.fetchBytes(document.getDocumentId())));
        }
        all.add(new BulkPrintLetterAssembler.LetterDocument("blank-response.pdf", "application/pdf",
            blankClaimPackFormsProvider.getBlankResponseForm()));
        all.add(new BulkPrintLetterAssembler.LetterDocument("blank-counterclaim.pdf", "application/pdf",
            blankClaimPackFormsProvider.getBlankCounterclaimForm()));
        byte[] inOneCall = new BulkPrintLetterAssembler(DocToolkit.builder().tempDirectory(tempDir).build())
            .assemble("CPD-01-IN1 1234-5678-9012-3456", pdfSaying("Jane Doe, 1 High Street"), all);

        assertThat(posted).isEqualTo(pages(inOneCall));
    }

    @Test
    @DisplayName("Posts nothing when the evidence cannot be stored")
    void shouldPostNothingWhenTheEvidenceCannotBeStored() {
        when(postedEvidenceStore.store(anyLong(), any(), any(), any()))
            .thenThrow(new IllegalStateException("CDAM unavailable"));

        assertThatThrownBy(this::send).hasMessage("CDAM unavailable");

        verify(sendLetterApi, never()).sendLetter(any(), any(LetterV3.class));
    }

    @Test
    @DisplayName("Stores the evidence before Send Letter is asked to post the letter")
    void shouldStoreTheEvidenceBeforePosting() {
        when(postedEvidenceStore.store(anyLong(), any(), any(), any())).thenReturn(postedEvidence());

        send();

        InOrder order = inOrder(postedEvidenceStore, sendLetterApi);
        order.verify(postedEvidenceStore).store(anyLong(), any(), any(), any());
        order.verify(sendLetterApi).sendLetter(eq("s2s"), any(LetterV3.class));
    }

    @Test
    @DisplayName("Keeps nothing when the pack carries no evidence")
    void shouldKeepNothingWithoutEvidence() {
        SentLetter sent = underTest.sendPack(pcsCase, defendant, LetterType.DEFENDANT_CLAIM_PACK, "Jane Doe",
            address, List.of(accessCode, claimForm), List.of());

        assertThat(sent.postedEvidence()).isNull();
        verify(postedEvidenceStore, never()).store(anyLong(), any(), any(), any());
    }

    @Test
    @DisplayName("Fits evidence PDFs onto A4 portrait clear of the edges, without rendering them")
    void shouldFitEvidencePdfsClearOfTheEdges() throws IOException {
        when(postedEvidenceStore.store(anyLong(), any(), any(), any())).thenReturn(postedEvidence());
        when(letterDocumentFetcher.fetchBytes(tenancyAgreement.getDocumentId())).thenReturn(blackLandscapePage());

        send();

        List<String> postedPages = pages(posted());
        // Coversheet, access code letter and claim form on a sheet each, then the rent statement on its own sheet.
        int black = 8;
        try (PDDocument letter = Loader.loadPDF(posted())) {
            PDPage page = letter.getPage(black);
            assertThat(page.getMediaBox().getWidth()).isCloseTo(PDRectangle.A4.getWidth(), within(1f));
            assertThat(page.getMediaBox().getHeight()).isCloseTo(PDRectangle.A4.getHeight(), within(1f));
            BufferedImage image = new PDFRenderer(letter).renderImage(black, 1f, ImageType.GRAY);
            // 19 mm at 72 dpi: the 20 mm margin, less a point for anti-aliasing.
            int band = Math.round(19 / 25.4f * 72);
            assertThat(darkPixelsWithin(image, band)).isZero();
            // The page itself is still there, shrunk inside the margin.
            assertThat(darkPixelsWithin(image, image.getWidth())).isPositive();
        }
        // Still text, not an image of it.
        assertThat(postedPages).contains("Rent statement");
    }

    // Dark pixels within band pixels of the page's edges.
    private static int darkPixelsWithin(BufferedImage image, int band) {
        int dark = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                boolean inBand = x < band || y < band || x >= image.getWidth() - band || y >= image.getHeight() - band;
                if (inBand && (image.getRaster().getSample(x, y, 0) < 128)) {
                    dark++;
                }
            }
        }
        return dark;
    }

    private static byte[] blackLandscapePage() throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDRectangle landscape = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
            PDPage page = new PDPage(landscape);
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.addRect(0, 0, landscape.getWidth(), landscape.getHeight());
                content.fill();
            }
            document.save(out);
            return out.toByteArray();
        }
    }

    private SentLetter send() {
        return underTest.sendPack(pcsCase, defendant, LetterType.DEFENDANT_CLAIM_PACK, "Jane Doe", address,
            List.of(accessCode, claimForm, rentStatement, tenancyAgreement), List.of(rentStatement, tenancyAgreement));
    }

    private byte[] posted() {
        ArgumentCaptor<LetterV3> letter = ArgumentCaptor.forClass(LetterV3.class);
        verify(sendLetterApi, atLeastOnce()).sendLetter(eq("s2s"), letter.capture());
        return Base64.getDecoder().decode(letter.getValue().documents.getFirst().content);
    }

    private static PostedEvidence postedEvidence() {
        return new PostedEvidence(UUID.fromString("00000000-0000-0000-0000-000000000001"), "url", "binary",
            "CPD-01-IN1-evidence.pdf", 1L, "a".repeat(64), "b".repeat(64));
    }

    private static List<String> pages(byte[] pdf) throws IOException {
        List<String> pages = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper();
            for (int page = 1; page <= document.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                pages.add(stripper.getText(document).strip());
            }
        }
        return pages;
    }

    private static DocumentEntity document(String fileName, DocumentType type) {
        return DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID())
            .fileName(fileName).contentType("application/pdf").type(type).build();
    }

    private static byte[] pdfSaying(String text) throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(100, 700);
                content.showText(text);
                content.endText();
            }
            document.save(out);
            return out.toByteArray();
        }
    }
}
