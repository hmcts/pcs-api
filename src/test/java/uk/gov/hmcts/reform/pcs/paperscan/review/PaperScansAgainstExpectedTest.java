package uk.gov.hmcts.reform.pcs.paperscan.review;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;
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
 * paper, the answers kept in the case note, and the particulars of claim: the reasons, the steps to recover arrears,
 * the notice, what is known of the parties, the underlessee or mortgagee, the claim in the alternative to possession,
 * the arrears schedule, the N119's statement of truth and the Wales form's tenancy type and rent period. The count of
 * each scan's answers that are right, wrong and missing is printed, for all of them and for the particulars alone.
 */
class PaperScansAgainstExpectedTest {

    private static final String RESULTS = "wiremock/__files/document-intelligence/";
    private static final String EXPECTED = "src/test/resources/paper-scans/";

    /**
     * What Document Intelligence returns wrongly, which no rule can put right: on the handwritten scan a full stop
     * after the house number, a 4 read as a G in a postcode, a Z read as a 2, a stray full stop and a 6 read as a 0 in
     * the year of a date of the schedule; on the printed scans a stray full stop in the middle or at the end of a
     * paragraph. The two postcodes that are not a postcode are flagged to the caseworker, as the test below shows.
     */
    private static final Set<String> MISREAD_BY_DOCUMENT_INTELLIGENCE = Set.of(
        "handwritten/18 claimant 1 address", "handwritten/26 defendant 2 address",
        "handwritten/55 address for documents address", "handwritten/65 persons in possession",
        "handwritten/72 reasons for possession", "handwritten/73 steps to recover the arrears",
        "handwritten/arrears schedule first date", "private-landlord-arrears/72 reasons for possession",
        "wales-property/77 defendant's circumstances", "mortgage-claim/78 claimant's circumstances");

    private static final List<String> SCANS = List.of(
        "private-landlord-arrears", "legal-rep-org-claimant", "handwritten", "wales-property", "mortgage-claim");

    private final ObjectMapper objectMapper = new JacksonConfiguration().getMapper();

    enum Result { RIGHT, WRONG, MISSING }

