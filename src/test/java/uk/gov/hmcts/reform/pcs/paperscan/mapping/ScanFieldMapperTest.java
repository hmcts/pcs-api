package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.BoundingRegion;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Element;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.KeyValuePair;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Paragraph;

import java.io.File;
import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs against results Document Intelligence returned for the blank N5 and N119 and for copies filled in with made-up
 * people (wiremock/__files/document-intelligence).
 */
class ScanFieldMapperTest {

    private static final String FIXTURES = "wiremock/__files/document-intelligence/";

    private final ObjectMapper objectMapper = new JacksonConfiguration().getMapper();

    private ScanFieldMapper underTest;

    @BeforeEach
    void setUp() {
        underTest = new ScanFieldMapper();
    }

    @Test
    void shouldReadNothingFromABlankN5() throws IOException {
        assertThat(underTest.map(fixture("n5-blank.json"))).hasSize(ScanField.values().length)
            .allSatisfy(field -> {
                assertThat(field.outcome()).isEqualTo(FieldOutcome.MISSING);
                assertThat(field.text()).isNull();
            });
    }

    @Test
    void shouldReadNothingFromABlankN119() throws IOException {
        assertThat(underTest.map(fixture("n119-blank.json"))).hasSize(ScanField.values().length)
            .allSatisfy(field -> {
                assertThat(field.outcome()).isEqualTo(FieldOutcome.MISSING);
                assertThat(field.text()).isNull();
            });
    }

    @Test
    void shouldReadTheFilledN5PartiesFromTheirBlocksAndThePropertyFromTheFreeTextBox() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(fixture("n5-filled.json"));

