package uk.gov.hmcts.reform.pcs.paperscan;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.Form;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanRegion;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Address;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.DailyRate;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Defendant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Rent;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Tenancy;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewService;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService.AnswersOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Makes a case from the answers saved on a scan against a real database, so that the claim, its parties, tenancy and
 * rent, and the scan document are all written as the schema requires.
 */
@PcsCcdEventTest
@DisplayName("Creating a case from a saved paper scan")
class PaperClaimCaseCreationIT extends AbstractPostgresContainerIT {

    private static final String USER_ID = "caseworker-it";
    private static final long CASE_REFERENCE = 1781000000000501L;
    private static final UUID DOCUMENT_ID = UUID.fromString("6b5c7c0e-6a6a-4a52-9f0a-1f3f5a2b9d11");
    private static final String DOCUMENT_URL = "http://dm-store/documents/" + DOCUMENT_ID;

    @Autowired
    private PaperScanService paperScanService;
    @Autowired
    private PaperClaimReviewService reviewService;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void courtHasARegion() {
        LOCATION_REFERENCE_DATA.stubFor(get(urlPathEqualTo("/refdata/location/court-venues"))
            .withQueryParam("epimms_id", equalTo("20262"))
            .willReturn(okJson("""
                [{"epimms_id": "20262", "court_name": "West London", "court_address": "1 Street", "postcode": "W3 7RX",
                  "region_id": "4"}]
                """)));
    }

    @Test
    @DisplayName("saves the case, claim, parties, tenancy, rent and scan document, and marks the scan created")
    void shouldCreateTheCaseFromTheSavedAnswers() {
        // Given
        UUID scanId = paperScanService.create(USER_ID, DOCUMENT_URL, DOCUMENT_URL + "/binary", "claim.pdf", "hash");
        paperScanService.recordExtraction(scanId, List.of(
            new ExtractedField(ScanField.RENT_AMOUNT, "The current rent is", "£ 650.00", 0.95, 10,
                               FieldOutcome.EXTRACTED,
                               List.of(new ScanRegion(10, List.of(0.1, 0.2, 0.3, 0.2, 0.3, 0.25, 0.1, 0.25))))),
            List.of(new ScanPage(10, Form.N119, 8.2639, 11.6806, "inch")));
        assertThat(paperScanService.saveAnswers(scanId, answers())).isEqualTo(AnswersOutcome.SAVED);

        // When
        List<String> errors = reviewService.createCase(CASE_REFERENCE, scanId, USER_ID);

        // Then
        assertThat(errors).isEmpty();
        Map<String, Object> pcsCase = jdbcTemplate.queryForMap(
            "SELECT id, legislative_country, region_id, case_management_location "
                + "FROM pcs_case WHERE case_reference = ?",
            CASE_REFERENCE);
        assertThat(pcsCase.get("legislative_country")).isEqualTo("ENGLAND");
        assertThat(pcsCase.get("region_id")).isEqualTo(4);
        assertThat(pcsCase.get("case_management_location")).isEqualTo(20262);

        Object caseId = pcsCase.get("id");
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM claim WHERE case_id = ?", Integer.class, caseId))
            .isEqualTo(1);
        assertThat(jdbcTemplate.queryForList(
            "SELECT cp.role FROM claim_party cp JOIN claim c ON c.id = cp.claim_id WHERE c.case_id = ? ORDER BY 1",
            String.class, caseId)).containsExactly("CLAIMANT", "DEFENDANT");
        Map<String, Object> tenancy = jdbcTemplate.queryForMap(
            "SELECT rent_amount, rent_frequency FROM tenancy_licence WHERE case_id = ?", caseId);
        assertThat(tenancy.get("rent_frequency")).isEqualTo("MONTHLY");
        assertThat(tenancy.get("rent_amount").toString()).isEqualTo("650.00");
        Map<String, Object> document = jdbcTemplate.queryForMap(
            "SELECT url, file_name, category_id, claim_id FROM document WHERE case_id = ?", caseId);
        assertThat(document.get("url")).isEqualTo(DOCUMENT_URL);
        assertThat(document.get("claim_id")).isNotNull();
        assertThat(jdbcTemplate.queryForObject(
            "SELECT count(*) FROM claim_document cd JOIN claim c ON c.id = cd.claim_id WHERE c.case_id = ?",
            Integer.class, caseId)).isEqualTo(1);

        PaperScanSnapshot scan = paperScanService.find(scanId).orElseThrow();
        assertThat(scan.status()).isEqualTo(PaperScanStatus.CASE_CREATED);
        assertThat(scan.caseReference()).isEqualTo(CASE_REFERENCE);
        assertThat(scan.fields()).singleElement().satisfies(
            field -> assertThat(field.regions()).hasSize(1));
        assertThat(scan.pages()).hasSize(1);
        assertThat(scan.answers().claimantName()).isEqualTo("Priya Raman");
    }

