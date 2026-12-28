package uk.gov.hmcts.reform.pcs.paperscan.review;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanFieldMapper;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.TenancyTypeReading;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Address;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Claimant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Defendant;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanDocumentAccess;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanPrefillService;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanReviewService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Feeds the real Document Intelligence results of the five filled test scans through the mapper and the review, and
 * compares what the review pre-fills with what each scan's expected.json says a correct read returns, for the
 * answers of the party addresses, the details for documents, the type of tenancy, the claims that cannot be made from
 * paper and the answers kept in the case note. The count of each scan's answers that are right, wrong and missing is
 * printed.
 */
class PaperScansAgainstExpectedTest {

    private static final String RESULTS = "wiremock/__files/document-intelligence/";
    private static final String EXPECTED = "src/test/resources/paper-scans/";

    /**
     * What Document Intelligence returns wrongly for the handwritten scan, which no rule can put right: a full stop
     * after the house number, a 4 read as a G in a postcode, and a Z read as a 2. The two postcodes that are not a
     * postcode are flagged to the caseworker, as the test below shows.
     */
    private static final Set<String> MISREAD_BY_DOCUMENT_INTELLIGENCE = Set.of(
        "handwritten/18 claimant 1 address", "handwritten/26 defendant 2 address",
        "handwritten/55 address for documents address", "handwritten/65 persons in possession");

    private static final List<String> SCANS = List.of(
        "private-landlord-arrears", "legal-rep-org-claimant", "handwritten", "wales-property", "mortgage-claim");

    private final ObjectMapper objectMapper = new JacksonConfiguration().getMapper();

    enum Result { RIGHT, WRONG, MISSING }

    record Check(String scan, String name, Result result, String expected, String actual) {
    }

    @Test
    void shouldPreFillWhatEachScanSaysForThisSlice() throws IOException {
        List<Check> unexpected = new ArrayList<>();
        for (String scan : SCANS) {
            List<Check> checks = checks(scan);
            long right = checks.stream().filter(check -> check.result() == Result.RIGHT).count();
            long wrong = checks.stream().filter(check -> check.result() == Result.WRONG).count();
            long missing = checks.stream().filter(check -> check.result() == Result.MISSING).count();
            System.out.printf("%n%s: %d right, %d wrong, %d missing of %d%n", scan, right, wrong, missing,
                              checks.size());
            checks.stream().filter(check -> check.result() != Result.RIGHT)
                .forEach(check -> System.out.printf("  %s %s: expected [%s] got [%s]%n", check.result(),
                                                    check.name(), check.expected(), check.actual()));
            checks.stream().filter(check -> check.result() != Result.RIGHT)
                .filter(check -> !MISREAD_BY_DOCUMENT_INTELLIGENCE.contains(scan + "/" + check.name()))
                .forEach(unexpected::add);
        }
        assertThat(unexpected).isEmpty();
    }

    @Test
    void shouldFlagThePostcodesDocumentIntelligenceReadAsNotPostcodes() throws IOException {
        assertThat(review("handwritten").fields())
            .filteredOn(field -> Set.of("DEFENDANT_ADDRESS", "DOCUMENTS_CONTACT").contains(field.key()))
            .extracting(PaperClaimReviewStart.Field::outcome)
            .containsOnly("LOW_CONFIDENCE");
    }

    @Test
    void shouldRefuseTheMortgageClaimAndNoOtherScan() throws IOException {
        assertThat(review("mortgage-claim").refusal()).isNotNull().satisfies(refusal -> {
            assertThat(refusal.code()).isEqualTo("CANNOT_CREATE_FROM_PAPER");
            assertThat(refusal.message())
                .isEqualTo("This claim cannot be created from paper yet. Process it as you do now.");
            assertThat(refusal.reasons()).containsExactly("Mortgage arrears is ticked in section 3.1 of the N5.");
        });
        for (String scan : SCANS.subList(0, 4)) {
            assertThat(review(scan).refusal()).as(scan).isNull();
        }
    }

    private List<Check> checks(String scan) throws IOException {
        JsonNode expected = objectMapper.readTree(new File(EXPECTED + scan + ".expected.json")).path("questions");
        PaperClaimReviewStart start = review(scan);
        PaperClaimReviewRequest answers = start.answers();
        List<Check> checks = new ArrayList<>();

        claimants(scan, expected, answers, checks);
        defendants(scan, expected, answers, checks);
        contact(scan, expected, answers, checks);
        tenancy(scan, expected, start, answers, checks);
        boolean wales = scan.startsWith("wales");
        paperOnly(scan, expected, answers, wales, checks);
        refusal(scan, expected, start, wales, checks);
        fees(scan, expected, answers, checks);
        return checks;
    }

