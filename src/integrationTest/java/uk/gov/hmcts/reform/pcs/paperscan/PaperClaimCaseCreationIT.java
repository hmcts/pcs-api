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
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.Form;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanRegion;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Address;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Alternatives;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Arrears;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.ArrearsSchedule;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.GroundReason;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Information;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Notice;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Particulars;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Underlessee;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Claimant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Contact;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.PaperOnly;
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
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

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
    private static final Address CLAIMANT_ADDRESS =
        new Address("22 Mill Lane", "Heaton", "", "Leeds", "West Yorkshire", "LS6 2QR");
    private static final Claimant PERSON = new Claimant("PERSON", "Priya", "Raman", null, CLAIMANT_ADDRESS);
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
    @Autowired
    private SecurityContextService securityContextService;

    @BeforeEach
    void courtHasARegion() {
        doReturn(true).when(documentAccess).documentStillHeld(any());
        doReturn(UserInfo.builder().name("Caseworker One").build()).when(securityContextService)
            .getCurrentUserDetails();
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
    @DisplayName("saves each claimant's address, the details for documents, the defendants' addresses as written, "
        + "and the tenancy type")
    void shouldSaveThePartyAddressesTheContactDetailsAndTheTenancyType() {
        // Given
        Address documents = new Address("Suite 5, Notreal House", "200 Deansgate", "", "Manchester",
                                        "Greater Manchester", "M3 4LZ");
        PaperClaimReviewRequest base = answers("ASSURED_TENANCY", "PRIVATE_LANDLORD", PERSON,
                                               List.of(new Claimant("PERSON", "Dev", "Raman", null,
                                                                    new Address("9 Sample Close", "", "", "Stockport",
                                                                                "", "SK4 4AB"))), "GROUND_8");
        PaperClaimReviewRequest request = new PaperClaimReviewRequest(
            base.propertyAddress(), base.legislativeCountry(), base.claimant(), base.additionalClaimants(),
            base.claimantType(),
            List.of(new Defendant(true, "Tomasz", "Kowalski", true, true, null),
                    new Defendant(true, "Elena", "Kowalska", true, false,
                                  new Address("5 Elsewhere Road", "", "", "Leeds", "", "LS1 4AB")),
                    new Defendant(true, "Ivan", "Roe", false, null, null)),
            base.tenancy(), base.rent(), base.dailyRate(), base.arrearsTotal(), base.grounds(), null, CARD,
            CLAIMANT_STATEMENT,
            new Contact(documents, "harriet@example.com", "0161 496 0734"), null);
        UUID scanId = savedScan(request);

        // When
        List<String> errors = reviewService.createCase(CASE_REFERENCE + 50, scanId, USER_ID);

        // Then
        assertThat(errors).isEmpty();
        assertThat(jdbcTemplate.queryForList(
            "SELECT coalesce(pa.first_name, '') || '|' || coalesce(ra.address_line1, '') || '|' || "
                + "coalesce(ra.postcode, '') || '|' || coalesce(a.address_line1, '') || '|' || "
                + "coalesce(a.postcode, '') || '|' || coalesce(pa.email_address, '') || '|' || "
                + "coalesce(pa.phone_number, '') || '|' || coalesce(pa.phone_number_provided::text, '') "
                + "FROM party pa JOIN claim_party cp ON cp.party_id = pa.id JOIN claim c ON c.id = cp.claim_id "
                + "JOIN pcs_case p ON p.id = c.case_id LEFT JOIN address a ON a.id = pa.address_id "
                + "LEFT JOIN address ra ON ra.id = pa.registered_address_id "
                + "WHERE p.case_reference = ? AND cp.role = 'CLAIMANT'",
            String.class, CASE_REFERENCE + 50))
            .containsExactlyInAnyOrder(
                "Priya|22 Mill Lane|LS6 2QR|Suite 5, Notreal House|M3 4LZ|harriet@example.com|01614960734|YES",
                "Dev|9 Sample Close|SK4 4AB|Suite 5, Notreal House|M3 4LZ|||");
        assertThat(jdbcTemplate.queryForList(
            "SELECT pa.first_name || '|' || coalesce(pa.address_known::text, '') || '|' || "
                + "coalesce(pa.address_same_as_property::text, '') || '|' || coalesce(a.postcode, '') "
                + "FROM party pa JOIN claim_party cp ON cp.party_id = pa.id JOIN claim c ON c.id = cp.claim_id "
                + "JOIN pcs_case p ON p.id = c.case_id LEFT JOIN address a ON a.id = pa.address_id "
                + "WHERE p.case_reference = ? AND cp.role = 'DEFENDANT'",
            String.class, CASE_REFERENCE + 50))
            .containsExactlyInAnyOrder("Tomasz|YES|YES|", "Elena|YES|NO|LS1 4AB", "Ivan|NO||");
        assertThat(jdbcTemplate.queryForObject(
            "SELECT t.type FROM tenancy_licence t JOIN pcs_case p ON p.id = t.case_id WHERE p.case_reference = ?",
            String.class, CASE_REFERENCE + 50)).isEqualTo("ASSURED_TENANCY");
    }

    @Test
    @DisplayName("adds a case note of the answers with no online field, labelled as the forms label them, and none "
        + "when there are none")
    void shouldAddTheCaseNoteOfThePaperOnlyAnswers() {
        // Given
        PaperClaimReviewRequest base = answers();
        PaperClaimReviewRequest request = base.withFeesAndStatementOfTruth(
            new Fees(null, null, null, "PBA", "1234567", "CASE-42"), base.statementOfTruth())
            .withContactAndPaperOnly(null, new PaperOnly(true, false, "Jasper Mockridge and his son", "79.50",
                                                         "483.50", "QF/FICT/017", "DX 700999"));
        UUID scanId = savedScan(request);
        UUID plainScanId = savedScan(base.withFeesAndStatementOfTruth(
            new Fees("HWF_ONLINE", "HWF-A1B-23C", null, null, null, null), base.statementOfTruth()));

        // When
        List<String> errors = reviewService.createCase(CASE_REFERENCE + 51, scanId, USER_ID);
        List<String> plainErrors = reviewService.createCase(CASE_REFERENCE + 52, plainScanId, USER_ID);

        // Then
        assertThat(errors).isEmpty();
        assertThat(plainErrors).isEmpty();
        List<Map<String, Object>> notes = jdbcTemplate.queryForList(
            "SELECT n.created_by, n.note FROM case_note n JOIN pcs_case p ON p.id = n.case_id "
                + "WHERE p.case_reference = ? ORDER BY n.id", CASE_REFERENCE + 51);
        assertThat(notes).hasSize(2).allSatisfy(note -> {
            assertThat(note.get("created_by")).isEqualTo("Caseworker One");
            assertThat(note.get("note").toString()).hasSizeLessThanOrEqualTo(500);
        });
        assertThat(notes.getFirst().get("note").toString())
            .startsWith("Paper claim: answers with no online field (1 of 2):\n");
        assertThat(notes.get(1).get("note").toString())
            .startsWith("Paper claim: answers with no online field (2 of 2):\n");
        assertThat(notes.stream().map(note -> note.get("note").toString()).collect(Collectors.joining("\n")))
            .contains("N5 page 1, which includes / does not include residential property: Includes residential "
                          + "property",
                      "N5 page 1, Legal representative's costs: £79.50",
                      "N5 page 1, Total amount: £483.50",
                      "N5 3.5, Does, or will, the claim include any issues under the Human Rights Act 1998?: No",
                      "N5 page 8, Reference number: QF/FICT/017",
                      "N5 page 8, DX number: DX 700999",
                      "N119 question 2, Persons in possession of the property: Jasper Mockridge and his son",
                      "N5 page 6, How to pay the court fee: Fee account (PBA)",
                      "N5 page 6, Fee account details, Your account number: PBA1234567",
                      "N5 page 6, Fee account details, Your reference: CASE-42");
        assertThat(jdbcTemplate.queryForObject(
            "SELECT count(*) FROM case_note n JOIN pcs_case p ON p.id = n.case_id WHERE p.case_reference = ?",
            Integer.class, CASE_REFERENCE + 52)).isZero();
    }

    @Test
    @DisplayName("saves the reasons for each ground, what is known of the parties, the steps to recover the arrears, "
        + "the notice and the underlessee or mortgagee as the online claim does")
    void shouldSaveTheParticularsOfAPrivateLandlordsClaim() {
        // Given
        Address bank = new Address("1 Bank Street", "", "", "Leeds", "", "LS1 1AA");
        PaperClaimReviewRequest request = answers("ASSURED_TENANCY", "PRIVATE_LANDLORD", PERSON, null, "GROUND_8",
                                                  "GROUND_11")
            .withParticulars(new Particulars(
                List.of(new GroundReason("GROUND_8", "Over two months of rent was unpaid."),
                        new GroundReason("GROUND_11", "The defendants persistently delay.")),
                new Information(true, "Letters were sent on 10 April and 12 May 2026."),
                new Notice(true, "NOTICE_SEEKING_POSSESSION", null, "FIRST_CLASS_POST", "2026-09-03"),
                new Information(true, "He works part time."), new Information(false, null),
                new Underlessee(true, true, "Halifax Building Society", true, bank), null,
                new Arrears("2026-12-01", "4075.00", new ArrearsSchedule(19, "2026-01-01", "2026-12-01", "10500.00",
                                                                        "4000.00", "6500.00", 18)),
                List.of("The claimants rely on grounds 8 and 11."), null));
        UUID scanId = savedScan(request);

        // When
        List<String> errors = reviewService.createCase(CASE_REFERENCE + 60, scanId, USER_ID);

        // Then
        assertThat(errors).isEmpty();
        assertThat(jdbcTemplate.queryForList(
            "SELECT g.code || ':' || coalesce(g.reason, '') FROM claim_ground g JOIN claim c ON c.id = g.claim_id "
                + "JOIN pcs_case p ON p.id = c.case_id WHERE p.case_reference = ?", String.class,
            CASE_REFERENCE + 60))
            .containsExactlyInAnyOrder("GROUND_8:Over two months of rent was unpaid.",
                                       "GROUND_11:The defendants persistently delay.");
        Map<String, Object> claim = jdbcTemplate.queryForMap(
            "SELECT c.claimant_circumstances_provided::text AS claimant_provided, c.claimant_circumstances, "
                + "c.defendant_circumstances_provided::text AS defendant_provided, c.defendant_circumstances, "
                + "c.underlessee_or_mortgagee::text AS underlessee, "
                + "c.additional_underlessees_or_mortgagees::text AS additional "
                + "FROM claim c JOIN pcs_case p ON p.id = c.case_id WHERE p.case_reference = ?", CASE_REFERENCE + 60);
        assertThat(claim.get("claimant_provided")).isEqualTo("NO");
        assertThat(claim.get("claimant_circumstances")).isNull();
        assertThat(claim.get("defendant_provided")).isEqualTo("YES");
        assertThat(claim.get("defendant_circumstances")).isEqualTo("He works part time.");
        assertThat(claim.get("underlessee")).isEqualTo("YES");
        assertThat(claim.get("additional")).isEqualTo("NO");
        Map<String, Object> arrears = jdbcTemplate.queryForMap(
            "SELECT r.total_rent_arrears, r.recovery_attempted::text AS recovery, r.recovery_attempt_details, "
                + "r.total_rent_arrears_date::text AS total_date, r.arrears_at_notice_date "
                + "FROM rent_arrears r JOIN claim c ON c.id = r.claim_id JOIN pcs_case p ON p.id = c.case_id "
                + "WHERE p.case_reference = ?", CASE_REFERENCE + 60);
        assertThat(arrears.get("total_rent_arrears").toString()).isEqualTo("1250.50");
        assertThat(arrears.get("recovery")).isEqualTo("YES");
        assertThat(arrears.get("recovery_attempt_details")).isEqualTo("Letters were sent on 10 April and 12 May 2026.");
        assertThat(arrears.get("total_date")).isEqualTo("2026-12-01");
        assertThat(arrears.get("arrears_at_notice_date").toString()).isEqualTo("4075.00");
        Map<String, Object> notice = jdbcTemplate.queryForMap(
            "SELECT n.notice_served::text AS served, n.notice_type, n.serving_method, "
                + "n.notice_date::text AS served_on, (SELECT count(*) FROM notice_service_method m "
                + "WHERE m.notice_of_possession_id = n.id AND m.method = 'FIRST_CLASS_POST' "
                + "AND m.served_date = n.notice_date) AS methods "
                + "FROM notice_of_possession n JOIN claim c ON c.id = n.claim_id JOIN pcs_case p ON p.id = c.case_id "
                + "WHERE p.case_reference = ?", CASE_REFERENCE + 60);
        assertThat(notice.get("served")).isEqualTo("YES");
        assertThat(notice.get("notice_type")).isEqualTo("Notice seeking possession");
        assertThat(notice.get("serving_method")).isEqualTo("FIRST_CLASS_POST");
        assertThat(notice.get("served_on")).isEqualTo("2026-09-03");
        assertThat(notice.get("methods")).isEqualTo(1L);
        assertThat(jdbcTemplate.queryForList(
            "SELECT pa.org_name || '|' || pa.name_known::text || '|' || pa.address_known::text || '|' || a.postcode "
                + "FROM party pa JOIN claim_party cp ON cp.party_id = pa.id JOIN claim c ON c.id = cp.claim_id "
                + "JOIN pcs_case p ON p.id = c.case_id JOIN address a ON a.id = pa.address_id "
                + "WHERE p.case_reference = ? AND cp.role = 'UNDERLESSEE_OR_MORTGAGEE'", String.class,
            CASE_REFERENCE + 60)).containsExactly("Halifax Building Society|YES|YES|LS1 1AA");
        assertThat(jdbcTemplate.queryForObject(
            "SELECT n.note FROM case_note n JOIN pcs_case p ON p.id = n.case_id WHERE p.case_reference = ?",
            String.class, CASE_REFERENCE + 60)).isEqualTo("""
            Paper claim: answers with no online field:
            N5 page 6, How to pay the court fee: Debit or credit card
            N119 4.1, reason not for a ground: The claimants rely on grounds 8 and 11.
            Schedule of rent arrears attached to the claim (scan page 18): 19 entries from 1 January 2026 to \
            1 December 2026, £10500.00 due, £4000.00 paid, balance £6500.00. Arrears when the notice was served: \
            £4075.00""");
    }

    @Test
    @DisplayName("saves a demotion of the tenancy of a social landlord's claim as the online claim does, and keeps "
        + "all the reasons, saved by number, on the first ground when none is for a chosen ground")
    void shouldSaveTheDemotionOfASocialLandlordsClaim() {
        // Given
        PaperClaimReviewRequest request = answers("ASSURED_TENANCY", "PROVIDER_OF_SOCIAL_HOUSING", PERSON, null,
                                                  "NUISANCE_ANNOYANCE_GROUND14")
            .withParticulars(new Particulars(
                List.of(new GroundReason(null, "The claimant relies on grounds 12 and 14.")), null, null, null,
                null, null, new Alternatives(true, false, "SECTION_6A_2", null, true,
                                             "Handed to the defendant on 20 August 2026.", "Repeated loud music.",
                                             null), null));
        UUID scanId = savedScan(request);

        // When
        List<String> errors = reviewService.createCase(CASE_REFERENCE + 61, scanId, USER_ID);

        // Then
        assertThat(errors).isEmpty();
        Map<String, Object> alternatives = jdbcTemplate.queryForMap(
            "SELECT a.dot_requested::text AS demotion, a.dot_housing_act_section, a.dot_statement_served::text "
                + "AS served, a.dot_statement_details, a.dot_reason, a.supension_of_rtb_requested::text AS suspension "
                + "FROM possession_alternatives a JOIN claim c ON c.id = a.claim_id "
                + "JOIN pcs_case p ON p.id = c.case_id WHERE p.case_reference = ?", CASE_REFERENCE + 61);
        assertThat(alternatives.get("demotion")).isEqualTo("YES");
        assertThat(alternatives.get("dot_housing_act_section")).isEqualTo("SECTION_6A_2");
        assertThat(alternatives.get("served")).isEqualTo("YES");
        assertThat(alternatives.get("dot_statement_details")).isEqualTo("Handed to the defendant on 20 August 2026.");
        assertThat(alternatives.get("dot_reason")).isEqualTo("Repeated loud music.");
        assertThat(alternatives.get("suspension")).isEqualTo("NO");
        assertThat(jdbcTemplate.queryForList(
            "SELECT g.code || ':' || g.reason FROM claim_ground g JOIN claim c ON c.id = g.claim_id "
                + "JOIN pcs_case p ON p.id = c.case_id WHERE p.case_reference = ?", String.class,
            CASE_REFERENCE + 61))
            .containsExactly("NUISANCE_ANNOYANCE_GROUND14:The claimant relies on grounds 12 and 14.");
        assertThat(jdbcTemplate.queryForObject(
            "SELECT count(*) FROM case_note n JOIN pcs_case p ON p.id = n.case_id WHERE p.case_reference = ? "
                + "AND n.note LIKE '%demotion%'", Integer.class, CASE_REFERENCE + 61)).isZero();
    }

    @Test
    @DisplayName("keeps the reason of each of two chosen grounds that share a number, and only its own, on the one "
        + "ground the online claim saves them as")
    void shouldSaveTheReasonOfEachOfTwoGroundsThatShareANumber() {
        // Given
        PaperClaimReviewRequest request = answers("SECURE_TENANCY", "PROVIDER_OF_SOCIAL_HOUSING", PERSON, null,
                                                  "SECURE_RENT_ARREARS", "SECURE_BREACH_OF_TENANCY")
            .withParticulars(new Particulars(
                List.of(new GroundReason("SECURE_RENT_ARREARS", "Rent of 650 pounds a month is unpaid."),
                        new GroundReason("SECURE_BREACH_OF_TENANCY", "A dog was kept against clause 7.")),
                null, null, null, null, null, null, null));
        UUID scanId = savedScan(request);

        // When
        List<String> errors = reviewService.createCase(CASE_REFERENCE + 63, scanId, USER_ID);

        // Then
        assertThat(errors).isEmpty();
        assertThat(jdbcTemplate.queryForList(
            "SELECT g.reason FROM claim_ground g JOIN claim c ON c.id = g.claim_id "
                + "JOIN pcs_case p ON p.id = c.case_id WHERE p.case_reference = ?", String.class,
            CASE_REFERENCE + 63))
            .containsExactly("Rent of 650 pounds a month is unpaid.\n\nA dog was kept against clause 7.");
    }

    @Test
    @DisplayName("keeps the reasons that are for no chosen ground in the case note and not on the only chosen "
        + "ground, when its reason is emptied")
    void shouldKeepTheLeftoverReasonsInTheCaseNoteWhenTheOnlyGroundsReasonIsEmptied() {
        // Given
        PaperClaimReviewRequest request = answers("ASSURED_TENANCY", "PRIVATE_LANDLORD", PERSON, null, "GROUND_8")
            .withParticulars(new Particulars(
                List.of(new GroundReason("GROUND_8", " ")),
                null, null, null, null, null, null, null,
                List.of("The claimants rely on grounds 8 and 10.", "Ground 10: Rent was unpaid when the notice was "
                    + "served."), null));
        UUID scanId = savedScan(request);

        // When
        List<String> errors = reviewService.createCase(CASE_REFERENCE + 64, scanId, USER_ID);

        // Then
        assertThat(errors).isEmpty();
        assertThat(jdbcTemplate.queryForList(
            "SELECT g.code || ':' || coalesce(g.reason, '') FROM claim_ground g JOIN claim c ON c.id = g.claim_id "
                + "JOIN pcs_case p ON p.id = c.case_id WHERE p.case_reference = ?", String.class,
            CASE_REFERENCE + 64)).containsExactly("GROUND_8:");
        assertThat(jdbcTemplate.queryForObject(
            "SELECT n.note FROM case_note n JOIN pcs_case p ON p.id = n.case_id WHERE p.case_reference = ?",
            String.class, CASE_REFERENCE + 64))
            .contains("N119 4.1, reason not for a ground: The claimants rely on grounds 8 and 10.")
            .contains("N119 4.1, reason not for a ground: Ground 10: Rent was unpaid when the notice was served.");
    }

    @Test
    @DisplayName("saves the reason for a Wales estate management ground, which has a letter and no number")
    void shouldSaveTheReasonOfAWalesEstateManagementGround() {
        // Given
        PaperClaimReviewRequest base = answers("ASSURED_TENANCY", "PRIVATE_LANDLORD", PERSON, null,
                                               "BUILDING_WORKS");
        PaperClaimReviewRequest request = new PaperClaimReviewRequest(
            new Address("1 Cardiff Road", "", "", "Cardiff", "", "CF99 1ZZ"), "WALES", base.claimant(), null,
            "PRIVATE_LANDLORD", base.defendants(), new Tenancy(null, null, "STANDARD_CONTRACT", null, "2023-09-01"),
            base.rent(), base.dailyRate(), base.arrearsTotal(), List.of("BUILDING_WORKS"), null, CARD,
            CLAIMANT_STATEMENT, null, null,
            new Particulars(List.of(new GroundReason("BUILDING_WORKS", "The block is being rebuilt.")), null, null,
                            null, null, null, null, null));
        UUID scanId = savedScan(request);
        jdbcTemplate.update("INSERT INTO postcode_court_mapping (postcode, epims_id, legislative_country, "
                                + "effective_from, effective_to, audit) VALUES ('CF991ZZ', 20262, 'Wales', "
                                + "'2025-01-01', NULL, '{}'::jsonb)");

        // When
        List<String> errors;
        try {
            errors = reviewService.createCase(CASE_REFERENCE + 65, scanId, USER_ID);
        } finally {
            jdbcTemplate.update("DELETE FROM postcode_court_mapping WHERE postcode = 'CF991ZZ'");
        }

        // Then
        assertThat(errors).isEmpty();
        assertThat(jdbcTemplate.queryForList(
            "SELECT g.code || ':' || coalesce(g.reason, '') FROM claim_ground g JOIN claim c ON c.id = g.claim_id "
                + "JOIN pcs_case p ON p.id = c.case_id WHERE p.case_reference = ? AND g.code = 'BUILDING_WORKS'",
            String.class, CASE_REFERENCE + 65)).containsExactly("BUILDING_WORKS:The block is being rebuilt.");
    }

    @Test
    @DisplayName("creates a case from answers saved before the particulars were read")
    void shouldCreateTheCaseFromAnswersSavedBeforeTheParticularsWereRead() {
        // Given
        UUID scanId = savedScan(answers());

        // When
        List<String> errors = reviewService.createCase(CASE_REFERENCE + 62, scanId, USER_ID);

        // Then
        assertThat(errors).isEmpty();
        assertThat(jdbcTemplate.queryForObject(
            "SELECT count(*) FROM notice_of_possession n JOIN claim c ON c.id = n.claim_id "
                + "JOIN pcs_case p ON p.id = c.case_id WHERE p.case_reference = ?", Integer.class,
            CASE_REFERENCE + 62)).isZero();
        assertThat(jdbcTemplate.queryForObject(
            "SELECT count(*) FROM possession_alternatives a JOIN claim c ON c.id = a.claim_id "
                + "JOIN pcs_case p ON p.id = c.case_id WHERE p.case_reference = ?", Integer.class,
            CASE_REFERENCE + 62)).isZero();
        assertThat(jdbcTemplate.queryForObject(
            "SELECT r.recovery_attempted::text FROM rent_arrears r JOIN claim c ON c.id = r.claim_id "
                + "JOIN pcs_case p ON p.id = c.case_id WHERE p.case_reference = ?", String.class,
            CASE_REFERENCE + 62)).isNull();
    }

    @Test
    @DisplayName("refuses to create a case from a scan of a claim that cannot be created from paper")
    void shouldRefuseAScanOfAMortgageClaim() {
        // Given
        UUID scanId = paperScanService.create(USER_ID, "http://dm-store/documents/" + UUID.randomUUID(),
                                              "http://dm-store/documents/" + UUID.randomUUID() + "/binary",
                                              "claim.pdf", "hash");
        paperScanService.recordExtraction(scanId, List.of(
            new ExtractedField(ScanField.POSSESSION_GROUNDS, "Grounds for possession", "Mortgage arrears", 0.95, 5,
                               FieldOutcome.EXTRACTED)), List.of());
        PaperScanSnapshot scan = paperScanService.find(scanId).orElseThrow();

        // When
        List<String> saveErrors = reviewService.saveAnswers(scan, answers());
        List<String> errors = reviewService.createCase(CASE_REFERENCE + 53, scanId, USER_ID);

        // Then
        assertThat(saveErrors).containsExactly(
            "This claim cannot be created from paper yet. Process it as you do now.");
        assertThat(errors).containsExactly("Check the claim details before creating the case");
        assertThat(reviewService.review(scan).refusal().reasons())
            .containsExactly("Mortgage arrears is ticked in section 3.1 of the N5.");
        assertThat(jdbcTemplate.queryForObject(
            "SELECT count(*) FROM pcs_case WHERE case_reference = ?", Integer.class, CASE_REFERENCE + 53)).isZero();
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
                                        new Claimant("ORGANISATION", null, null, "Greenfield Housing Association",
                                                     CLAIMANT_ADDRESS),
                                        List.of(new Claimant("PERSON", "Dev", "Raman", null, CLAIMANT_ADDRESS)),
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