    @Test
    @DisplayName("answers a scan that does not exist with the reason, without failing the surrounding transaction")
    void shouldRefuseAScanThatDoesNotExistWithoutRollingBackTheSurroundingTransaction() {
        // When
        List<String> errors = transactionTemplate.execute(
            status -> reviewService.createCase(CASE_REFERENCE + 3, UUID.randomUUID(), USER_ID));

        // Then
        assertThat(errors).containsExactly("The paper scan could not be found");
    }

    @Test
    @DisplayName("answers someone else's scan with the not found reason")
    void shouldRefuseAScanTheCaseworkerDidNotUpload() {
        // Given
        UUID scanId = paperScanService.create("someone-else", "http://dm-store/documents/" + UUID.randomUUID(),
                                              "http://dm-store/documents/" + UUID.randomUUID() + "/binary",
                                              "claim.pdf", "hash");

        // When
        List<String> errors = transactionTemplate.execute(
            status -> reviewService.createCase(CASE_REFERENCE + 4, scanId, USER_ID));

        // Then
        assertThat(errors).containsExactly("The paper scan could not be found");
    }

    @Test
    @DisplayName("stores a scan and schedules its reading in one transaction")
    void shouldStoreTheScanAndItsTaskTogether() {
        // When
        UUID kept = paperScanService.create(USER_ID, "http://dm-store/documents/" + UUID.randomUUID(),
                                            "http://dm-store/documents/" + UUID.randomUUID() + "/binary",
                                            "claim.pdf", "hash");
        UUID[] rolledBack = new UUID[1];
        transactionTemplate.execute(status -> {
            rolledBack[0] = paperScanService.create(USER_ID, "http://dm-store/documents/" + UUID.randomUUID(),
                                                    "http://dm-store/documents/" + UUID.randomUUID() + "/binary",
                                                    "claim.pdf", "hash");
            status.setRollbackOnly();
            return null;
        });

        // Then
        assertThat(scheduledReadings(kept)).isEqualTo(1);
        assertThat(paperScanService.find(rolledBack[0])).isEmpty();
        assertThat(scheduledReadings(rolledBack[0])).isZero();
    }

    @Test
    @DisplayName("refuses a second case from the same scan")
    void shouldNotMakeASecondCaseFromTheSameScan() {
        // Given
        UUID scanId = paperScanService.create(USER_ID, "http://dm-store/documents/" + UUID.randomUUID(),
                                              "http://dm-store/documents/" + UUID.randomUUID() + "/binary", "claim.pdf", "hash");
        paperScanService.recordExtraction(scanId, List.of(), List.of());
        paperScanService.saveAnswers(scanId, answers());
        assertThat(reviewService.createCase(CASE_REFERENCE + 1, scanId, USER_ID)).isEmpty();

        // When
        List<String> errors = reviewService.createCase(CASE_REFERENCE + 2, scanId, USER_ID);

        // Then
        assertThat(errors).containsExactly("A case has already been created from this scan");
        assertThat(jdbcTemplate.queryForObject(
            "SELECT count(*) FROM pcs_case WHERE case_reference = ?", Integer.class, CASE_REFERENCE + 2)).isZero();
    }

    private int scheduledReadings(UUID scanId) {
        return jdbcTemplate.queryForObject(
            "SELECT count(*) FROM scheduled_tasks "
                + "WHERE task_name = 'paper-scan-extraction-task' AND task_instance = ?",
            Integer.class, scanId.toString());
    }

    private static PaperClaimReviewRequest answers() {
        return new PaperClaimReviewRequest(
            new Address("14 Acacia Avenue", "Chorlton", "", "London", "", "W3 7RX"),
            "ENGLAND", "Priya Raman", "PRIVATE_LANDLORD",
            List.of(new Defendant(true, "Tomasz", "Kowalski", true, true, null)),
            new Tenancy("ASSURED_TENANCY", null, null, null, "2019-03-01"),
            new Rent("650.00", "MONTHLY", null, null),
            new DailyRate("21.37", true, null),
            "1250.50");
    }
}
