package uk.gov.hmcts.reform.pcs.paperscan;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.view.PaperScanView;
import uk.gov.hmcts.reform.pcs.hearings.service.ServiceHearingValuesMapper;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.Form;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanRegion;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Address;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Claimant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.DailyRate;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Defendant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Fees;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Rent;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.StatementOfTruth;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Tenancy;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewService;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService.AnswersOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanDocumentAccess;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;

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
    private static final Claimant PERSON = new Claimant("PERSON", "Priya", "Raman", null);
    private static final String DOCUMENT_URL = "http://dm-store/documents/" + DOCUMENT_ID;
    private static final Fees CARD = new Fees(null, null, null, "CARD", null, null);
    private static final StatementOfTruth CLAIMANT_STATEMENT = new StatementOfTruth(
        "CLAIMANT", "BELIEVE_TRUE", "Priya Raman", "Landlord", null, "2026-12-10");

    @Autowired
    private PaperScanService paperScanService;
    @Autowired
    private PaperClaimReviewService reviewService;
    @MockitoBean
    private ScanDocumentAccess documentAccess;
    @Autowired
    private PaperScanView paperScanView;
    @Autowired
    private PcsCaseRepository pcsCaseRepository;
    @Autowired
    private ServiceHearingValuesMapper serviceHearingValuesMapper;
    @Autowired
    private FeatureToggleService featureToggleService;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void courtHasARegion() {
        doReturn(true).when(documentAccess).documentStillHeld(any());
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
        assertThat(scan.answers().claimant().lastName()).isEqualTo("Raman");
        assertThat(scan.answers().grounds()).containsExactly("GROUND_8");
    }

    @Test
    @DisplayName("saves Help with Fees applied for online as the online claim does, and the claimant's statement of "
        + "truth with the date it was signed")
    void shouldSaveHelpWithFeesAndTheClaimantsStatementOfTruth() {
        // Given
        UUID scanId = savedScan(answers(new Fees("HWF_ONLINE", "hwf a1b 23c", null, null, null, null),
                                        CLAIMANT_STATEMENT));

        // When
        List<String> errors = reviewService.createCase(CASE_REFERENCE + 40, scanId, USER_ID);

        // Then
        assertThat(errors).isEmpty();
        Map<String, Object> payment = jdbcTemplate.queryForMap(
            "SELECT f.payment_callback_handler_type, f.service_request_reference, f.status, h.hwf_reference, "
                + "f.party_id = cp.party_id AS claimant_pays "
                + "FROM fee_payment f JOIN help_with_fees h ON h.id = f.hwf_id "
                + "JOIN claim c ON c.id = f.possession_claim_id JOIN pcs_case p ON p.id = c.case_id "
                + "JOIN claim_party cp ON cp.claim_id = c.id AND cp.role = 'CLAIMANT' "
                + "WHERE p.case_reference = ?", CASE_REFERENCE + 40);
        assertThat(payment.get("payment_callback_handler_type")).isEqualTo("CLAIM");
        assertThat(payment.get("service_request_reference")).isNull();
        assertThat(payment.get("status")).isNull();
        assertThat(payment.get("hwf_reference")).isEqualTo("HWF-A1B-23C");
        assertThat(payment.get("claimant_pays")).isEqualTo(true);
        Map<String, Object> statement = jdbcTemplate.queryForMap(
            "SELECT s.completed_by, s.accepted::text AS accepted, s.full_name, s.position_held, s.firm_name, "
                + "s.completed_date::date::text AS completed_date FROM statement_of_truth s "
                + "JOIN claim c ON c.id = s.claim_id JOIN pcs_case p ON p.id = c.case_id "
                + "WHERE p.case_reference = ?", CASE_REFERENCE + 40);
        assertThat(statement.get("completed_by")).isEqualTo("CLAIMANT");
        assertThat(statement.get("accepted")).isEqualTo("YES");
        assertThat(statement.get("full_name")).isEqualTo("Priya Raman");
        assertThat(statement.get("position_held")).isEqualTo("Landlord");
        assertThat(statement.get("firm_name")).isNull();
        assertThat(statement.get("completed_date")).isEqualTo("2026-12-10");
    }

    @Test
    @DisplayName("saves a legal representative's statement of truth with their firm, and keeps no fee payment when "
        + "the fee is paid from a fee account")
    void shouldSaveALegalRepresentativesStatementOfTruthAndNoFeePaymentForAFeeAccount() {
        // Given
        UUID scanId = savedScan(answers(new Fees(null, null, null, "PBA", "PBA1234567", "CASE-42"),
            new StatementOfTruth("LEGAL_REPRESENTATIVE", "AGREED", "Sarah Okafor", "Partner", "Okafor & Co", null)));

        // When
        List<String> errors = reviewService.createCase(CASE_REFERENCE + 41, scanId, USER_ID);

        // Then
        assertThat(errors).isEmpty();
        Map<String, Object> statement = jdbcTemplate.queryForMap(
            "SELECT s.completed_by, s.accepted::text AS accepted, s.full_name, s.position_held, s.firm_name, "
                + "s.completed_date FROM statement_of_truth s JOIN claim c ON c.id = s.claim_id "
                + "JOIN pcs_case p ON p.id = c.case_id WHERE p.case_reference = ?", CASE_REFERENCE + 41);
        assertThat(statement.get("completed_by")).isEqualTo("LEGAL_REPRESENTATIVE");
        assertThat(statement.get("accepted")).isEqualTo("YES");
        assertThat(statement.get("full_name")).isEqualTo("Sarah Okafor");
        assertThat(statement.get("position_held")).isEqualTo("Partner");
        assertThat(statement.get("firm_name")).isEqualTo("Okafor & Co");
        assertThat(statement.get("completed_date")).isNotNull();
        assertThat(jdbcTemplate.queryForObject(
            "SELECT count(*) FROM fee_payment f JOIN claim c ON c.id = f.possession_claim_id "
                + "JOIN pcs_case p ON p.id = c.case_id WHERE p.case_reference = ?", Integer.class,
            CASE_REFERENCE + 41)).isZero();
        assertThat(paperScanService.find(scanId).orElseThrow().answers().fees().accountNumber())
            .isEqualTo("PBA1234567");
    }

    @Test
    @DisplayName("refuses the case when the fee or the statement of truth was not answered")
    void shouldRefuseTheCaseWithoutTheFeeOrTheStatementOfTruth() {
        // Given
        UUID scanId = savedScan(answers(null, null));

        // When
        List<String> errors = reviewService.createCase(CASE_REFERENCE + 42, scanId, USER_ID);

        // Then
        assertThat(errors).contains("Say whether payment of the court fee is included or why it is not.",
                                    "Say who signed the statement of truth.");
        assertThat(jdbcTemplate.queryForObject(
            "SELECT count(*) FROM pcs_case WHERE case_reference = ?", Integer.class, CASE_REFERENCE + 42)).isZero();
    }

    @Test
    @DisplayName("saves the grounds as the online claim does, and the rent arrears flag and case type from them")
    void shouldSaveTheGroundsAndDeriveRentArrearsAndTheCaseTypeFromThem() {
        // Given
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.HMC_INTEGRATION);
        UUID scanId = savedScan(answers("ASSURED_TENANCY", "PRIVATE_LANDLORD", PERSON, null, "GROUND_8", "GROUND_12"));

        // When
        List<String> errors = reviewService.createCase(CASE_REFERENCE + 10, scanId, USER_ID);

        // Then
        assertThat(errors).isEmpty();
        assertThat(jdbcTemplate.queryForList(
            "SELECT g.category || ':' || g.code || ':' || g.is_rent_arrears FROM claim_ground g "
                + "JOIN claim c ON c.id = g.claim_id JOIN pcs_case p ON p.id = c.case_id "
                + "WHERE p.case_reference = ?", String.class, CASE_REFERENCE + 10))
            .containsExactlyInAnyOrder("PRIVATE_LANDLORD_ASSURED_MANDATORY:GROUND_8:true",
                                       "PRIVATE_LANDLORD_ASSURED_DISCRETIONARY:GROUND_12:false");
        assertThat(jdbcTemplate.queryForObject(
            "SELECT c.due_to_rent_arrears::text FROM claim c JOIN pcs_case p ON p.id = c.case_id "
                + "WHERE p.case_reference = ?", String.class, CASE_REFERENCE + 10)).isEqualTo("YES");
        assertThat(jdbcTemplate.queryForObject(
            "SELECT case_type_key FROM pcs_case WHERE case_reference = ?", String.class, CASE_REFERENCE + 10))
            .isEqualTo("AAA3-RA-PL");
    }

    @Test
    @DisplayName("saves an organisation claimant and a joint person as parties of the right type, sent to hearings "
        + "as ORG and IND")
    void shouldSaveAnOrganisationClaimantAndAJointPersonAsPartiesOfTheirType() {
        // Given
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.HMC_INTEGRATION);
        UUID scanId = savedScan(answers("SECURE_TENANCY", "PROVIDER_OF_SOCIAL_HOUSING",
                                        new Claimant("ORGANISATION", null, null, "Greenfield Housing Association"),
                                        List.of(new Claimant("PERSON", "Dev", "Raman", null)),
                                        "SECURE_BREACH_OF_TENANCY", "NUISANCE_OR_IMMORAL_USE"));

        // When
        List<String> errors = reviewService.createCase(CASE_REFERENCE + 11, scanId, USER_ID);

        // Then
        assertThat(errors).isEmpty();
        assertThat(jdbcTemplate.queryForList(
            "SELECT pa.type || ':' || coalesce(pa.first_name, '') || ':' || coalesce(pa.last_name, '') || ':'"
                + " || coalesce(pa.org_name, '') FROM party pa JOIN claim_party cp ON cp.party_id = pa.id "
                + "JOIN claim c ON c.id = cp.claim_id JOIN pcs_case p ON p.id = c.case_id "
                + "WHERE p.case_reference = ? AND cp.role = 'CLAIMANT'", String.class, CASE_REFERENCE + 11))
            .containsExactlyInAnyOrder("ORGANISATION:::Greenfield Housing Association", "INDIVIDUAL:Dev:Raman:");
        assertThat(jdbcTemplate.queryForList(
            "SELECT g.code || ':' || g.is_rent_arrears FROM claim_ground g JOIN claim c ON c.id = g.claim_id "
                + "JOIN pcs_case p ON p.id = c.case_id WHERE p.case_reference = ?", String.class,
            CASE_REFERENCE + 11))
            .containsExactlyInAnyOrder("RENT_ARREARS_OR_BREACH_OF_TENANCY:false", "NUISANCE_OR_IMMORAL_USE:false");
        assertThat(jdbcTemplate.queryForObject(
            "SELECT c.due_to_rent_arrears::text FROM claim c JOIN pcs_case p ON p.id = c.case_id "
                + "WHERE p.case_reference = ?", String.class, CASE_REFERENCE + 11)).isNull();
        assertThat(jdbcTemplate.queryForObject(
            "SELECT case_type_key FROM pcs_case WHERE case_reference = ?", String.class, CASE_REFERENCE + 11))
            .isEqualTo("AAA3-RNA-SL");

        assertThat(serviceHearingValuesMapper.getServiceHearingValues(CASE_REFERENCE + 11).getParties())
            .filteredOn(party -> "CLAIMANT".equals(party.getPartyRole()) || party.getPartyRole() == null)
            .extracting(party -> party.getPartyType())
            .contains("ORG", "IND");
    }

    @Test
    @DisplayName("gives the case view built in the same transaction the scan id and what was read")
    void shouldGiveTheCaseViewBuiltInTheCreatingTransactionTheScan() {
        // Given
        UUID scanId = savedScan(answers());

        // When
        PCSCase view = transactionTemplate.execute(status -> {
            assertThat(reviewService.createCase(CASE_REFERENCE + 20, scanId, USER_ID)).isEmpty();
            PCSCase caseView = PCSCase.builder().build();
            paperScanView.setCaseFields(caseView, pcsCaseRepository.findByCaseReference(CASE_REFERENCE + 20)
                .orElseThrow());
            return caseView;
        });

        // Then
        assertThat(view.getPaperScanId()).isEqualTo(scanId.toString());
    }

    @Test
    @DisplayName("keeps one scan for a document, whoever registers it again")
    void shouldNotStoreTwoScansOfTheSameDocument() {
        // Given
        String url = "http://dm-store/documents/" + UUID.randomUUID();
        UUID first = paperScanService.create(USER_ID, url, url + "/binary", "claim.pdf", "hash");

        // When / Then
        assertThat(paperScanService.findForDocument(DocumentEntity.dmStoreDocumentId(url).orElseThrow()))
            .get().extracting(PaperScanSnapshot::id).isEqualTo(first);
        assertThatThrownBy(() -> paperScanService.create("someone-else", url, url + "/binary", "again.pdf", "hash"))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("refuses a case from a scan whose document CDAM has deleted, and marks the scan")
    void shouldRefuseAScanWhoseDocumentHasExpired() {
        // Given
        UUID scanId = savedScan(answers());
        doReturn(false).when(documentAccess).documentStillHeld(any());

        // When
        List<String> errors = reviewService.createCase(CASE_REFERENCE + 21, scanId, USER_ID);

        // Then
        assertThat(errors).containsExactly("The scan has expired. Upload it again.");
        assertThat(paperScanService.find(scanId).orElseThrow().status()).isEqualTo(PaperScanStatus.EXPIRED);
        assertThat(jdbcTemplate.queryForObject(
            "SELECT count(*) FROM pcs_case WHERE case_reference = ?", Integer.class, CASE_REFERENCE + 21)).isZero();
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

    private UUID savedScan(PaperClaimReviewRequest answers) {
        UUID scanId = paperScanService.create(USER_ID, "http://dm-store/documents/" + UUID.randomUUID(),
                                              "http://dm-store/documents/" + UUID.randomUUID() + "/binary",
                                              "claim.pdf", "hash");
        paperScanService.recordExtraction(scanId, List.of(), List.of());
        assertThat(paperScanService.saveAnswers(scanId, answers)).isEqualTo(AnswersOutcome.SAVED);
        return scanId;
    }

    private static PaperClaimReviewRequest answers() {
        return answers("ASSURED_TENANCY", "PRIVATE_LANDLORD", PERSON, null, "GROUND_8");
    }

    private static PaperClaimReviewRequest answers(String tenancyType, String claimantType, Claimant claimant,
                                                   List<Claimant> additionalClaimants, String... grounds) {
        return new PaperClaimReviewRequest(
            new Address("14 Acacia Avenue", "Chorlton", "", "London", "", "W3 7RX"),
            "ENGLAND", claimant, additionalClaimants, claimantType,
            List.of(new Defendant(true, "Tomasz", "Kowalski", true, true, null)),
            new Tenancy(tenancyType, null, null, null, "2019-03-01"),
            new Rent("650.00", "MONTHLY", null, null),
            new DailyRate("21.37", true, null),
            "1250.50", List.of(grounds), null, CARD, CLAIMANT_STATEMENT);
    }

    private static PaperClaimReviewRequest answers(Fees fees, StatementOfTruth statementOfTruth) {
        return answers().withFeesAndStatementOfTruth(fees, statementOfTruth);
    }
}