    private void claimants(String scan, JsonNode expected, PaperClaimReviewRequest answers, List<Check> checks) {
        List<Claimant> claimants = new ArrayList<>();
        claimants.add(answers.claimant());
        claimants.addAll(answers.additionalClaimants() == null ? List.of() : answers.additionalClaimants());
        for (int i = 0; i < 3; i++) {
            Claimant claimant = i < claimants.size() ? claimants.get(i) : null;
            JsonNode name = expected.path(String.valueOf(17 + 2 * i)).path("value");
            JsonNode address = expected.path(String.valueOf(18 + 2 * i)).path("value");
            String expectedName = join(text(name, "first"), text(name, "last"));
            String actualName = claimant == null ? "" : Claimant.ORGANISATION.equals(claimant.type())
                ? claimant.organisationName() : join(claimant.firstName(), claimant.lastName());
            checks.add(check(scan, "%d claimant %d name".formatted(17 + 2 * i, i + 1), expectedName, actualName));
            checks.add(addressCheck(scan, "%d claimant %d".formatted(18 + 2 * i, i + 1), address,
                                    claimant == null ? null : claimant.address()));
            if (claimant != null && expectedName.contains("Limited")) {
                checks.add(check(scan, "17 organisation claimant is an organisation", Claimant.ORGANISATION,
                                 claimant.type()));
            }
        }
    }

    private void defendants(String scan, JsonNode expected, PaperClaimReviewRequest answers, List<Check> checks) {
        Address property = answers.propertyAddress();
        for (int i = 0; i < 3; i++) {
            Defendant defendant = i < answers.defendants().size() ? answers.defendants().get(i) : null;
            JsonNode address = expected.path(String.valueOf(24 + 2 * i)).path("value");
            Address actual = defendant == null || defendant.addressKnown() == null ? null
                : Boolean.TRUE.equals(defendant.addressSameAsProperty()) ? property
                : defendant.correspondenceAddress();
            checks.add(addressCheck(scan, "%d defendant %d".formatted(24 + 2 * i, i + 1), address, actual));
            if (defendant != null && address.hasNonNull("line1")) {
                boolean same = sameAddress(address, property);
                checks.add(check(scan, "%d defendant %d same as the property".formatted(24 + 2 * i, i + 1),
                                 String.valueOf(same), String.valueOf(defendant.addressSameAsProperty())));
            }
        }
    }

    private void contact(String scan, JsonNode expected, PaperClaimReviewRequest answers, List<Check> checks) {
        PaperClaimReviewRequest.Contact contact = answers.contact();
        PaperClaimReviewRequest.PaperOnly paperOnly = answers.paperOnly();
        checks.add(addressCheck(scan, "55 address for documents", expected.path("55").path("value"),
                                contact == null ? null : contact.address()));
        checks.add(check(scan, "58 email", text(expected.path("58"), "value"), contact == null ? null
            : contact.email()));
        checks.add(check(scan, "59 phone", text(expected.path("59"), "value"), contact == null ? null
            : contact.phoneNumber()));
        checks.add(check(scan, "56 reference number", text(expected.path("56"), "value"),
                         paperOnly == null ? null : paperOnly.reference()));
        checks.add(check(scan, "57 DX number", text(expected.path("57"), "value"),
                         paperOnly == null ? null : paperOnly.dxNumber()));
    }

    private void tenancy(String scan, JsonNode expected, PaperClaimReviewStart start, PaperClaimReviewRequest answers,
                         List<Check> checks) {
        if (!expected.has("66")) {
            return;
        }
        String written = text(expected.path("66"), "value");
        PaperClaimReviewStart.Field read = start.fields().stream()
            .filter(field -> field.key().equals("TENANCY_TYPE")).findFirst().orElseThrow();
        checks.add(check(scan, "66 type of tenancy as written", written, read.text()));
        String type = TenancyTypeReading.match(written).map(Enum::name).orElse(null);
        checks.add(check(scan, "66 type of tenancy matched to the online claim", type,
                         answers.tenancy() == null ? null : answers.tenancy().type()));
        checks.add(check(scan, "66 needs checking when it does not match",
                         type == null ? "LOW_CONFIDENCE" : "EXTRACTED", read.outcome()));
        checks.add(check(scan, "70 other rent frequency text", text(expected.path("70"), "value"),
                         answers.rent() == null ? null : answers.rent().otherFrequency()));
    }

    private void paperOnly(String scan, JsonNode expected, PaperClaimReviewRequest answers, boolean wales,
                           List<Check> checks) {
        PaperClaimReviewRequest.PaperOnly paperOnly = answers.paperOnly();
        checks.add(check(scan, "8 includes residential property",
                         String.valueOf(text(expected.path("8"), "value").startsWith("includes")),
                         String.valueOf(paperOnly != null && Boolean.TRUE.equals(
                             paperOnly.includesResidentialProperty()))));
        checks.add(check(scan, "15 legal representative's costs", amount(text(expected.path("15"), "value")),
                         paperOnly == null ? null : amount(paperOnly.legalRepresentativeCosts())));
        checks.add(check(scan, "16 total amount", amount(text(expected.path("16"), "value")),
                         paperOnly == null ? null : amount(paperOnly.totalAmount())));
        checks.add(check(scan, "35 Human Rights Act issues", text(expected.path("35"), "value"),
                         paperOnly == null || paperOnly.humanRightsAct() == null ? null
                             : paperOnly.humanRightsAct() ? "Yes" : "No"));
        JsonNode persons = wales ? expected.path("N119W-2") : expected.path("65");
        checks.add(check(scan, "65 persons in possession", text(persons, "value"),
                         paperOnly == null ? null : paperOnly.personsInPossession()));
    }