    record Check(String scan, String name, Result result, String expected, String actual, boolean particulars) {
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
            List<Check> sliced = checks.stream().filter(Check::particulars).toList();
            System.out.printf("%s particulars: %d right, %d wrong, %d missing of %d%n", scan,
                              count(sliced, Result.RIGHT), count(sliced, Result.WRONG), count(sliced, Result.MISSING),
                              sliced.size());
            checks.stream().filter(check -> check.result() != Result.RIGHT)
                .forEach(check -> System.out.printf("  %s %s: expected [%s] got [%s]%n", check.result(),
                                                    check.name(), check.expected(), check.actual()));
            checks.stream().filter(check -> check.result() != Result.RIGHT)
                .filter(check -> !MISREAD_BY_DOCUMENT_INTELLIGENCE.contains(scan + "/" + check.name()))
                .forEach(unexpected::add);
        }
        assertThat(unexpected).isEmpty();
    }

    private static long count(List<Check> checks, Result result) {
        return checks.stream().filter(check -> check.result() == result).count();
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
        return withParticulars(scan, expected, start, answers, wales, checks);
    }

    private List<Check> withParticulars(String scan, JsonNode expected, PaperClaimReviewStart start,
                                        PaperClaimReviewRequest answers, boolean wales, List<Check> checks)
        throws IOException {
        List<Check> particulars = new ArrayList<>();
        particulars(scan, expected, start, answers, wales, particulars);
        arrears(scan, objectMapper.readTree(new File(EXPECTED + scan + ".expected.json")), answers, wales,
                particulars);
        statementOfTruth(scan, expected, answers, wales, particulars);
        walesForm(scan, expected, answers, wales, particulars);
        List<Check> marked = new ArrayList<>(checks);
        particulars.forEach(check -> marked.add(new Check(
            check.scan(), check.name(), check.result(), check.expected(), check.actual(), true)));
        return marked;
    }

    private void particulars(String scan, JsonNode expected, PaperClaimReviewStart start,
                             PaperClaimReviewRequest answers, boolean wales, List<Check> checks) {
        PaperClaimReviewRequest.Particulars particulars = answers.particulars();
        if (particulars == null) {
            particulars = new PaperClaimReviewRequest.Particulars(null, null, null, null, null, null, null, null);
        }
        checks.add(textCheck(scan, "72 reasons for possession", expected.path(wales ? "N119W-4e" : "72"),
                             reasons(answers, particulars)));
        checks.add(textCheck(scan, "73 steps to recover the arrears", expected.path(wales ? "N119W-5" : "73"),
                             details(particulars.arrearsRecovery())));
        checks.add(textCheck(scan, "77 defendant's circumstances", expected.path(wales ? "N119W-8" : "77"),
                             details(particulars.defendantCircumstances())));
        checks.add(textCheck(scan, "78 claimant's circumstances", expected.path(wales ? "N119W-9a" : "78"),
                             details(particulars.claimantCircumstances())));
        checks.add(check(scan, "72 reasons are split by ground", String.valueOf(!wales
                             && text(expected.path("72"), "value") != null
                             && text(expected.path("72"), "value").contains("\nGround ")),
                         String.valueOf(particulars.namedGrounds() != null && !particulars.namedGrounds().isEmpty())));
        notice(scan, expected, particulars.notice(), wales, checks);
        if (!wales) {
            underlessee(scan, expected, particulars.underlesseeOrMortgagee(), checks);
            alternatives(scan, expected, particulars.alternatives(), start, checks);
        }
    }

    private void notice(String scan, JsonNode expected, PaperClaimReviewRequest.Notice notice, boolean wales,
                        List<Check> checks) {
        String written = text(expected.path(wales ? "N119W-6" : "74"), "value");
        String type = written == null ? null : written.startsWith("notice seeking possession")
            ? "NOTICE_SEEKING_POSSESSION" : written.equals("notice to quit") ? "NOTICE_TO_QUIT" : "OTHER";
        checks.add(check(scan, "74 notice type", type, notice == null ? null : notice.type()));
        checks.add(textCheck(scan, "75 other notice type", expected.path("75"),
                             notice == null || notice.otherTypeDetails() == null ? null : notice.otherTypeDetails()));
        checks.add(check(scan, "76 notice served on", text(expected.path(wales ? "N119W-6-date" : "76"), "value"),
                         notice == null ? null : notice.dateServed()));
    }

    private void underlessee(String scan, JsonNode expected, PaperClaimReviewRequest.Underlessee underlessee,
                             List<Check> checks) {
        String ticked = text(expected.path("79"), "value");
        checks.add(check(scan, "79 whether there is an underlessee or mortgagee",
                         ticked == null ? null : String.valueOf(!ticked.startsWith("There is no")),
                         underlessee == null || underlessee.present() == null ? null
                             : String.valueOf(underlessee.present())));
        checks.add(check(scan, "80 underlessee or mortgagee name", text(expected.path("80"), "value"),
                         underlessee == null ? null : underlessee.name()));
        checks.add(addressCheck(scan, "81 underlessee or mortgagee", expected.path("81").path("value"),
                                underlessee == null ? null : underlessee.address()));
    }

    private void alternatives(String scan, JsonNode expected, PaperClaimReviewRequest.Alternatives alternatives,
                              PaperClaimReviewStart start, List<Check> checks) {
        boolean demotion = hasWord(expected.path("84").path("value"), "demotion claim");
        boolean suspension = hasWord(expected.path("84").path("value"), "suspension claim");
        checks.add(check(scan, "84 demotion claim", String.valueOf(demotion),
                         String.valueOf(alternatives != null && Boolean.TRUE.equals(alternatives.demotion()))));
        checks.add(check(scan, "84 suspension claim", String.valueOf(suspension),
                         String.valueOf(alternatives != null && Boolean.TRUE.equals(alternatives.suspension()))));
        JsonNode act = expected.path("85").path("value");
        checks.add(check(scan, "85 housing act of the demotion",
                         demotion && act.isArray() && !act.isEmpty() ? housingAct(act.get(0).asText()) : null,
                         alternatives == null ? null : alternatives.demotionHousingAct()));
        String kind = text(expected.path("86"), "value");
        checks.add(check(scan, "86 type of claimant", kind == null ? null : kind.startsWith("registered social")
                             ? "PROVIDER_OF_SOCIAL_HOUSING" : null, start.answers().claimantType()));
        String served = text(expected.path("87"), "value");
        checks.add(check(scan, "87 express terms served", demotion ? served : null,
                         alternatives == null || alternatives.expressTermsServed() == null ? null
                             : alternatives.expressTermsServed() ? "Yes" : "No"));
        checks.add(textCheck(scan, "88 express terms details",
                             demotion ? expected.path("88") : MissingNode.getInstance(),
                             alternatives == null ? null : alternatives.expressTermsDetails()));
        checks.add(textCheck(scan, "90 demotion reason", demotion ? expected.path("90") : MissingNode.getInstance(),
                             alternatives == null ? null : alternatives.demotionReason()));
    }

    private static boolean hasWord(JsonNode array, String word) {
        if (!array.isArray()) {
            return false;
        }
        for (JsonNode element : array) {
            if (word.equals(element.asText())) {
                return true;
            }
        }
        return false;
    }

    private static String housingAct(String written) {
        return written.contains("6A(2)") ? "SECTION_6A_2" : written.contains("82A(2)") ? "SECTION_82A_2"
            : "SECTION_121A";
    }

    /**
     * The arrears schedule attached to the claim: its total is the arrears total, and the schedule is summarised.
     */
    private void arrears(String scan, JsonNode scanExpected, PaperClaimReviewRequest answers, boolean wales,
                         List<Check> checks) {
        JsonNode schedule = scanExpected.path("attachments").path(0);
        boolean attached = schedule.path("kind").asText("").contains("arrears");
        PaperClaimReviewRequest.Arrears arrears = answers.particulars() == null ? null
            : answers.particulars().arrears();
        PaperClaimReviewRequest.ArrearsSchedule read = arrears == null ? null : arrears.schedule();
        String closing = attached ? amount(schedule.path("closingBalance").asText().replace(",", "")) : null;
        checks.add(check(scan, "arrears total is the schedule's last balance", closing,
                         attached || answers.arrearsTotal() != null ? amount(answers.arrearsTotal()) : null));
        checks.add(check(scan, "arrears schedule entries", attached ? String.valueOf(schedule.path("rows").size())
                             : null, read == null || read.entries() == null ? null : String.valueOf(read.entries())));
        checks.add(check(scan, "arrears schedule closing balance", closing,
                         read == null ? null : amount(read.closingBalance())));
        if (attached) {
            JsonNode rows = schedule.path("rows");
            checks.add(check(scan, "arrears schedule first date", rows.get(0).path("date").asText(),
                             read == null ? null : read.firstDate()));
            checks.add(check(scan, "arrears schedule last date", rows.get(rows.size() - 1).path("date").asText(),
                             read == null ? null : read.lastDate()));
            String served = text(scanExpected.path("questions").path(wales ? "N119W-6-date" : "76"), "value");
            String atNotice = served == null ? null : balanceOn(rows, served);
            checks.add(check(scan, "arrears when the notice was served", atNotice,
                             arrears == null ? null : amount(arrears.atNotice())));
        }
    }

    private static String balanceOn(JsonNode rows, String day) {
        String balance = null;
        for (JsonNode row : rows) {
            if (row.path("date").asText().compareTo(day) <= 0) {
                balance = amount(row.path("balance").asText().replace(",", ""));
            }
        }
        return balance;
    }

    /**
     * The statement of truth on the claim form, cross-checked with the N119's: the signer, name, firm, position and
     * the day it was signed.
     */
    private void statementOfTruth(String scan, JsonNode expected, PaperClaimReviewRequest answers, boolean wales,
                                  List<Check> checks) {
        PaperClaimReviewRequest.StatementOfTruth statement = answers.statementOfTruth();
        String signer = text(expected.path(wales ? "N119W-signed-as" : "93"), "value");
        checks.add(check(scan, "93 statement of truth signed as",
                         signer == null ? null : signer.startsWith("Claimant's legal") ? "LEGAL_REPRESENTATIVE"
                             : "CLAIMANT", statement == null ? null : statement.completedBy()));
        checks.add(check(scan, "95 statement of truth full name",
                         text(expected.path(wales ? "N119W-full-name" : "95"), "value"),
                         statement == null ? null : statement.fullName()));
        checks.add(check(scan, "94 statement of truth date", text(expected.path(wales ? "N119W-date" : "94"), "value"),
                         statement == null ? null : statement.dateSigned()));
        checks.add(check(scan, "96 statement of truth firm", text(expected.path(wales ? "N119W-firm" : "96"), "value"),
                         statement == null ? null : statement.firmName()));
        checks.add(check(scan, "97 statement of truth position",
                         text(expected.path(wales ? "N119W-position" : "97"), "value"),
                         statement == null ? null : statement.position()));
    }

    /**
     * The Wales form, which gives the type of occupation contract in question 3(a) and one circled mark for the
     * rent period.
     */
    private void walesForm(String scan, JsonNode expected, PaperClaimReviewRequest answers, boolean wales,
                           List<Check> checks) {
        if (!wales) {
            checks.add(check(scan, "69 rent period",
                             frequency(text(expected.path("69"), "value")),
                             answers.rent() == null ? null : answers.rent().frequency()));
            return;
        }
        String written = text(expected.path("N119W-3a"), "value");
        String type = written == null ? null : written.contains("standard") ? "STANDARD_CONTRACT"
            : written.contains("secure") ? "SECURE_CONTRACT" : null;
        checks.add(check(scan, "N119W-3a type of occupation contract", type,
                         answers.tenancy() == null ? null : answers.tenancy().walesType()));
        checks.add(check(scan, "N119W-3a date the contract began", written == null ? null : "2023-09-01",
                         answers.tenancy() == null ? null : answers.tenancy().startDate()));
        checks.add(check(scan, "N119W-3b rent period", frequency(text(expected.path("N119W-3b-period"), "value")),
                         answers.rent() == null ? null : answers.rent().frequency()));
    }

    private static String frequency(String written) {
        return written == null ? null : switch (written) {
            case "week" -> "WEEKLY";
            case "fortnight" -> "FORTNIGHTLY";
            case "month" -> "MONTHLY";
            default -> "OTHER";
        };
    }

    private static String reasons(PaperClaimReviewRequest answers, PaperClaimReviewRequest.Particulars particulars) {
        if (particulars.groundReasons() == null && particulars.unassignedReasons() == null) {
            return null;
        }
        java.util.Optional<PaperGrounds.Family> family = PaperGroundReasons.family(answers);
        List<String> paragraphs = new ArrayList<>();
        for (PaperClaimReviewRequest.GroundReason reason : particulars.groundReasons() == null
            ? List.<PaperClaimReviewRequest.GroundReason>of() : particulars.groundReasons()) {
            String number = family.flatMap(found -> PaperGrounds.grounds(found).stream()
                    .filter(ground -> ground.value().equals(reason.ground())).findFirst())
                .flatMap(PaperGroundReasons::number).orElse(family.isEmpty() ? reason.ground() : null);
            paragraphs.add(number == null ? reason.reason() : "Ground %s: %s".formatted(number, reason.reason()));
        }
        paragraphs.addAll(particulars.unassignedReasons() == null ? List.of() : particulars.unassignedReasons());
        return paragraphs.stream().sorted(java.util.Comparator.comparing(
            (String paragraph) -> paragraph.startsWith("Ground ") ? 1 : 0)).collect(
                java.util.stream.Collectors.joining("\n\n"));
    }

    private static String details(PaperClaimReviewRequest.Information information) {
        return information == null ? null : information.details();
    }

    private static Check textCheck(String scan, String name, JsonNode expected, String actual) {
        String value = expected.isMissingNode() ? null : text(expected, "value");
        return check(scan, name, value == null ? null : value.replaceAll("\\s+", " "),
                     actual == null ? null : actual.replaceAll("\\s+", " "));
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
        return new Check(scan, name, result, expectedText, actualText, false);
    }
}