        // Then
        assertThat(field(fields, ScanField.CLAIMANT_NAME))
            .returns("Priya\tRaman\nDev\tRaman", ExtractedField::text)
            .returns("Claimant name(s)", ExtractedField::printedLabel)
            .returns(2, ExtractedField::pageNumber)
            .returns(FieldOutcome.EXTRACTED, ExtractedField::outcome);
        assertThat(field(fields, ScanField.DEFENDANT_NAMES))
            .returns("Tomasz\tKowalski\nElena\tKowalska", ExtractedField::text)
            .returns(3, ExtractedField::pageNumber)
            .returns(FieldOutcome.EXTRACTED, ExtractedField::outcome);
        assertThat(field(fields, ScanField.PROPERTY_ADDRESS))
            .returns("14 Acacia Avenue, Manchester, M21 9TB", ExtractedField::text)
            .returns("The claimant is claiming possession of", ExtractedField::printedLabel)
            .returns(1, ExtractedField::pageNumber);
        assertThat(field(fields, ScanField.TENANCY_START_DATE).outcome()).isEqualTo(FieldOutcome.MISSING);
        assertThat(field(fields, ScanField.RENT_AMOUNT).outcome()).isEqualTo(FieldOutcome.MISSING);
        assertThat(field(fields, ScanField.RENT_FREQUENCY).outcome()).isEqualTo(FieldOutcome.MISSING);
    }

    @Test
    void shouldReadTheFilledN119WithTheWeekBoxTicked() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(fixture("n119-week-filled.json"));

        // Then
        assertThat(field(fields, ScanField.PROPERTY_ADDRESS))
            .returns("14 Acacia Avenue\tChorlton\tManchester\tGreater Manchester\tM219TB", ExtractedField::text)
            .returns(1, ExtractedField::pageNumber)
            .returns(FieldOutcome.LOW_CONFIDENCE, ExtractedField::outcome);
        assertThat(field(fields, ScanField.CLAIMANT_NAME).text()).isEqualTo("Priya Raman and Dev Raman");
        assertThat(field(fields, ScanField.DEFENDANT_NAMES).text()).isEqualTo("Tomasz Kowalski and Elena Kowalska");
        assertThat(field(fields, ScanField.TENANCY_START_DATE))
            .returns("01032019", ExtractedField::text)
            .returns(2, ExtractedField::pageNumber);
        assertThat(field(fields, ScanField.RENT_AMOUNT).text()).isEqualTo("£ 120.50");
        assertThat(field(fields, ScanField.RENT_FREQUENCY))
            .returns("week", ExtractedField::text)
            .returns(FieldOutcome.EXTRACTED, ExtractedField::outcome);
        assertThat(field(fields, ScanField.DAILY_RENT).text()).contains("17.21");
        assertThat(field(fields, ScanField.TOTAL_ARREARS))
            .returns(FieldOutcome.MISSING, ExtractedField::outcome)
            .returns(null, ExtractedField::text);
    }

    @Test
    void shouldReadAnN5AndN119UploadedTogetherAndPreferTheN5PartyBlocks() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(fixture("n5-n119-filled.json"));

        // Then
        assertThat(field(fields, ScanField.CLAIMANT_NAME).text()).isEqualTo("Priya\tRaman\nDev\tRaman");
        assertThat(field(fields, ScanField.DEFENDANT_NAMES).text()).isEqualTo("Tomasz\tKowalski\nElena\tKowalska");
        assertThat(field(fields, ScanField.PROPERTY_ADDRESS))
            .returns("14 Acacia Avenue\tChorlton\tManchester\tGreater Manchester\tM219TB", ExtractedField::text)
            .returns(9, ExtractedField::pageNumber);
        assertThat(field(fields, ScanField.TENANCY_START_DATE).pageNumber()).isEqualTo(10);
        assertThat(field(fields, ScanField.RENT_AMOUNT).text()).isEqualTo("£ 650.00");
        assertThat(field(fields, ScanField.RENT_FREQUENCY)).returns("month", ExtractedField::text)
            .extracting(ExtractedField::printedLabel).asString().containsIgnoringCase("month");
        assertThat(field(fields, ScanField.DAILY_RENT).text()).contains("21.37");
    }

    @Test
    void shouldReadTheTotalArrearsFromARentStatementPage() {
        // Given
        AnalyzeResult result = result(
            List.of(), pair("Total arrears", "£1,445.00", 0.9, 1, 8.0), pair("Total rent arrears", "£5", 0.5, 1, 9.0));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(field(fields, ScanField.TOTAL_ARREARS))
            .returns("£1,445.00", ExtractedField::text)
            .returns(FieldOutcome.EXTRACTED, ExtractedField::outcome);
    }

    @Test
    void shouldNotTakeAnArrearsLabelOnTheFormsForTheTotalArrears() {
        // Given
        List<Paragraph> n119Page = List.of(footer(1, "N119 Particulars of claim for possession (05.26)"));
        AnalyzeResult result = result(n119Page, pair("Total arrears", "£99.00", 0.9, 1, 2.0));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(field(fields, ScanField.TOTAL_ARREARS).outcome()).isEqualTo(FieldOutcome.MISSING);
    }

    @Test
    void shouldPlaceAPairInTheNearestPrecedingHeadingWhateverItsTag() {
        // Given
        List<Paragraph> paragraphs = List.of(
            footer(1, "N5 ENGLAND Claim form"),
            paragraph(null, "First claimant", 1, 0.5),
            paragraph("sectionHeading", "Second claimant (if applicable)", 1, 3.0),
            paragraph(null, "First defendant", 1, 6.0));
        AnalyzeResult result = result(
            paragraphs,
            pair("First name(s)", "Ann", 0.9, 1, 1.0), pair("Last name", "Able", 0.9, 1, 1.5),
            pair("First name(s)", "Bob", 0.9, 1, 3.5), pair("Last name", "Baker", 0.9, 1, 4.0),
            pair("First name(s)", "Cy", 0.9, 1, 6.5), pair("Last name", "Dunn", 0.9, 1, 7.0));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(field(fields, ScanField.CLAIMANT_NAME).text()).isEqualTo("Ann\tAble\nBob\tBaker");
        assertThat(field(fields, ScanField.DEFENDANT_NAMES).text()).isEqualTo("Cy\tDunn");
    }

    @Test
    void shouldKeepAMultiWordLastNameFromTheN5BoxesTogether() {
        // Given
        List<Paragraph> paragraphs = List.of(
            footer(1, "N5 ENGLAND Claim form"), paragraph("sectionHeading", "First defendant", 1, 0.5));
        AnalyzeResult result = result(
            paragraphs, pair("First name(s)", "Maria", 0.9, 1, 1.0), pair("Last name", "Da Silva", 0.9, 1, 1.5));
        PCSCase caseData = PCSCase.builder().build();

        // When
        ExtractedField defendants = field(underTest.map(result), ScanField.DEFENDANT_NAMES);
        defendants.field().applyTo(caseData, defendants.text());

        // Then
        assertThat(caseData.getDefendant1().getFirstName()).isEqualTo("Maria");
        assertThat(caseData.getDefendant1().getLastName()).isEqualTo("Da Silva");
    }

    @Test
    void shouldTreatAHeadingTaggedAsAKeyWithNoValueAsASectionStart() {
        // Given
        List<Paragraph> paragraphs = List.of(footer(1, "N5 ENGLAND Claim form"));
        AnalyzeResult result = result(
            paragraphs,
            pair("Second defendant (if applicable)", null, 0.8, 1, 0.5),
            pair("First name(s)", "Eve", 0.9, 1, 1.0), pair("Last name", "Fox", 0.9, 1, 1.5));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(field(fields, ScanField.DEFENDANT_NAMES).text()).isEqualTo("Eve\tFox");
    }

    @Test
    void shouldJoinTheDayAndMonthYearBoxesIntoOneDate() {
        // Given
        List<Paragraph> paragraphs = List.of(
            footer(1, "N119 Particulars of claim (05.26)"),
            paragraph(null, "3.1 What type of tenancy are the premises let to the defendant(s)?", 1, 0.8));
        AnalyzeResult result = result(
            paragraphs,
            pair("Date tenancy started", null, 0.9, 1, 2.3),
            pair("Day", "01", 0.9, 1, 2.5),
            pair("Month Year", "03 2019", 0.7, 1, 2.5));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(field(fields, ScanField.TENANCY_START_DATE))
            .returns("01 03 2019", ExtractedField::text)
            .returns(0.7, ExtractedField::confidence)
            .returns(FieldOutcome.LOW_CONFIDENCE, ExtractedField::outcome);
    }

    @Test
    void shouldNotReadAFrequencyWhenNoBoxIsTicked() throws IOException {
        assertThat(field(underTest.map(fixture("n119-blank.json")), ScanField.RENT_FREQUENCY).outcome())
            .isEqualTo(FieldOutcome.MISSING);
    }

    @Test
    void shouldReportAFrequencyAsUnreadableWhenSeveralBoxesAreTicked() {
        // Given
        List<Paragraph> paragraphs = List.of(
            footer(1, "N119 Particulars of claim (05.26)"),
            paragraph(null, "3.2 The current rent is and is payable each", 1, 1.0));
        AnalyzeResult result = result(
            paragraphs,
            pair("week", ":selected:", 0.9, 1, 2.0), pair("fortnight", ":unselected:", 0.9, 1, 2.3),
            pair("month", ":selected:", 0.9, 1, 2.6));

        // When
        ExtractedField frequency = field(underTest.map(result), ScanField.RENT_FREQUENCY);

        // Then
        assertThat(frequency.text()).isEqualTo("week, month");
        assertThat(frequency.outcome()).isEqualTo(FieldOutcome.UNREADABLE);
    }

    @Test
    void shouldReadWhichGroundsOfTheN5AreTicked() {
        // Given
        AnalyzeResult result = result(
            List.of(footer(5, "N5 ENGLAND Claim form")),
            pair("rent arrears (online issue available)", ":selected:", 0.95, 5, 1.0),
            pair("other breach of tenancy", ":selected:", 0.9, 5, 1.3),
            pair("forfeiture of the lease", ":unselected:", 0.95, 5, 1.6),
            pair("other breach of the mortgage", ":unselected:", 0.95, 5, 1.9),
            pair("the former tenant died and the tenancy was passed on through will or intestacy", ":unselected:",
                 0.95, 5, 2.2),
            pair("other (please specify)", ":unselected:", 0.95, 5, 2.5),
            pair("actual or threatened anti-social behaviour", ":selected:", 0.85, 5, 2.8),
            pair("actual or threatened use of the property for unlawful purposes", ":unselected:", 0.95, 5, 3.1));

        // When
        ExtractedField grounds = field(underTest.map(result), ScanField.POSSESSION_GROUNDS);

        // Then
        assertThat(grounds.text()).isEqualTo(
            "Rent arrears; Other breach of tenancy; Actual or threatened anti-social behaviour");
        assertThat(grounds.confidence()).isEqualTo(0.85);
        assertThat(grounds.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
        assertThat(grounds.pageNumber()).isEqualTo(5);
    }

    @Test
    void shouldNotTakeAnotherFormsSelectionBoxesForTheGrounds() {
        // Given
        AnalyzeResult result = result(
            List.of(footer(1, "N119 Particulars of claim (05.26)")),
            pair("other please specify", ":selected:", 0.9, 1, 2.0));

        // When
        ExtractedField grounds = field(underTest.map(result), ScanField.POSSESSION_GROUNDS);

        // Then
        assertThat(grounds.outcome()).isEqualTo(FieldOutcome.MISSING);
    }

    @Test
    void shouldReportTheGroundsMissingWhenNoneIsTicked() {
        // Given
        AnalyzeResult result = result(
            List.of(footer(5, "N5 ENGLAND Claim form")),
            pair("rent arrears (online issue available)", ":unselected:", 0.95, 5, 1.0),
            pair("trespass", ":unselected:", 0.95, 5, 1.3));

        // When
        ExtractedField grounds = field(underTest.map(result), ScanField.POSSESSION_GROUNDS);

        // Then
        assertThat(grounds.outcome()).isEqualTo(FieldOutcome.MISSING);
    }

    @Test
    void shouldReadOtherWhenOtherIsTicked() {
        // Given
        List<Paragraph> paragraphs = List.of(
            footer(1, "N119 Particulars of claim (05.26)"),
            paragraph(null, "3.2 The current rent is and is payable each", 1, 1.0));
        AnalyzeResult result = result(
            paragraphs, pair("week", ":unselected:", 0.9, 1, 2.0),
            pair("other\nplease specify", ":selected:", 0.9, 1, 2.6));

        // When
        ExtractedField frequency = field(underTest.map(result), ScanField.RENT_FREQUENCY);

        // Then
        assertThat(frequency.text()).isEqualTo("other");
        assertThat(frequency.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
    }

    @Test
    void shouldFlagAnAddressWhosePostcodeBoxIsNotAPostcodeWithoutShiftingIt() {
        // Given
        List<Paragraph> paragraphs = List.of(
            footer(1, "N119 Particulars of claim (05.26)"),
            paragraph(null, "1. The claimant has a right to possession of:", 1, 1.0));
        AnalyzeResult result = result(
            paragraphs,
            pair("First line of address", "14 Acacia Avenue", 0.99, 1, 2.0),
            pair("Town or city", "Manchester", 0.99, 1, 3.0),
            pair("Postcode", "M21 9T8", 0.99, 1, 4.0));

        // When
        ExtractedField address = field(underTest.map(result), ScanField.PROPERTY_ADDRESS);

        // Then
        assertThat(address.text()).isEqualTo("14 Acacia Avenue\t\tManchester\t\tM21 9T8");
        assertThat(address.outcome()).isEqualTo(FieldOutcome.LOW_CONFIDENCE);
    }

    @Test
    void shouldReadAnAddressWithABlankFirstLineBoxByPositionAndAskForItToBeChecked() {
        // Given
        List<Paragraph> paragraphs = List.of(
            footer(1, "N119 Particulars of claim (05.26)"),
            paragraph(null, "1. The claimant has a right to possession of:", 1, 1.0));
        AnalyzeResult result = result(
            paragraphs,
            pair("Second line of address", "Flat 2", 0.99, 1, 2.0),
            pair("Town or city", "Leeds", 0.99, 1, 3.0),
            pair("Postcode", "LS1 4AB", 0.99, 1, 4.0));

        // When
        ExtractedField address = field(underTest.map(result), ScanField.PROPERTY_ADDRESS);
        PCSCase caseData = PCSCase.builder().build();
        address.field().applyTo(caseData, address.text());

        // Then
        assertThat(address.outcome()).isEqualTo(FieldOutcome.LOW_CONFIDENCE);
        assertThat(caseData.getPropertyAddress().getAddressLine1()).isEqualTo("Flat 2");
        assertThat(caseData.getPropertyAddress().getAddressLine2()).isNull();
        assertThat(caseData.getPropertyAddress().getPostTown()).isEqualTo("Leeds");
    }

    @Test
    void shouldReadAnAddressWithAllItsBoxesFilledAsExtracted() {
        // Given
        List<Paragraph> paragraphs = List.of(
            footer(1, "N119 Particulars of claim (05.26)"),
            paragraph(null, "1. The claimant has a right to possession of:", 1, 1.0));
        AnalyzeResult result = result(
            paragraphs,
            pair("First line of address", "14 Acacia Avenue", 0.99, 1, 2.0),
            pair("Second line of address", "Chorlton", 0.99, 1, 2.5),
            pair("Town or city", "Manchester", 0.99, 1, 3.0),
            pair("County", "Greater Manchester", 0.99, 1, 3.5),
            pair("Postcode", "M21 9TB", 0.99, 1, 4.0));

        // When
        ExtractedField address = field(underTest.map(result), ScanField.PROPERTY_ADDRESS);

        // Then
        assertThat(address.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
        assertThat(address.text()).isEqualTo("14 Acacia Avenue\tChorlton\tManchester\tGreater Manchester\tM21 9TB");
    }

    @Test
    void shouldKeepTheClaimantNameAsOneNameEvenWithCommasAndAmpersands() {
        // Given
        List<Paragraph> paragraphs = List.of(footer(1, "N119 Particulars of claim (05.26)"));
        AnalyzeResult result = result(
            paragraphs, pair("Name of claimant (including any reference)", "Smith & Sons Lettings, Ltd", 0.9, 1, 1.0));

        // When
        ExtractedField claimant = field(underTest.map(result), ScanField.CLAIMANT_NAME);

        // Then
        assertThat(ScanValueParser.partyNames(claimant.text()))
            .containsExactly(new ScanValueParser.PersonName(null, "Smith & Sons Lettings, Ltd"));
    }

    @Test
    void shouldFlagAClaimantWithNoFirstNameForCheckingUnlessItLooksLikeAnOrganisation() {
        // Given
        AnalyzeResult person = result(List.of(footer(1, "N119 Particulars of claim (05.26)")),
            pair("Name of claimant (including any reference)", "Smith", 0.95, 1, 1.0));
        AnalyzeResult company = result(List.of(footer(1, "N119 Particulars of claim (05.26)")),
            pair("Name of claimant (including any reference)", "Greenfield Housing Association", 0.95, 1, 1.0));

        // When / Then
        assertThat(field(underTest.map(person), ScanField.CLAIMANT_NAME).outcome())
            .isEqualTo(FieldOutcome.LOW_CONFIDENCE);
        assertThat(field(underTest.map(company), ScanField.CLAIMANT_NAME).outcome())
            .isEqualTo(FieldOutcome.EXTRACTED);
    }

    @Test
    void shouldKeepAHeadingAndItsKeyOnTheSameLineEitherSideOfAGridBoundary() {
        // Given
        List<Paragraph> paragraphs = List.of(
            footer(1, "N119 Particulars of claim (05.26)"),
            paragraph(null, "3.2 The current rent is and is payable each", 1, 2.476),
            paragraph(null, "3.3 Any unpaid rent or charge for use and occupation", 1, 2.526));
        AnalyzeResult result = result(
            paragraphs,
            pair("Any unpaid rent or charge for use and occupation should be calculated at", "£3.00", 0.9, 1, 2.524),
            pair("The current rent is", "£100.00", 0.9, 1, 2.474));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(field(fields, ScanField.RENT_AMOUNT).text()).isEqualTo("£100.00");
        assertThat(field(fields, ScanField.DAILY_RENT).text()).isEqualTo("£3.00");
    }

    @Test
    void shouldReadNothingFromAnEmptyResult() {
        assertThat(underTest.map(new AnalyzeResult("prebuilt-layout", null, null, null)))
            .hasSize(ScanField.values().length)
            .allMatch(field -> field.outcome() == FieldOutcome.MISSING);
        assertThat(underTest.map(null)).allMatch(field -> field.outcome() == FieldOutcome.MISSING);
    }

    @Test
    void shouldMatchLabelsRegardlessOfCaseApostrophesBracketsAndSmallTypos() {
        assertThat(ScanFieldMapper.labelScore("DEFENDANT'S NAME", List.of("defendants name"))).isEqualTo(1.0);
        assertThat(ScanFieldMapper.labelScore("First name(s)", List.of("first name"))).isEqualTo(1.0);
        assertThat(ScanFieldMapper.labelScore("Postcod", List.of("postcode"))).isGreaterThanOrEqualTo(0.7);
        assertThat(ScanFieldMapper.labelScore("Second line of address", List.of("first line of address")))
            .isLessThan(ScanFieldMapper.MATCH_THRESHOLD);
        assertThat(ScanFieldMapper.labelScore("Rent arrears", List.of("rent"))).isZero();
    }

    @Test
    void shouldGiveEachReadValueTheRegionsItWasReadFromAsFractionsOfItsPage() throws IOException {
        // Given
        AnalyzeResult result = fixture("n5-n119-filled.json");

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(field(fields, ScanField.PROPERTY_ADDRESS).regions()).isNotEmpty()
            .allSatisfy(region -> {
                assertThat(region.polygon()).hasSize(8).allSatisfy(value -> assertThat(value).isBetween(0.0, 1.0));
                assertThat(region.page()).isBetween(1, result.pages().size());
            });
        assertThat(field(fields, ScanField.RENT_AMOUNT).regions()).isNotEmpty();
        assertThat(field(fields, ScanField.RENT_FREQUENCY).regions()).isNotEmpty();
        assertThat(field(fields, ScanField.TOTAL_ARREARS).regions()).isEmpty();
    }

    @Test
    void shouldDivideAPolygonByTheWidthAndHeightOfItsPage() throws IOException {
        // Given
        AnalyzeResult result = fixture("n5-n119-filled.json");
        ExtractedField address = field(underTest.map(result), ScanField.PROPERTY_ADDRESS);
        var page = result.pages().stream()
            .filter(candidate -> candidate.pageNumber().equals(address.regions().getFirst().page())).findFirst()
            .orElseThrow();

        // Then
        assertThat(address.regions().getFirst().polygon().getFirst() * page.width()).isBetween(0.0, page.width());
        assertThat(address.regions().getFirst().polygon().get(1) * page.height()).isBetween(0.0, page.height());
    }

    @Test
    void shouldListTheScannedPagesWithTheFormEachIsOn() throws IOException {
        // When
        List<ScanPage> pages = underTest.pages(fixture("n5-n119-filled.json"));

        // Then
        assertThat(pages).isNotEmpty();
        assertThat(pages).extracting(ScanPage::number).isSorted().doesNotHaveDuplicates();
        assertThat(pages).extracting(ScanPage::form).contains(Form.N5, Form.N119);
        assertThat(pages).allSatisfy(page -> {
            assertThat(page.width()).isPositive();
            assertThat(page.height()).isPositive();
            assertThat(page.unit()).isEqualTo("inch");
        });
    }

    private AnalyzeResult fixture(String name) throws IOException {
        JsonNode analyzeResult = objectMapper.readTree(new File(FIXTURES + name)).path("analyzeResult");
        return objectMapper.treeToValue(analyzeResult, AnalyzeResult.class);
    }

    private static ExtractedField field(List<ExtractedField> fields, ScanField scanField) {
        return fields.stream().filter(field -> field.field() == scanField).findFirst().orElseThrow();
    }

    private static AnalyzeResult result(List<Paragraph> paragraphs, KeyValuePair... pairs) {
        return new AnalyzeResult("prebuilt-layout", List.of(pairs), List.of(), paragraphs);
    }

    private static Paragraph footer(int page, String content) {
        return new Paragraph("pageFooter", content, List.of(new BoundingRegion(page, polygon(0.5, 11.1))));
    }

    private static Paragraph paragraph(String role, String content, int page, double top) {
        return new Paragraph(role, content, List.of(new BoundingRegion(page, polygon(0.8, top))));
    }

    private static KeyValuePair pair(String key, String value, double confidence, int page, double top) {
        List<BoundingRegion> regions = List.of(new BoundingRegion(page, polygon(0.8, top)));
        return new KeyValuePair(new Element(key, regions),
                                value == null ? null : new Element(value, regions),
                                confidence);
    }

    private static List<Double> polygon(double left, double top) {
        return List.of(left, top, left + 2, top, left + 2, top + 0.2, left, top + 0.2);
    }
}
