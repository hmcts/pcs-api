package uk.gov.hmcts.reform.pcs.paperscan.review;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalRejectionException;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanFieldMapper;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanPrefillService;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanReviewService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityStatus;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaperClaimReviewServiceTest {

    private static final long CASE_REFERENCE = 1797509120257899L;
    private static final UUID DOCUMENT_ID = UUID.fromString("6b5c7c0e-6a6a-4a52-9f0a-1f3f5a2b9d11");

    private final ObjectMapper objectMapper = new JacksonConfiguration().getMapper();
    private final ScanFieldMapper scanFieldMapper = new ScanFieldMapper();

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private PaperScanService paperScanService;
    @Mock
    private EligibilityService eligibilityService;
    @Mock
    private PaperClaimReviewValidator validator;
    @Mock
    private ScanReviewService scanReviewService;

    private PaperClaimReviewService underTest;
    private final PcsCaseEntity pcsCase = new PcsCaseEntity();

    @BeforeEach
    void setUp() {
        underTest = new PaperClaimReviewService(pcsCaseService, paperScanService,
                                                new ScanPrefillService(eligibilityService, new MoneyFormatter()),
                                                new PaperClaimAnswersMapper(), validator, scanReviewService);
        lenient().when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCase);
    }

    @Test
    void shouldStartWithTheScanItsFieldsRegionsAndThePrefilledAnswers() throws IOException {
        // Given
        when(eligibilityService.checkEligibility(any(), any())).thenReturn(
            EligibilityResult.builder().status(EligibilityStatus.ELIGIBLE)
                .legislativeCountry(LegislativeCountry.ENGLAND).build());
        when(paperScanService.snapshotOf(pcsCase)).thenReturn(Optional.of(snapshot(PaperScanStatus.EXTRACTED)));

        // When
        PaperClaimReviewStart start = underTest.start(CASE_REFERENCE);

        // Then
        JsonNode json = objectMapper.valueToTree(start);
        assertThat(json.path("caseReference").asText()).isEqualTo("1797509120257899");
        assertThat(json.path("scan").path("documentId").asText()).isEqualTo(DOCUMENT_ID.toString());
        assertThat(json.path("scan").path("fileName").asText()).isEqualTo("paper-claim-N5-N119.pdf");
        assertThat(json.path("scan").path("pages")).isNotEmpty();
        assertThat(json.path("extraction").path("status").asText()).isEqualTo("EXTRACTED");
        assertThat(json.path("fields")).extracting(field -> field.path("key").asText())
            .containsExactly(java.util.Arrays.stream(ScanField.values()).map(Enum::name).toArray(String[]::new));
        JsonNode address = field(json, "PROPERTY_ADDRESS");
        assertThat(address.path("regions")).isNotEmpty();
        assertThat(address.path("answers").get(0).asText()).isEqualTo("propertyAddress");
        assertThat(json.path("answers").path("legislativeCountry").asText()).isEqualTo("ENGLAND");
        assertThat(json.path("answers").path("claimantName").asText()).isEqualTo("Priya Raman and Dev Raman");
        assertThat(json.path("answers").path("rent").path("amount").asText()).isEqualTo("650.00");
        assertThat(json.path("answers").path("rent").path("frequency").asText()).isEqualTo("MONTHLY");
        assertThat(json.path("answers").path("dailyRate").path("onForm").asText()).isEqualTo("21.37");
        assertThat(json.path("answers").path("dailyRate").path("amended").asText()).isEqualTo("21.37");
        assertThat(json.path("answers").path("tenancy").path("startDate").asText()).isEqualTo("2019-03-01");
        assertThat(json.path("options").path("claimantTypes").path("ENGLAND")).isNotEmpty();
        assertThat(json.path("options").path("dailyRentDivisors").path("MONTHLY").decimalValue())
            .isEqualByComparingTo("30.44");
    }

    @Test
    void shouldStartAFailedScanWithNoFieldsAndEmptyAnswers() {
        // Given
        PaperScanSnapshot failed = new PaperScanSnapshot(PaperScanStatus.FAILED, "url", "InvalidContent: corrupt",
            DOCUMENT_ID, "url", "binary", "scan.pdf", "statementsOfCase", List.of(), Instant.now(), List.of());
        when(paperScanService.snapshotOf(pcsCase)).thenReturn(Optional.of(failed));

        // When
        PaperClaimReviewStart start = underTest.start(CASE_REFERENCE);

        // Then
        assertThat(start.extraction().status()).isEqualTo("FAILED");
        assertThat(start.extraction().failureReason()).isEqualTo("InvalidContent: corrupt");
        assertThat(start.fields()).isEmpty();
        assertThat(start.answers().defendants()).isEmpty();
    }

    @Test
    void shouldRefuseToStartWhenTheCaseHasNoScan() {
        // Given
        when(paperScanService.snapshotOf(pcsCase)).thenReturn(Optional.empty());

        // When / Then
        assertThatThrownBy(() -> underTest.start(CASE_REFERENCE)).isInstanceOf(ExternalRejectionException.class)
            .hasMessageContaining("not created from a paper claim");
    }

    @Test
    void shouldRefuseToStartWhileTheScanIsStillBeingRead() throws IOException {
        // Given
        when(paperScanService.snapshotOf(pcsCase)).thenReturn(Optional.of(snapshot(
            PaperScanStatus.EXTRACTION_SUBMITTED)));

        // When / Then
        assertThatThrownBy(() -> underTest.start(CASE_REFERENCE)).isInstanceOf(ExternalRejectionException.class)
            .hasMessageContaining("The scan is still being read. Try again in a minute.");
    }

    @Test
    void shouldRefuseToStartAClaimThatWasAlreadyReviewed() throws IOException {
        // Given
        when(paperScanService.snapshotOf(pcsCase)).thenReturn(Optional.of(snapshot(PaperScanStatus.REVIEWED)));

        // When / Then
        assertThatThrownBy(() -> underTest.start(CASE_REFERENCE)).isInstanceOf(ExternalRejectionException.class)
            .hasMessageContaining("This claim has already been reviewed");
    }

    @Test
    void shouldGiveTheReasonsAndSaveNothingWhenTheAnswersAreInvalid() {
        // Given
        PaperClaimReviewRequest request = new PaperClaimReviewRequest(null, null, null, null, null, null, null, null,
                                                                      null);
        when(validator.validate(request)).thenReturn(List.of("Enter the property address."));

        // When
        List<String> errors = underTest.submit(CASE_REFERENCE, request);

        // Then
        assertThat(errors).containsExactly("Enter the property address.");
        verify(scanReviewService, never()).applyReviewedClaim(any(Long.class), any(PCSCase.class));
    }

    @Test
    void shouldSaveTheClaimFromValidAnswers() {
        // Given
        PaperClaimReviewRequest request = validRequest();
        when(validator.validate(request)).thenReturn(List.of());
        when(scanReviewService.applyReviewedClaim(any(Long.class), any(PCSCase.class))).thenReturn(true);

        // When
        List<String> errors = underTest.submit(CASE_REFERENCE, request);

        // Then
        assertThat(errors).isEmpty();
        verify(scanReviewService).applyReviewedClaim(any(Long.class), any(PCSCase.class));
    }

    @Test
    void shouldRefuseValidAnswersForAClaimThatWasReviewedMeanwhile() {
        // Given
        PaperClaimReviewRequest request = validRequest();
        when(validator.validate(request)).thenReturn(List.of());
        when(scanReviewService.applyReviewedClaim(any(Long.class), any(PCSCase.class))).thenReturn(false);

        // When / Then
        assertThat(underTest.submit(CASE_REFERENCE, request)).containsExactly("This claim has already been reviewed");
    }

    static PaperClaimReviewRequest validRequest() {
        return new PaperClaimReviewRequest(
            new PaperClaimReviewRequest.Address("14 Acacia Avenue", "", "", "Manchester", "", "M21 9TB"),
            "ENGLAND", "Priya Raman", "PRIVATE_LANDLORD",
            List.of(new PaperClaimReviewRequest.Defendant(true, "Tomasz", "Kowalski", true, true, null)),
            new PaperClaimReviewRequest.Tenancy("ASSURED_TENANCY", null, null, null, "2019-03-01"),
            new PaperClaimReviewRequest.Rent("650.00", "MONTHLY", null, null),
            new PaperClaimReviewRequest.DailyRate("21.37", true, null),
            "1250.50");
    }

    private static JsonNode field(JsonNode json, String key) {
        for (JsonNode field : json.path("fields")) {
            if (key.equals(field.path("key").asText())) {
                return field;
            }
        }
        throw new AssertionError("No field " + key);
    }

    private PaperScanSnapshot snapshot(PaperScanStatus status) throws IOException {
        JsonNode node = objectMapper.readTree(new File("wiremock/__files/document-intelligence/n5-n119-filled.json"))
            .path("analyzeResult");
        AnalyzeResult result = objectMapper.treeToValue(node, AnalyzeResult.class);
        List<ExtractedField> fields = scanFieldMapper.map(result);
        List<ScanPage> pages = scanFieldMapper.pages(result);
        return new PaperScanSnapshot(status, "url", null, DOCUMENT_ID, "http://dm/documents/" + DOCUMENT_ID,
                                     "http://dm/documents/" + DOCUMENT_ID + "/binary", "paper-claim-N5-N119.pdf",
                                     "statementsOfCase", fields, Instant.now(), pages);
    }
}
