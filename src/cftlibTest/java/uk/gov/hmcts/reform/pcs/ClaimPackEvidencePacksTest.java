package uk.gov.hmcts.reform.pcs;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.stubbing.StubMapping;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.jose4j.base64url.Base64;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.idam.client.IdamClient;
import uk.gov.hmcts.reform.pcs.bulkprint.MockSendLetterServer;
import uk.gov.hmcts.reform.pcs.bulkprint.model.Letter;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.FailureReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDetails;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.client.TestingSupportClient;
import uk.gov.hmcts.reform.pcs.service.CaseCreationService;
import uk.gov.hmcts.reform.pcs.service.CaseDocumentService;
import uk.gov.hmcts.reform.pcs.service.DocumentServiceStubs;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.rse.ccd.lib.test.CftlibTest;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterType.DEFENDANT_CLAIM_PACK;
import static uk.gov.hmcts.reform.pcs.ccd.task.BulkPrintScheduledTask.BULK_PRINT_TASK_NAME;

/**
 * HDPI-9548 end to end: a claim with supporting evidence is made, paid and issued, the nightly bulk print sweep runs,
 * and the letters posted to Send Letter are read back. With claim pack evidence off, as in Live today, the
 * defendants' packs carry no evidence. With it on, each defendant's pack carries the evidence after the claim form;
 * when any evidence cannot be posted (here a video), the packs are held for staff rather than posted without it.
 * Every posted letter is written to {@code build/cftlib-packs} for inspection.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ClaimPackEvidencePacksTest extends CftlibTest {

    @Autowired
    private IdamClient idamClient;
    @Autowired
    private CaseCreationService caseCreationService;
    @Autowired
    private CaseDocumentService caseDocumentService;
    @Autowired
    private DocumentServiceStubs documentServiceStubs;
    @Autowired
    private TestingSupportClient testingSupportClient;
    @Autowired
    private MockSendLetterServer mockSendLetterServer;
    @Autowired
    private WireMockServer wireMockServer;
    @Autowired
    private PcsCaseRepository pcsCaseRepository;
    @Autowired
    private ClaimActivityLogRepository claimActivityLogRepository;
    @Autowired
    private ObjectMapper objectMapper;

    private String solicitorToken;

    @BeforeAll
    void setup() {
        solicitorToken = idamClient.getAccessToken("pcs-solicitor1@test.com", "password");
    }

    @Test
    void postsTheClaimantsEvidenceWithEachDefendantsClaimPack() throws Exception {
        boolean evidenceOn = evidenceOn();
        List<StubMapping> stubs = new ArrayList<>();
        Upload notice = upload(stubs, "section-8-notice.pdf", "application/pdf",
            pdfSaying("CFTLIB EVIDENCE: Section 8 notice"), null);
        Upload photo = upload(stubs, "damp-in-bedroom.jpg", "image/jpeg", photo(), null);
        Upload statement = upload(stubs, "witness-statement.docx",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "PK docx".getBytes(), null);
        stubDocmosisConvert(stubs);
        Instant testStart = Instant.now();
        try {
            long caseReference = issueAndSweep(stubs, List.of(notice, photo, statement));

            List<Letter> letters = mockSendLetterServer.getSentLetters(caseReference, DEFENDANT_CLAIM_PACK,
                testStart, 2);
            assertThat(letters).hasSize(2);
            Path out = Files.createDirectories(Path.of("build", "cftlib-packs"));
            for (Letter letter : letters) {
                byte[] pdf = Base64.decode(letter.documents.getFirst().content);
                String recipient = letter.additionalData.getRecipients().getFirst().replace(' ', '-');
                Files.write(out.resolve(caseReference + "-" + recipient + (evidenceOn ? "-evidence-on" : "-live")
                    + ".pdf"), pdf);
                try (PDDocument document = Loader.loadPDF(pdf)) {
                    String text = new PDFTextStripper().getText(document);
                    assertThat(text).as("the claim form always goes").contains("CV-PCS-CLM-ENG-Claim-Pack.docx");
                    if (evidenceOn) {
                        // Each piece of evidence starts and ends a sheet; send-letter pads a pack without it.
                        assertThat(document.getNumberOfPages() % 2).as("whole sheets for duplex").isZero();
                        assertThat(text.indexOf("CFTLIB EVIDENCE: Section 8 notice"))
                            .as("evidence after the claim form")
                            .isGreaterThan(text.lastIndexOf("CV-PCS-CLM-ENG-Claim-Pack.docx"));
                        // The photo and the Word statement (converted by Docmosis) are rendered pages.
                        assertThat(renderedPages(document)).as("the photo and the statement").isGreaterThanOrEqualTo(2);
                    } else {
                        assertThat(text).as("Live today: no evidence").doesNotContain("CFTLIB EVIDENCE");
                        assertThat(renderedPages(document)).as("Live today: no photo").isZero();
                    }
                }
            }
        } finally {
            stubs.forEach(documentServiceStubs::remove);
        }
    }

    @Test
    void holdsEachDefendantsPackWhenTheEvidenceCannotBePosted() throws Exception {
        boolean evidenceOn = evidenceOn();
        List<StubMapping> stubs = new ArrayList<>();
        Upload notice = upload(stubs, "section-8-notice.pdf", "application/pdf",
            pdfSaying("CFTLIB EVIDENCE: Section 8 notice"), null);
        Upload video = upload(stubs, "doorbell.mp4", "video/mp4", mp4(), null);
        Instant testStart = Instant.now();
        try {
            long caseReference = issueAndSweep(stubs, List.of(notice, video));

            if (evidenceOn) {
                // Held, not posted without the video: a terminal failure per defendant, for staff.
                UUID caseId = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow().getId();
                await().atMost(Duration.ofMinutes(2)).untilAsserted(() ->
                    assertThat(heldPacks(caseId)).hasSize(2).allSatisfy(details -> {
                        assertThat(details.failureReason()).isEqualTo(FailureReason.EVIDENCE_NOT_POSTABLE);
                        assertThat(details.terminal()).isTrue();
                    }));
                assertThat(mockSendLetterServer.countSentLetters(caseReference, DEFENDANT_CLAIM_PACK, testStart))
                    .isZero();
            } else {
                // Live today: the pack goes, without any evidence.
                assertThat(mockSendLetterServer.getSentLetters(caseReference, DEFENDANT_CLAIM_PACK, testStart, 2))
                    .hasSize(2);
            }
        } finally {
            stubs.forEach(documentServiceStubs::remove);
        }
    }

    private static boolean evidenceOn() {
        return FeatureFlag.CLAIM_PACK_EVIDENCE.defaultValue() || FeatureFlag.BULK_PRINT_2.defaultValue();
    }

    /** An English claim with these uploads as its evidence, issued and paid; then the nightly sweep. */
    private long issueAndSweep(List<StubMapping> stubs, List<Upload> uploads) {
        long caseReference = caseCreationService.createAndIssueCaseWithEvidence(solicitorToken,
            uploads.stream().map(Upload::document).toList());
        List<UUID> packDocuments = new ArrayList<>(
            caseDocumentService.waitForDocumentIds(caseReference, DocumentType.CLAIM, 1));
        packDocuments.addAll(
            caseDocumentService.waitForDocumentIds(caseReference, DocumentType.DEFENDANT_ACCESS_CODE, 2));
        packDocuments.forEach(id -> stubs.add(documentServiceStubs.attachToCase(id, caseReference)));
        uploads.forEach(upload -> stubs.add(attach(upload, caseReference)));
        testingSupportClient.executeFutureDbSchedulerTasks(BULK_PRINT_TASK_NAME, Duration.ofDays(2));
        return caseReference;
    }

    private void stubDocmosisConvert(List<StubMapping> stubs) {
        stubs.add(wireMockServer.stubFor(post(urlPathEqualTo("/rs/convert")).atPriority(1)
            .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/pdf")
                .withBody(pdfSaying("CFTLIB EVIDENCE: witness statement, converted by Docmosis")))));
    }

    private List<PackDetails> heldPacks(UUID caseId) throws IOException {
        List<PackDetails> held = new ArrayList<>();
        for (var row : claimActivityLogRepository.findAllByPcsCase_Id(caseId)) {
            if (row.getActivityType() == ClaimActivityType.PACK_FAILED && row.getDetails() != null) {
                held.add(objectMapper.readValue(row.getDetails(), PackDetails.class));
            }
        }
        return held;
    }

    private record Upload(Document document, UUID id, String fileName, String mimeType, long size,
                          StubMapping binary) {
    }

    /** An upload in the stand-in document store: its bytes, and its size as the store reports it. */
    private Upload upload(List<StubMapping> stubs, String fileName, String mimeType, byte[] content, Long size) {
        UUID id = UUID.randomUUID();
        String url = wireMockServer.baseUrl() + "/documents/" + id;
        StubMapping binary = wireMockServer.stubFor(get(urlPathEqualTo("/documents/" + id + "/binary")).atPriority(1)
            .willReturn(aResponse().withStatus(200).withHeader("Content-Type", mimeType)
                .withHeader("OriginalFileName", fileName).withBody(content)));
        stubs.add(binary);
        return new Upload(Document.builder().url(url).binaryUrl(url + "/binary").filename(fileName).build(), id,
            fileName, mimeType, size == null ? content.length : size, binary);
    }

    /** The upload's metadata once CCD has attached it to the case, which CDAM checks before serving it. */
    private StubMapping attach(Upload upload, long caseReference) {
        String url = wireMockServer.baseUrl() + "/documents/" + upload.id();
        return wireMockServer.stubFor(get(urlPathEqualTo("/documents/" + upload.id())).atPriority(1)
            .willReturn(okJson("""
                {
                  "originalDocumentName": "%s",
                  "mimeType": "%s",
                  "size": %d,
                  "_links": { "self": { "href": "%s" }, "binary": { "href": "%s/binary" } },
                  "metadata": { "case_id": "%d", "case_type_id": "PCS", "jurisdiction": "PCS" }
                }
                """.formatted(upload.fileName(), upload.mimeType(), upload.size(), url, url, caseReference))));
    }

    /** Pages carrying a page-sized image: a photo or a rendered page, as opposed to logos on the forms. */
    private static int renderedPages(PDDocument document) throws IOException {
        int pages = 0;
        for (PDPage page : document.getPages()) {
            if (page.getResources() == null) {
                continue;
            }
            for (var name : page.getResources().getXObjectNames()) {
                if (page.getResources().getXObject(name) instanceof PDImageXObject image && image.getWidth() >= 1000) {
                    pages++;
                    break;
                }
            }
        }
        return pages;
    }

    private static byte[] pdfSaying(String text) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream contents = new PDPageContentStream(document, page)) {
                contents.beginText();
                // Embedded, as Word and Acrobat embed fonts: such a PDF is posted as it is.
                contents.setFont(PDType0Font.load(document, PDDocument.class.getResourceAsStream(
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

    private static byte[] photo() throws IOException {
        BufferedImage image = new BufferedImage(3024, 4032, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setPaint(new java.awt.GradientPaint(0, 0, new Color(200, 190, 170), 3024, 4032, new Color(60, 70, 50)));
        g.fillRect(0, 0, 3024, 4032);
        g.setColor(new Color(40, 45, 30));
        g.fillOval(800, 1200, 1400, 900);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", out);
        return out.toByteArray();
    }

    private static byte[] mp4() {
        byte[] content = new byte[64 * 1024];
        byte[] header = {0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'm', 'p', '4', '2', 0, 0, 0, 0,
            'i', 's', 'o', 'm', 'm', 'p', '4', '2'};
        System.arraycopy(header, 0, content, 0, header.length);
        return content;
    }
}
