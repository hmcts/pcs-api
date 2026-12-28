package uk.gov.hmcts.reform.pcs.paperscan.review;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.exception.PaperScanConflictException;
import uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanFieldMapper;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanValueParser;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Claimant;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService.AnswersOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanPrefillService;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanDocumentAccess;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanReviewService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityStatus;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.SCAN_ID;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.USER_ID;

@ExtendWith(MockitoExtension.class)
class PaperClaimReviewServiceTest {

    private static final long CASE_REFERENCE = 1797509120257899L;

    private final ObjectMapper objectMapper = new JacksonConfiguration().getMapper();
    private final ScanFieldMapper scanFieldMapper = new ScanFieldMapper();

    @Mock
    private PaperScanService paperScanService;
    @Mock
    private EligibilityService eligibilityService;
    @Mock
    private PaperClaimReviewValidator validator;
    @Mock
    private ScanReviewService scanReviewService;
    @Mock
    private ScanDocumentAccess documentAccess;

    private PaperClaimReviewService underTest;

    @BeforeEach
    void setUp() {
        underTest = new PaperClaimReviewService(paperScanService,
                                                new ScanPrefillService(eligibilityService, new MoneyFormatter()),
                                                new PaperClaimAnswersMapper(), validator, scanReviewService,
                                                documentAccess);
    }

    @Test
    void shouldStartTheReviewWithTheScanItsFieldsRegionsAndThePrefilledAnswers() throws IOException {
        // Given
        when(eligibilityService.checkEligibility(any(), any())).thenReturn(
            EligibilityResult.builder().status(EligibilityStatus.ELIGIBLE)
                .legislativeCountry(LegislativeCountry.ENGLAND).build());

        // When
        PaperClaimReviewStart start = underTest.review(extracted(PaperScanStatus.EXTRACTED, null));

        // Then
        JsonNode json = objectMapper.valueToTree(start);
        assertThat(json.path("scanId").asText()).isEqualTo(SCAN_ID.toString());
        assertThat(json.path("scan").path("documentId").asText()).isEqualTo(PaperScanFixtures.DOCUMENT_ID.toString());
        assertThat(json.path("scan").path("fileName").asText()).isEqualTo("paper-claim-N5-N119.pdf");
        assertThat(json.path("scan").path("pages")).isNotEmpty();
        assertThat(json.path("extraction").path("status").asText()).isEqualTo("EXTRACTED");
        assertThat(json.path("fields")).extracting(field -> field.path("key").asText())
            .containsExactly(Arrays.stream(ScanField.values()).map(Enum::name).toArray(String[]::new));
        JsonNode address = field(json, "PROPERTY_ADDRESS");
        assertThat(address.path("regions")).isNotEmpty();
        assertThat(address.path("answers").get(0).asText()).isEqualTo("propertyAddress");
        assertThat(json.path("answers").path("legislativeCountry").asText()).isEqualTo("ENGLAND");
        JsonNode claimant = json.path("answers").path("claimant");
        assertThat(claimant.path("type").asText()).isEqualTo("PERSON");
        assertThat(claimant.path("firstName").asText()).isEqualTo("Priya");
        assertThat(claimant.path("lastName").asText()).isEqualTo("Raman");
        assertThat(json.path("answers").path("additionalClaimants")).singleElement().satisfies(other -> {
            assertThat(other.path("type").asText()).isEqualTo("PERSON");
            assertThat(other.path("firstName").asText()).isEqualTo("Dev");
        });
        assertThat(json.path("answers").path("grounds").isEmpty()).isTrue();
        assertThat(field(json, "CLAIMANT_NAME").path("answers")).extracting(JsonNode::asText)
            .containsExactly("claimant", "additionalClaimants");
        assertThat(json.path("options").path("claimantKinds")).extracting(kind -> kind.path("value").asText())
            .containsExactly("PERSON", "ORGANISATION");
        assertThat(json.path("options").path("groundSetFor").path("ENGLAND.ASSURED_TENANCY.PRIVATE_LANDLORD").asText())
            .isEqualTo("ASSURED_PRIVATE_LANDLORD");
        assertThat(json.path("answers").path("rent").path("amount").asText()).isEqualTo("650.00");
        assertThat(json.path("answers").path("rent").path("frequency").asText()).isEqualTo("MONTHLY");
        assertThat(json.path("answers").path("dailyRate").path("onForm").asText()).isEqualTo("21.37");
        assertThat(json.path("answers").path("tenancy").path("startDate").asText()).isEqualTo("2019-03-01");
        assertThat(json.path("options").path("claimantTypes").path("ENGLAND")).isNotEmpty();
        assertThat(json.path("options").path("dailyRentDivisors").path("MONTHLY").decimalValue())
            .isEqualByComparingTo("30.44");
    }

    @Test
    void shouldPreselectTheGroundsThatTheTickedN5BoxesMeanInEachSetOfGrounds() {
        // Given
        ExtractedField ticks = new ExtractedField(ScanField.POSSESSION_GROUNDS, "Grounds for possession",
            "Rent arrears; Other breach of tenancy; Actual or threatened anti-social behaviour", 0.9, 5,
            FieldOutcome.EXTRACTED);
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).fields(List.of(ticks)).build();

        // When
        PaperClaimReviewStart start = underTest.review(scan);