    private void refusal(String scan, JsonNode expected, PaperClaimReviewStart start, boolean wales,
                         List<Check> checks) {
        JsonNode ticks = expected.path(wales ? "W30" : "30").path("value");
        checks.add(check(scan, "30 claims that cannot be made from paper",
                         String.valueOf(ticks.isArray() && !ticks.isEmpty()), String.valueOf(start.refusal() != null)));
    }

    private void fees(String scan, JsonNode expected, PaperClaimReviewRequest answers, List<Check> checks) {
        PaperClaimReviewRequest.Fees fees = answers.fees();
        String reason = text(expected.path("37"), "value");
        String expectedReason = reason == null ? null : reason.contains("online") ? "HWF_ONLINE"
            : reason.contains("EX160") ? "HWF_EX160" : "OTHER";
        checks.add(check(scan, "37 why payment is not included", expectedReason,
                         fees == null ? null : fees.notIncludedReason()));
        String method = null;
        if (expected.path("46").path("value").asBoolean(false)) {
            method = "PBA";
        } else if (expected.path("45").path("value").asBoolean(false)) {
            method = "IN_PERSON";
        } else if (expected.path("44").path("value").asBoolean(false)) {
            method = "CHEQUE";
        } else if (expected.path("41").path("value").isTextual()) {
            String chosen = expected.path("41").path("value").asText();
            method = chosen.contains("phone") ? "PHONE" : chosen.contains("email") ? "EMAIL" : "CARD";
        } else if (!expected.path("42").path("value").isNull() || !expected.path("43").path("value").isNull()) {
            method = !expected.path("42").path("value").isNull() ? "PHONE" : "EMAIL";
        }
        checks.add(check(scan, "41-46 how the court fee is paid", method, fees == null ? null
            : fees.paymentMethod()));
        checks.add(check(scan, "40 other reason", text(expected.path("40"), "value"),
                         fees == null ? null : fees.otherReason()));
    }

    private PaperClaimReviewStart review(String scan) throws IOException {
        JsonNode analyzeResult = objectMapper.readTree(new File(RESULTS + scan + ".json")).path("analyzeResult");
        AnalyzeResult result = objectMapper.treeToValue(analyzeResult, AnalyzeResult.class);
        List<ExtractedField> fields = new ScanFieldMapper().map(result);

        EligibilityService eligibilityService = mock(EligibilityService.class);
        when(eligibilityService.checkEligibility(any(), any())).thenReturn(EligibilityResult.builder()
            .legislativeCountry(scan.startsWith("wales") ? LegislativeCountry.WALES : LegislativeCountry.ENGLAND)
            .build());
        PaperClaimReviewService service = new PaperClaimReviewService(
            mock(PaperScanService.class), new ScanPrefillService(eligibilityService, new MoneyFormatter()),
            new PaperClaimAnswersMapper(), mock(PaperClaimReviewValidator.class), mock(ScanReviewService.class),
            mock(ScanDocumentAccess.class));
        PaperScanSnapshot snapshot = PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).fields(fields).build();
        return service.review(snapshot);
    }

    private static Check addressCheck(String scan, String name, JsonNode expected, Address actual) {
        return check(scan, name + " address", expected.isMissingNode() || expected.isNull() ? "" : line(expected),
                     actual == null ? "" : line(actual));
    }

    private static String line(JsonNode address) {
        return join(text(address, "line1"), text(address, "line2"), text(address, "town"), text(address, "county"),
                    postcode(text(address, "postcode")));
    }

    private static String line(Address address) {
        return join(address.addressLine1(), address.addressLine2(), address.addressLine3(), address.postTown(),
                    address.county(), postcode(address.postCode()));
    }

    private static boolean sameAddress(JsonNode address, Address property) {
        return property != null && line(address).equalsIgnoreCase(line(property));
    }

    private static String postcode(String postcode) {
        return postcode == null ? null : postcode.replaceAll("\\s+", " ").trim().toUpperCase();
    }

    private static String join(String... parts) {
        return java.util.Arrays.stream(parts).filter(Objects::nonNull).filter(part -> !part.isBlank())
            .map(String::trim).collect(java.util.stream.Collectors.joining(", "));
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText();
    }

    private static String amount(String amount) {
        return amount == null || amount.isBlank() ? null : new BigDecimal(amount).setScale(2).toPlainString();
    }

    private static Check check(String scan, String name, String expected, String actual) {
        String expectedText = expected == null ? "" : expected.trim();
        String actualText = actual == null ? "" : actual.trim();
        Result result = expectedText.equals(actualText) ? Result.RIGHT
            : actualText.isEmpty() ? Result.MISSING : Result.WRONG;
        return new Check(scan, name, result, expectedText, actualText);
    }
}