        // Then
        assertThat(preselected(start, "INTRODUCTORY_DEMOTED_OTHER"))
            .containsExactlyInAnyOrder("RENT_ARREARS", "BREACH_OF_THE_TENANCY", "ANTI_SOCIAL");
        assertThat(preselected(start, "SECURE_OR_FLEXIBLE"))
            .containsExactlyInAnyOrder("SECURE_RENT_ARREARS", "SECURE_BREACH_OF_TENANCY");
        assertThat(preselected(start, "ASSURED")).containsExactly("BREACH_TENANCY_GROUND12");
        assertThat(preselected(start, "WALES_STANDARD"))
            .containsExactlyInAnyOrder("ANTISOCIAL_BEHAVIOUR_S157", "OTHER_BREACH_OF_CONTRACT_S157");
        assertThat(start.answers().grounds()).isNull();
    }

    @Test
    void shouldPreselectNothingWhenNoGroundIsTicked() {
        // When
        PaperClaimReviewStart start = underTest.review(PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build());

        // Then
        assertThat(start.options().groundSets().values()).allSatisfy(
            grounds -> assertThat(grounds).noneMatch(PaperClaimReviewStart.GroundOption::preselected));
    }

    @Test
    void shouldReadAnOrganisationClaimantFromANameThatIsNotAPersonsName() {
        // Given
        ExtractedField name = new ExtractedField(ScanField.CLAIMANT_NAME, "Name of claimant",
            "Greenfield Housing Association", 0.9, 1, FieldOutcome.EXTRACTED);
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).fields(List.of(name)).build();

        // When
        PaperClaimReviewStart start = underTest.review(scan);

        // Then
        assertThat(start.answers().claimant()).isEqualTo(
            new PaperClaimReviewRequest.Claimant("ORGANISATION", null, null, "Greenfield Housing Association"));
        assertThat(start.answers().additionalClaimants()).isNull();
    }

    @Test
    void shouldReadANameWithoutAFirstNameAsAPersonUnlessItLooksLikeAnOrganisation() {
        // Given
        ExtractedField names = new ExtractedField(ScanField.CLAIMANT_NAME, "Claimant name(s)",
            "Mr and Mrs Smith", 0.9, 1, FieldOutcome.LOW_CONFIDENCE);
        ExtractedField last = new ExtractedField(ScanField.CLAIMANT_NAME, "Claimant name(s)",
            "\tSmith", 0.9, 1, FieldOutcome.LOW_CONFIDENCE);

        // When
        PaperClaimReviewStart together = underTest.review(
            PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).fields(List.of(names)).build());
        PaperClaimReviewStart alone = underTest.review(
            PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).fields(List.of(last)).build());

        // Then
        assertThat(together.answers().claimant())
            .isEqualTo(new PaperClaimReviewRequest.Claimant("PERSON", null, "Smith", null));
        assertThat(together.answers().additionalClaimants())
            .containsExactly(new PaperClaimReviewRequest.Claimant("PERSON", null, "Smith", null));
        assertThat(alone.answers().claimant())
            .isEqualTo(new PaperClaimReviewRequest.Claimant("PERSON", null, "Smith", null));
    }

    @Test
    void shouldPlaceTheGroundsFeesAndStatementOfTruthOfTheExampleScanOnTheirPagesWithNothingPrefilled()
        throws IOException {
        // When
        PaperClaimReviewStart start = underTest.review(extracted(PaperScanStatus.EXTRACTED, null));

        // Then
        JsonNode json = objectMapper.valueToTree(start);
        assertThat(json.path("answers").has("fees")).isFalse();
        assertThat(json.path("answers").has("statementOfTruth")).isFalse();
        assertThat(field(json, "POSSESSION_GROUNDS").path("outcome").asText()).isEqualTo("MISSING");
        assertThat(pagesOf(field(json, "POSSESSION_GROUNDS"))).hasSize(12).containsOnly(5);
        assertThat(pagesOf(field(json, "FEE_NOT_INCLUDED"))).isNotEmpty().containsOnly(6);
        assertThat(pagesOf(field(json, "FEE_PAYMENT_METHOD"))).isNotEmpty().containsOnly(6);
        assertThat(pagesOf(field(json, "FEE_ACCOUNT"))).isNotEmpty().containsOnly(6);
        assertThat(pagesOf(field(json, "STATEMENT_OF_TRUTH"))).isNotEmpty().containsOnly(7);
        assertThat(field(json, "FEE_NOT_INCLUDED").path("answers")).extracting(JsonNode::asText)
            .containsExactly("fees.notIncludedReason", "fees.helpWithFeesReference", "fees.otherReason");
        assertThat(field(json, "FEE_PAYMENT_METHOD").path("answers")).extracting(JsonNode::asText)
            .containsExactly("fees.paymentMethod");
        assertThat(field(json, "FEE_ACCOUNT").path("answers")).extracting(JsonNode::asText)
            .containsExactly("fees.accountNumber", "fees.reference");
        assertThat(field(json, "STATEMENT_OF_TRUTH").path("answers")).extracting(JsonNode::asText)
            .containsExactly("statementOfTruth");
    }

    @Test
    void shouldPrefillTheFeesAndStatementOfTruthFromWhatWasRead() {
        // Given
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).fields(List.of(
            new ExtractedField(ScanField.FEE_NOT_INCLUDED, "label", "Help with Fees applied for online: HWF-A1B-23C",
                               0.9, 6, FieldOutcome.EXTRACTED),
            new ExtractedField(ScanField.FEE_ACCOUNT, "label", "Account number: PBA1234567\nReference: CASE-42", 0.9,
                               6, FieldOutcome.LOW_CONFIDENCE),
            new ExtractedField(ScanField.STATEMENT_OF_TRUTH, "label",
                "Statement: The claimant believes the facts are true\nSigned by: Claimant's legal representative\n"
                    + "Full name: Sarah Okafor\nPosition or office held: Partner\nFirm: Okafor & Co\n"
                    + "Date signed: 2026-03-01", 0.9, 7, FieldOutcome.EXTRACTED))).build();

        // When
        PaperClaimReviewStart start = underTest.review(scan);

        // Then
        assertThat(start.answers().fees()).isEqualTo(new PaperClaimReviewRequest.Fees(
            "HWF_ONLINE", "HWF-A1B-23C", null, null, "PBA1234567", "CASE-42"));
        assertThat(start.answers().statementOfTruth()).isEqualTo(new PaperClaimReviewRequest.StatementOfTruth(
            "LEGAL_REPRESENTATIVE", "AGREED", "Sarah Okafor", "Partner", "Okafor & Co", "2026-03-01"));
    }

    @Test
    void shouldPrefillTheOtherReasonTheMethodAndALitigationFriendsPosition() {
        // Given
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).fields(List.of(
            new ExtractedField(ScanField.FEE_NOT_INCLUDED, "label", "Other reason: Account being opened", 0.9, 6,
                               FieldOutcome.EXTRACTED),
            new ExtractedField(ScanField.FEE_PAYMENT_METHOD, "label", "Cheque or postal order", 0.9, 6,
                               FieldOutcome.EXTRACTED),
            new ExtractedField(ScanField.STATEMENT_OF_TRUTH, "label",
                "Statement: I believe the facts are true\nSigned by: Litigation friend\nFull name: Joan Raman", 0.9,
                7, FieldOutcome.EXTRACTED))).build();

        // When
        PaperClaimReviewStart start = underTest.review(scan);

        // Then
        assertThat(start.answers().fees()).isEqualTo(new PaperClaimReviewRequest.Fees(
            "OTHER", null, "Account being opened", "CHEQUE", null, null));
        assertThat(start.answers().statementOfTruth()).isEqualTo(new PaperClaimReviewRequest.StatementOfTruth(
            "CLAIMANT", "BELIEVE_TRUE", "Joan Raman", "Litigation friend", null, null));
    }

    @Test
    void shouldFillOnlyTheMissingFeesOrStatementOfTruthOfSavedAnswersFromWhatWasRead() {
        // Given
        PaperClaimReviewRequest.StatementOfTruth savedStatement = new PaperClaimReviewRequest.StatementOfTruth(
            "CLAIMANT", "BELIEVE_TRUE", "Saved Signer", "Landlord", null, "2026-02-01");
        PaperClaimReviewRequest saved = validRequest().withFeesAndStatementOfTruth(null, savedStatement);
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.ANSWERS_SAVED).fields(List.of(
            new ExtractedField(ScanField.FEE_NOT_INCLUDED, "label", "Other reason: Account being opened", 0.9, 6,
                               FieldOutcome.EXTRACTED),
            new ExtractedField(ScanField.STATEMENT_OF_TRUTH, "label",
                "Statement: I believe the facts are true\nSigned by: Litigation friend\nFull name: Joan Raman", 0.9,
                7, FieldOutcome.EXTRACTED))).answers(saved).build();

        // When
        PaperClaimReviewRequest answers = underTest.review(scan).answers();

        // Then
        assertThat(answers.fees()).isEqualTo(new PaperClaimReviewRequest.Fees(
            "OTHER", null, "Account being opened", null, null, null));
        assertThat(answers.statementOfTruth()).isSameAs(savedStatement);
        assertThat(answers.claimant()).isEqualTo(saved.claimant());
        assertThat(answers.defendants()).isEqualTo(saved.defendants());
    }

    @Test
    void shouldFillOnlyTheAddressesDetailsAndPaperOnlyAnswersThatSavedAnswersLack() {
        // Given
        String claimantAddress = ScanValueParser.addressBoxes("Brightwater House", "", "London", "", "W5 2AB");
        String secondAddress = ScanValueParser.addressBoxes("22 Mill Lane", "", "Leeds", "", "LS6 2QR");
        PaperClaimReviewRequest.Address saved = new PaperClaimReviewRequest.Address("1 Saved St", "", "", "Hull", "",
                                                                                    "HU1 1AA");
        PaperClaimReviewRequest.Contact savedContact = new PaperClaimReviewRequest.Contact(null, "saved@example.com",
                                                                                            null);
        PaperClaimReviewRequest answers = validRequest()
            .withClaimants(new Claimant("PERSON", "Priya", "Raman", null),
                           List.of(new Claimant("PERSON", "Dev", "Raman", null, saved),
                                   new Claimant("PERSON", "Asha", "Raman", null)))
            .withContactAndPaperOnly(savedContact, null);
        List<ExtractedField> fields = List.of(
            extractedText(ScanField.CLAIMANT_NAME, "Priya\tRaman\nDev\tRaman\nAsha\tRaman"),
            extractedText(ScanField.CLAIMANT_ADDRESS, ScanValueParser.partyAddressLine(1, claimantAddress) + "\n"
                + ScanValueParser.partyAddressLine(2, claimantAddress) + "\n"
                + ScanValueParser.partyAddressLine(3, secondAddress)),
            extractedText(ScanField.DOCUMENTS_CONTACT, "Email: scan@example.com\nReference number: RL/1"),
            extractedText(ScanField.TOTAL_AMOUNT, "483.50"));
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.ANSWERS_SAVED).fields(fields)
            .answers(answers).build();

        // When
        PaperClaimReviewRequest result = underTest.review(scan).answers();

        // Then
        assertThat(result.claimant()).returns("Priya", Claimant::firstName)
            .returns("W5 2AB", claimant -> claimant.address().postCode());
        assertThat(result.additionalClaimants()).satisfiesExactly(
            second -> assertThat(second.address()).isSameAs(saved),
            third -> assertThat(third.address().postCode()).isEqualTo("LS6 2QR"));
        assertThat(result.contact()).isSameAs(savedContact);
        assertThat(result.paperOnly()).returns("483.50", PaperClaimReviewRequest.PaperOnly::totalAmount)
            .returns("RL/1", PaperClaimReviewRequest.PaperOnly::reference);
        assertThat(result.defendants()).isEqualTo(answers.defendants());
    }

    @Test
    void shouldNotPrefillFromAFeeOrStatementThatWasNotUnderstood() {
        // Given
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).fields(List.of(
            new ExtractedField(ScanField.FEE_PAYMENT_METHOD, "label", "Carrier pigeon", 0.9, 6,
                               FieldOutcome.UNREADABLE))).build();

        // When
        PaperClaimReviewStart start = underTest.review(scan);

        // Then
        assertThat(start.answers().fees()).isNull();
        assertThat(start.answers().statementOfTruth()).isNull();
    }

    @Test
    void shouldOfferTheFeeAndStatementOfTruthChoicesLabelledAsTheOnlineClaimLabelsThem() {
        // When
        PaperClaimReviewStart.Options options = underTest.review(
            PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build()).options();

        // Then
        assertThat(options.feeNotIncludedReasons()).extracting(PaperClaimReviewStart.Option::value)
            .containsExactly("HWF_ONLINE", "HWF_EX160", "OTHER");
        assertThat(options.paymentMethods()).extracting(PaperClaimReviewStart.Option::value)
            .containsExactly("CARD", "PHONE", "EMAIL", "CHEQUE", "IN_PERSON", "PBA");
        assertThat(options.paymentMethods()).filteredOn(option -> option.value().equals("PBA"))
            .extracting(PaperClaimReviewStart.Option::label).containsExactly("Pay fee using Payment by Account (PBA)");
        assertThat(options.paymentMethods()).filteredOn(option -> option.value().equals("CARD"))
            .extracting(PaperClaimReviewStart.Option::label).containsExactly("Pay by credit or debit card");
        assertThat(options.statementOfTruthSigners()).containsExactly(
            new PaperClaimReviewStart.Option("CLAIMANT", "Claimant"),
            new PaperClaimReviewStart.Option("LEGAL_REPRESENTATIVE",
                                             "Claimant’s legal representative (as defined by CPR 2.3 (1))"));
        assertThat(options.statementOfTruthAgreements().get("CLAIMANT")).containsExactly(
            new PaperClaimReviewStart.Option("BELIEVE_TRUE", "I believe that the facts stated in this claim form are "
                + "true."));
        assertThat(options.statementOfTruthAgreements().get("LEGAL_REPRESENTATIVE")).containsExactly(
            new PaperClaimReviewStart.Option("AGREED", "The claimant believes that the facts stated in this claim "
                + "form are true. I am authorised by the claimant to sign this statement."));
    }

    private static List<Integer> pagesOf(JsonNode field) {
        List<Integer> pages = new ArrayList<>();
        field.path("regions").forEach(region -> pages.add(region.path("page").asInt()));
        return pages;
    }

    private static List<String> preselected(PaperClaimReviewStart start, String set) {
        return start.options().groundSets().get(set).stream()
            .filter(PaperClaimReviewStart.GroundOption::preselected)
            .map(PaperClaimReviewStart.GroundOption::value)
            .toList();
    }

    @Test
    void shouldSayAClaimCannotBeCreatedFromPaperWithItsReasonsWhenAMortgageClaimOrTrespassIsTicked() {
        // Given
        ExtractedField ticks = new ExtractedField(ScanField.POSSESSION_GROUNDS, "Grounds for possession",
            "Mortgage arrears; Trespass; Rent arrears", 0.9, 5, FieldOutcome.EXTRACTED);
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).fields(List.of(ticks)).build();

        // When
        PaperClaimReviewStart start = underTest.review(scan);

        // Then
        JsonNode refusal = objectMapper.valueToTree(start).path("refusal");
        assertThat(refusal.path("code").asText()).isEqualTo("CANNOT_CREATE_FROM_PAPER");
        assertThat(refusal.path("message").asText())
            .isEqualTo("This claim cannot be created from paper yet. Process it as you do now.");
        assertThat(refusal.path("reasons")).extracting(JsonNode::asText).containsExactly(
            "Mortgage arrears is ticked in section 3.1 of the N5.", "Trespass is ticked in section 3.1 of the N5.");
        assertThat(start.fields()).isNotEmpty();
    }

    @Test
    void shouldSendNoRefusalWhenOnlyGroundsTheServiceTakesAreTicked() {
        // Given
        ExtractedField ticks = new ExtractedField(ScanField.POSSESSION_GROUNDS, "Grounds for possession",
            "Rent arrears; Other breach of tenancy", 0.9, 5, FieldOutcome.EXTRACTED);

        // When
        PaperClaimReviewStart start = underTest.review(
            PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).fields(List.of(ticks)).build());

        // Then
        assertThat(start.refusal()).isNull();
        assertThat(objectMapper.valueToTree(start).has("refusal")).isFalse();
    }

    @Test
    void shouldNotSaveAnswersOrCreateACaseForAClaimThatCannotBeCreatedFromPaper() {
        // Given
        ExtractedField ticks = new ExtractedField(ScanField.POSSESSION_GROUNDS, "Grounds for possession",
            "Forfeiture of the lease", 0.9, 5, FieldOutcome.EXTRACTED);
        PaperClaimReviewRequest answers = validRequest();
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.ANSWERS_SAVED).fields(List.of(ticks))
            .answers(answers).build();
        when(paperScanService.lockForCaseCreation(SCAN_ID)).thenReturn(Optional.of(scan));

        // When / Then
        assertThat(underTest.saveAnswers(scan, answers))
            .containsExactly("This claim cannot be created from paper yet. Process it as you do now.");
        assertThat(underTest.createCase(CASE_REFERENCE, SCAN_ID, USER_ID))
            .containsExactly("This claim cannot be created from paper yet. Process it as you do now.");
        verify(paperScanService, never()).saveAnswers(any(), any());
        verify(scanReviewService, never()).createClaim(anyLong(), any(), any());
    }

    @Test
    void shouldReadEachDefendantsAddressAsItWasWrittenAndSayItIsThePropertyOnlyWhenItIs() {
        // Given
        String property = ScanValueParser.addressBoxes("Flat 2, 17 Fictional Road", "Ardwick", "Manchester",
                                                       "Greater Manchester", "M13 9PL");
        String defendantTwo = ScanValueParser.addressBoxes("9 Sample Close", "Heaton Moor", "Stockport", "", "SK4 4AB");
        List<ExtractedField> fields = List.of(
            extractedText(ScanField.PROPERTY_ADDRESS, property),
            extractedText(ScanField.DEFENDANT_NAMES, "Jasper\tMockridge\nLena\tTestbury\nIvan\tRoe"),
            extractedText(ScanField.DEFENDANT_ADDRESS, ScanValueParser.partyAddressLine(1, property) + "\n"
                + ScanValueParser.partyAddressLine(2, defendantTwo)));

        // When
        PaperClaimReviewStart start = underTest.review(
            PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).fields(fields).build());

        // Then
        assertThat(start.answers().defendants()).satisfiesExactly(
            first -> {
                assertThat(first.addressKnown()).isTrue();
                assertThat(first.addressSameAsProperty()).isTrue();
                assertThat(first.correspondenceAddress()).isNull();
            },
            second -> {
                assertThat(second.addressKnown()).isTrue();
                assertThat(second.addressSameAsProperty()).isFalse();
                assertThat(second.correspondenceAddress()).isEqualTo(
                    new PaperClaimReviewRequest.Address("9 Sample Close", "Heaton Moor", "", "Stockport", "",
                                                        "SK4 4AB"));
            },
            third -> {
                assertThat(third.addressKnown()).isNull();
                assertThat(third.addressSameAsProperty()).isNull();
            });
    }

    @Test
    void shouldReadAnOrganisationNamedInTheFirstNameBoxAndGiveEachClaimantTheAddressWrittenForThem() {
        // Given
        List<ExtractedField> fields = List.of(
            extractedText(ScanField.CLAIMANT_NAME, "Brightwater Example Housing Association Limited\t\nDev\tRaman"),
            extractedText(ScanField.CLAIMANT_ADDRESS,
                  ScanValueParser.partyAddressLine(1, ScanValueParser.addressBoxes(
                      "Brightwater House", "100 Nominal Street", "London", "Greater London", "W5 2AB")) + "\n"
                      + ScanValueParser.partyAddressLine(2, ScanValueParser.addressBoxes(
                      "22 Mill Lane", "", "Leeds", "", "LS6 2QR"))));

        // When
        PaperClaimReviewStart start = underTest.review(
            PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).fields(fields).build());

        // Then
        assertThat(start.answers().claimant()).returns("ORGANISATION", Claimant::type)
            .returns("Brightwater Example Housing Association Limited", Claimant::organisationName)
            .returns("W5 2AB", claimant -> claimant.address().postCode());
        assertThat(start.answers().additionalClaimants()).singleElement()
            .returns("PERSON", Claimant::type).returns("Dev", Claimant::firstName)
            .returns("LS6 2QR", claimant -> claimant.address().postCode());
    }

    @Test
    void shouldPrefillTheDetailsForDocumentsAndTheAnswersOnlyThePaperFormsAsk() {
        // Given
        String address = ScanValueParser.addressBoxes("7th Floor, Fiction House", "22 Example Street", "London", "",
                                                      "SE1 9GF");
        List<ExtractedField> fields = List.of(
            extractedText(ScanField.DOCUMENTS_CONTACT, "Address: " + address + "\nReference number: RL/BW/2291\n"
                + "DX number: DX 700999\nEmail: rowena@example.com\nPhone number: 020 7946 0381"),
            extractedText(ScanField.RESIDENTIAL_PROPERTY, "Does not include residential property"),
            extractedText(ScanField.HUMAN_RIGHTS_ACT, "Yes"),
            extractedText(ScanField.PERSONS_IN_POSSESSION, "Dorian Fakesmith and his partner"),
            extractedText(ScanField.LEGAL_COSTS, "79.5"),
            extractedText(ScanField.TOTAL_AMOUNT, "483.50"));

        // When
        PaperClaimReviewRequest answers = underTest.review(
            PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).fields(fields).build()).answers();

        // Then
        assertThat(answers.contact()).returns("rowena@example.com", PaperClaimReviewRequest.Contact::email)
            .returns("020 7946 0381", PaperClaimReviewRequest.Contact::phoneNumber)
            .returns("SE1 9GF", contact -> contact.address().postCode());
        assertThat(answers.paperOnly()).isEqualTo(new PaperClaimReviewRequest.PaperOnly(
            false, true, "Dorian Fakesmith and his partner", "79.50", "483.50", "RL/BW/2291", "DX 700999"));
    }

    @Test
    void shouldPrefillNoDetailsForDocumentsAndNoPaperOnlyAnswersWhenNothingWasRead() {
        // When
        PaperClaimReviewRequest answers = underTest.review(
            PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build()).answers();

        // Then
        assertThat(answers.contact()).isNull();
        assertThat(answers.paperOnly()).isNull();
    }

    private static ExtractedField extractedText(ScanField field, String text) {
        return new ExtractedField(field, null, text, 0.95, 1, FieldOutcome.EXTRACTED);
    }

    @Test
    void shouldStartTheReviewWithTheSavedAnswersWhenThereAreSome() throws IOException {
        // Given
        PaperClaimReviewRequest saved = validRequest().withContactAndPaperOnly(
            new PaperClaimReviewRequest.Contact(null, "saved@example.com", null),
            new PaperClaimReviewRequest.PaperOnly(null, null, null, null, "1.00", null, null));
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.ANSWERS_SAVED)
            .fields(scanFieldMapper.map(fixture())).answers(saved).build();

        // When
        PaperClaimReviewStart start = underTest.review(scan);

        // Then
        assertThat(start.answers()).usingRecursiveComparison().ignoringFields("particulars").isEqualTo(saved);
        assertThat(start.fields()).isNotEmpty();
    }

    @Test
    void shouldStartAFailedScanWithNoFieldsAndEmptyAnswers() {
        // When
        PaperClaimReviewStart start = underTest.review(PaperScanFixtures.snapshot(PaperScanStatus.FAILED)
            .failureReason("InvalidContent: corrupt").build());

        // Then
        assertThat(start.extraction().status()).isEqualTo("FAILED");
        assertThat(start.extraction().failureReason()).isEqualTo("InvalidContent: corrupt");
        assertThat(start.fields()).isEmpty();
        assertThat(start.answers().defendants()).isEmpty();
    }

    @Test
    void shouldRefuseTheReviewWhileTheScanIsStillBeingRead() {
        assertThatThrownBy(() -> underTest.review(PaperScanFixtures.snapshot(
            PaperScanStatus.EXTRACTION_SUBMITTED).build()))
            .isInstanceOf(PaperScanConflictException.class)
            .hasMessage("The scan is still being read. Try again in a minute.");
    }

    @Test
    void shouldRefuseTheReviewOnceACaseHasBeenCreated() {
        assertThatThrownBy(() -> underTest.review(PaperScanFixtures.snapshot(PaperScanStatus.CASE_CREATED).build()))
            .isInstanceOf(PaperScanConflictException.class)
            .hasMessage("A case has already been created from this scan");
    }

    @Test
    void shouldGiveTheReasonsAndSaveNothingWhenTheAnswersAreInvalid() {
        // Given
        PaperClaimReviewRequest request = new PaperClaimReviewRequest(null, null, null, null, null, null, null, null,
                                                                      null, null, null, null);
        when(validator.validate(request)).thenReturn(List.of("Enter the property address."));

        // When
        List<String> errors = underTest.saveAnswers(PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build(),
                                                    request);

        // Then
        assertThat(errors).containsExactly("Enter the property address.");
        verify(paperScanService, never()).saveAnswers(any(), any());
    }

    @Test
    void shouldSaveValidAnswersOnTheScan() {
        // Given
        PaperClaimReviewRequest request = validRequest();
        when(validator.validate(request)).thenReturn(List.of());
        when(paperScanService.saveAnswers(SCAN_ID, request)).thenReturn(AnswersOutcome.SAVED);

        // When / Then
        assertThat(underTest.saveAnswers(PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build(), request))
            .isEmpty();
    }

    @Test
    void shouldValidateAndSaveEveryFreeTextAnswerWithEachLineBreakAsOneNewline() {
        // Given
        PaperClaimReviewRequest base = validRequest();
        String crlf = "a\r\nb\rc".repeat(100);
        PaperClaimReviewRequest request = base.withParticulars(new PaperClaimReviewRequest.Particulars(
            List.of(new PaperClaimReviewRequest.GroundReason("GROUND_8", crlf)),
            new PaperClaimReviewRequest.Information(true, crlf), null, null, null, null, null, null));
        PaperClaimReviewRequest normalised = base.withParticulars(new PaperClaimReviewRequest.Particulars(
            List.of(new PaperClaimReviewRequest.GroundReason("GROUND_8", crlf.replace("\r\n", "\n")
                .replace('\r', '\n'))),
            new PaperClaimReviewRequest.Information(true, crlf.replace("\r\n", "\n").replace('\r', '\n')),
            null, null, null, null, null, null));
        when(validator.validate(normalised)).thenReturn(List.of());
        when(paperScanService.saveAnswers(SCAN_ID, normalised)).thenReturn(AnswersOutcome.SAVED);

        // When
        List<String> errors = underTest.saveAnswers(
            PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build(), request);

        // Then
        assertThat(errors).isEmpty();
        assertThat(normalised.particulars().arrearsRecovery().details()).doesNotContain("\r").hasSize(500);
        verify(paperScanService).saveAnswers(SCAN_ID, normalised);
    }

    @Test
    void shouldLeaveAnswersWithNoLineBreaksUnchangedWhenNormalisingThem() {
        PaperClaimReviewRequest request = validRequest();
        assertThat(request.withNormalisedLineBreaks()).isEqualTo(request);
    }

    @Test
    void shouldPlaceTheGroundsFieldAtItsPositionWithTheRegionsOfTheReasonsWhenNoTickWasRead() {
        // Given
        var region = new uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanRegion(5, List.of(0.1, 0.2, 0.3, 0.4));
        ExtractedField reasons = new ExtractedField(ScanField.GROUND_REASONS, null, "We rely on ground 8.", 0.95, 5,
                                                    FieldOutcome.EXTRACTED, List.of(region));
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED)
            .fields(List.of(extractedText(ScanField.RENT_AMOUNT, "650"), reasons,
                            extractedText(ScanField.STATEMENT_OF_TRUTH, "Signed"))).build();

        // When
        PaperClaimReviewStart start = underTest.review(scan);

        // Then
        assertThat(start.fields()).extracting(PaperClaimReviewStart.Field::key)
            .containsExactly("RENT_AMOUNT", "POSSESSION_GROUNDS", "STATEMENT_OF_TRUTH", "GROUND_REASONS");
        assertThat(start.fields().get(1).regions())
            .containsExactly(new PaperClaimReviewStart.Region(5, List.of(0.1, 0.2, 0.3, 0.4)));
        assertThat(start.fields().get(1).outcome()).isEqualTo(FieldOutcome.LOW_CONFIDENCE.name());
    }

    @Test
    void shouldRefuseToSaveAnswersWhileTheScanIsStillBeingRead() {
        // Given
        PaperClaimReviewRequest request = validRequest();
        when(validator.validate(request)).thenReturn(List.of());
        when(paperScanService.saveAnswers(SCAN_ID, request)).thenReturn(AnswersOutcome.STILL_BEING_READ);

        // When / Then
        assertThatThrownBy(() -> underTest.saveAnswers(
            PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTION_SUBMITTED).build(), request))
            .isInstanceOf(PaperScanConflictException.class)
            .hasMessage("The scan is still being read. Try again in a minute.");
    }

    @Test
    void shouldSayACaseWasCreatedWhenTheScanHadOneByTheTimeItWasLocked() {
        // Given
        PaperClaimReviewRequest request = validRequest();
        when(validator.validate(request)).thenReturn(List.of());
        when(paperScanService.saveAnswers(SCAN_ID, request)).thenReturn(AnswersOutcome.ALREADY_CREATED);

        // When / Then
        assertThatThrownBy(() -> underTest.saveAnswers(
            PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build(), request))
            .isInstanceOf(PaperScanConflictException.class)
            .hasMessage("A case has already been created from this scan");
    }

    @Test
    void shouldCreateTheCaseFromTheSavedAnswersAfterCheckingThemAgain() {
        // Given
        PaperClaimReviewRequest answers = validRequest();
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.ANSWERS_SAVED).answers(answers).build();
        when(paperScanService.lockForCaseCreation(SCAN_ID)).thenReturn(Optional.of(scan));
        when(validator.validate(answers)).thenReturn(List.of());
        when(documentAccess.documentStillHeld(PaperScanFixtures.DOCUMENT_ID)).thenReturn(true);

        // When
        List<String> errors = underTest.createCase(CASE_REFERENCE, SCAN_ID, USER_ID);

        // Then
        assertThat(errors).isEmpty();
        verify(scanReviewService).createClaim(CASE_REFERENCE, scan, new PaperClaimAnswersMapper().caseData(answers));
    }

    @Test
    void shouldRefuseToCreateTheCaseAndMarkTheScanWhenCdamHasDeletedTheDocument() {
        // Given
        PaperClaimReviewRequest answers = validRequest();
        when(paperScanService.lockForCaseCreation(SCAN_ID)).thenReturn(
            Optional.of(PaperScanFixtures.snapshot(PaperScanStatus.ANSWERS_SAVED).answers(answers).build()));
        when(validator.validate(answers)).thenReturn(List.of());
        when(documentAccess.documentStillHeld(PaperScanFixtures.DOCUMENT_ID)).thenReturn(false);

        // When / Then
        assertThat(underTest.createCase(CASE_REFERENCE, SCAN_ID, USER_ID))
            .containsExactly("The scan has expired. Upload it again.");
        verify(paperScanService).markExpired(SCAN_ID);
        verify(scanReviewService, never()).createClaim(anyLong(), any(PaperScanSnapshot.class),
                                                          any(PCSCase.class));
    }

    @Test
    void shouldSayAnExpiredScanHasExpiredWhenReviewedOrCreated() {
        // Given
        PaperScanSnapshot expired = PaperScanFixtures.snapshot(PaperScanStatus.EXPIRED).build();
        when(paperScanService.lockForCaseCreation(SCAN_ID)).thenReturn(Optional.of(expired));

        // When / Then
        assertThatThrownBy(() -> underTest.review(expired)).isInstanceOf(PaperScanConflictException.class)
            .hasMessage("The scan has expired. Upload it again.");
        assertThat(underTest.createCase(CASE_REFERENCE, SCAN_ID, USER_ID))
            .containsExactly("The scan has expired. Upload it again.");
    }

    @Test
    void shouldRefuseToCreateTheCaseWhenTheSavedAnswersNoLongerPassValidation() {
        // Given
        PaperClaimReviewRequest answers = validRequest();
        when(paperScanService.lockForCaseCreation(SCAN_ID)).thenReturn(
            Optional.of(PaperScanFixtures.snapshot(PaperScanStatus.ANSWERS_SAVED).answers(answers).build()));
        when(validator.validate(answers)).thenReturn(List.of("This postcode is in Wales."));

        // When / Then
        assertThat(underTest.createCase(CASE_REFERENCE, SCAN_ID, USER_ID))
            .containsExactly("This postcode is in Wales.");
        verify(scanReviewService, never()).createClaim(any(Long.class), any(), any(PCSCase.class));
    }

    @Test
    void shouldRefuseToCreateTheCaseBeforeAnswersWereSaved() {
        // Given
        when(paperScanService.lockForCaseCreation(SCAN_ID)).thenReturn(
            Optional.of(PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build()));

        // When / Then
        assertThat(underTest.createCase(CASE_REFERENCE, SCAN_ID, USER_ID))
            .containsExactly("Check the claim details before creating the case");
    }

    @Test
    void shouldRefuseToCreateASecondCaseFromTheSameScan() {
        // Given
        when(paperScanService.lockForCaseCreation(SCAN_ID)).thenReturn(
            Optional.of(PaperScanFixtures.snapshot(PaperScanStatus.CASE_CREATED).answers(validRequest()).build()));

        // When / Then
        assertThat(underTest.createCase(CASE_REFERENCE, SCAN_ID, USER_ID))
            .containsExactly("A case has already been created from this scan");
        verify(scanReviewService, never()).createClaim(any(Long.class), any(), any(PCSCase.class));
    }

    @Test
    void shouldGiveTheNotFoundReasonForAScanSomeoneElseUploaded() {
        // Given
        when(paperScanService.lockForCaseCreation(SCAN_ID)).thenReturn(Optional.of(
            PaperScanFixtures.snapshot(PaperScanStatus.ANSWERS_SAVED).answers(validRequest()).build()));

        // When / Then
        assertThat(underTest.createCase(CASE_REFERENCE, SCAN_ID, "someone-else"))
            .containsExactly("The paper scan could not be found");
        verify(scanReviewService, never()).createClaim(any(Long.class), any(), any(PCSCase.class));
    }

    @Test
    void shouldGiveTheNotFoundReasonForAScanThatNoLongerExists() {
        // Given
        when(paperScanService.lockForCaseCreation(SCAN_ID)).thenReturn(Optional.empty());

        // When / Then
        assertThat(underTest.createCase(CASE_REFERENCE, SCAN_ID, USER_ID))
            .containsExactly("The paper scan could not be found");
    }

    static PaperClaimReviewRequest validRequest() {
        return PaperScanFixtures.validAnswers();
    }

    private static JsonNode field(JsonNode json, String key) {
        for (JsonNode field : json.path("fields")) {
            if (key.equals(field.path("key").asText())) {
                return field;
            }
        }
        throw new AssertionError("No field " + key);
    }

    private AnalyzeResult fixture() throws IOException {
        JsonNode node = objectMapper.readTree(new File("wiremock/__files/document-intelligence/n5-n119-filled.json"))
            .path("analyzeResult");
        return objectMapper.treeToValue(node, AnalyzeResult.class);
    }

    private PaperScanSnapshot extracted(PaperScanStatus status, PaperClaimReviewRequest answers) throws IOException {
        AnalyzeResult result = fixture();
        List<ExtractedField> fields = scanFieldMapper.map(result);
        List<ScanPage> pages = scanFieldMapper.pages(result);
        return PaperScanFixtures.snapshot(status).fields(fields).pages(pages).answers(answers).build();
    }
}
