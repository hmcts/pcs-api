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
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Page;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Paragraph;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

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
            .returns("14 Acacia Avenue\tChorlton\tManchester\tGreater Manchester\tM21 9TB", ExtractedField::text)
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
            .returns("14 Acacia Avenue\tChorlton\tManchester\tGreater Manchester\tM21 9TB", ExtractedField::text)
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

    @Test
    void shouldPlaceTheGroundsOnPage5OfTheExampleScanEvenThoughNothingIsTicked() throws IOException {
        // When
        ExtractedField grounds = field(underTest.map(fixture("n5-n119-filled.json")), ScanField.POSSESSION_GROUNDS);

        // Then
        assertThat(grounds.outcome()).isEqualTo(FieldOutcome.MISSING);
        assertThat(grounds.text()).isNull();
        assertThat(grounds.pageNumber()).isEqualTo(5);
        assertThat(grounds.regions()).hasSize(N5Ground.values().length)
            .allSatisfy(region -> assertThat(region.page()).isEqualTo(5));
    }

    @Test
    void shouldKeepEveryGroundBoxAsARegionWhenSomeAreTicked() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(5, "N5 ENGLAND Claim form")),
            pair("rent arrears (online issue available)", ":selected:", 0.95, 5, 1.0),
            pair("trespass", ":unselected:", 0.95, 5, 1.3));

        // When
        ExtractedField grounds = field(underTest.map(result), ScanField.POSSESSION_GROUNDS);

        // Then
        assertThat(grounds.text()).isEqualTo("Rent arrears");
        assertThat(grounds.regions()).hasSize(2);
    }

    @Test
    void shouldPlaceTheFeesOnPage6OfTheExampleScanAndReadNothingFromIt() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(fixture("n5-n119-filled.json"));

        // Then
        assertThat(field(fields, ScanField.FEE_NOT_INCLUDED).regions()).hasSize(4);
        assertThat(field(fields, ScanField.FEE_PAYMENT_METHOD).regions()).hasSize(N5PaymentMethod.values().length);
        assertThat(field(fields, ScanField.FEE_ACCOUNT).regions()).isNotEmpty();
        assertThat(List.of(ScanField.FEE_NOT_INCLUDED, ScanField.FEE_PAYMENT_METHOD, ScanField.FEE_ACCOUNT))
            .allSatisfy(scanField -> {
                ExtractedField fee = field(fields, scanField);
                assertThat(fee.outcome()).isEqualTo(FieldOutcome.MISSING);
                assertThat(fee.text()).isNull();
                assertThat(fee.pageNumber()).isEqualTo(6);
                assertThat(fee.regions()).allSatisfy(region -> assertThat(region.page()).isEqualTo(6));
            });
    }

    @Test
    void shouldPlaceTheStatementOfTruthOnPage7OfTheExampleScanAndReadNothingFromIt() throws IOException {
        // When
        ExtractedField statement = field(underTest.map(fixture("n5-n119-filled.json")), ScanField.STATEMENT_OF_TRUTH);

        // Then
        assertThat(statement.outcome()).isEqualTo(FieldOutcome.MISSING);
        assertThat(statement.text()).isNull();
        assertThat(statement.pageNumber()).isEqualTo(7);
        assertThat(statement.regions()).hasSize(9).allSatisfy(region -> assertThat(region.page()).isEqualTo(7));
    }

    @Test
    void shouldReadHelpWithFeesAppliedForOnlineWithItsReference() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(6, "N5 ENGLAND Claim form")),
            pair("I have not included payment because", ":selected:", 0.99, 6, 2.0),
            pair("I have applied for Help with Fees online and my reference number is", ":selected:", 0.98, 6, 2.5),
            pair("Reference", "hwf-a1b-23c", 0.95, 6, 2.6),
            pair("H WF I am applying for Help with Fees, see attached form EX160 guidance.", ":unselected:", 0.97,
                 6, 3.0),
            pair("Other - please explain why", ":unselected:", 0.99, 6, 3.5));

        // When
        ExtractedField reason = field(underTest.map(result), ScanField.FEE_NOT_INCLUDED);

        // Then
        assertThat(reason.text()).isEqualTo("Help with Fees applied for online: HWF-A1B-23C");
        assertThat(reason.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
        assertThat(reason.confidence()).isEqualTo(0.95);
        assertThat(reason.pageNumber()).isEqualTo(6);
        assertThat(N5FeeReason.read(reason.text())).hasValueSatisfying(reading -> {
            assertThat(reading.reason()).isEqualTo(N5FeeReason.HWF_ONLINE);
            assertThat(reading.detail()).isEqualTo("HWF-A1B-23C");
        });
    }

    @Test
    void shouldReadTheExplanationOfTheOtherReasonFromAPairWithThatLabel() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(6, "N5 ENGLAND Claim form")),
            pair("Other - please explain why", ":selected:", 0.99, 6, 3.5),
            pair("Other - please explain why", "Account being opened", 0.91, 6, 3.7),
            pair("A debit or credit card payment", ":unselected:", 0.99, 6, 5.0));

        // When
        ExtractedField reason = field(underTest.map(result), ScanField.FEE_NOT_INCLUDED);

        // Then
        assertThat(reason.text()).isEqualTo("Other reason: Account being opened");
        assertThat(reason.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
        assertThat(reason.confidence()).isEqualTo(0.91);
        assertThat(reason.regions()).hasSize(2);
        assertThat(N5FeeReason.read(reason.text())).hasValueSatisfying(reading -> {
            assertThat(reading.reason()).isEqualTo(N5FeeReason.OTHER);
            assertThat(reading.detail()).isEqualTo("Account being opened");
        });
    }

    @Test
    void shouldReadTheExplanationOfTheOtherReasonFromTheParagraphsAfterTheBox() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(6, "N5 ENGLAND Claim form"),
                    paragraph(null, "Account being", 6, 3.8),
                    paragraph(null, "opened this week", 6, 4.1),
                    paragraph(null, "Which method of payment", 6, 5.2)),
            pair("Other - please explain why", ":selected:", 0.99, 6, 3.5),
            pair("A debit or credit card payment", ":unselected:", 0.99, 6, 5.0));

        // When
        ExtractedField reason = field(underTest.map(result), ScanField.FEE_NOT_INCLUDED);

        // Then
        assertThat(reason.text()).isEqualTo("Other reason: Account being opened this week");
        assertThat(reason.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
        assertThat(reason.regions()).hasSize(3);
    }

    @Test
    void shouldReadNoExplanationOfTheOtherReasonWhenNothingIsWrittenAfterTheBox() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(6, "N5 ENGLAND Claim form"), paragraph(null, "Which method of payment", 6, 5.2)),
            pair("Other - please explain why", ":selected:", 0.99, 6, 3.5),
            pair("A debit or credit card payment", ":unselected:", 0.99, 6, 5.0));

        // When
        ExtractedField reason = field(underTest.map(result), ScanField.FEE_NOT_INCLUDED);

        // Then
        assertThat(reason.text()).isEqualTo("Other reason");
    }

    @Test
    void shouldReadNoExplanationOfTheOtherReasonWhenOnlyThePrintedNextOptionFollowsTheBox() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(6, "N5 ENGLAND Claim form"), printedPaymentMethods()),
            pair("Other - please explain why", ":selected:", 0.99, 6, 4.3008),
            pair("A debit or credit card payment", ":unselected:", 0.99, 6, 5.2374));

        // When
        ExtractedField reason = field(underTest.map(result), ScanField.FEE_NOT_INCLUDED);

        // Then
        assertThat(reason.text()).isEqualTo("Other reason");
    }

    @Test
    void shouldReadOnlyTheHandwrittenExplanationBetweenTheOtherBoxAndTheNextOption() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(6, "N5 ENGLAND Claim form"),
                    paragraph(null, "Account being opened this week", 6, 4.62),
                    printedPaymentMethods()),
            pair("Other - please explain why", ":selected:", 0.99, 6, 4.3008),
            pair("A debit or credit card payment", ":unselected:", 0.99, 6, 5.2374));

        // When
        ExtractedField reason = field(underTest.map(result), ScanField.FEE_NOT_INCLUDED);

        // Then
        assertThat(reason.text()).isEqualTo("Other reason: Account being opened this week");
    }

    @Test
    void shouldNeverReadPrintedOptionTextAsTheExplanationOfTheOtherReason() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(6, "N5 ENGLAND Claim form"),
                    paragraph(null, "A debit or credit card payment I will pay over the phone", 6, 4.7),
                    paragraph(null, "Account being opened", 6, 4.9)),
            pair("Other - please explain why", ":selected:", 0.99, 6, 4.3008),
            pair("A debit or credit card payment", ":unselected:", 0.99, 6, 5.2374));

        // When
        ExtractedField reason = field(underTest.map(result), ScanField.FEE_NOT_INCLUDED);

        // Then
        assertThat(reason.text()).isEqualTo("Other reason: Account being opened");
    }

    @Test
    void shouldReadHelpWithFeesBeingAppliedForWithForm160() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(6, "N5 ENGLAND Claim form")),
            pair("H WF I am applying for Help with Fees, see attached form EX160 guidance.", ":selected:", 0.97,
                 6, 3.0),
            pair("Other - please explain why", ":unselected:", 0.99, 6, 3.5));

        // When
        ExtractedField reason = field(underTest.map(result), ScanField.FEE_NOT_INCLUDED);

        // Then
        assertThat(reason.text()).isEqualTo("Help with Fees being applied for, form EX160");
        assertThat(reason.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
    }

    @Test
    void shouldReadTheTickedPaymentMethodAndAskForCheckingWhenSeveralAreTicked() {
        // Given
        AnalyzeResult one = placed(
            List.of(footer(6, "N5 ENGLAND Claim form")),
            pair("A debit or credit card payment", ":selected:", 0.99, 6, 5.0),
            pair("I attached a cheque or postal order, made payable to 'HMCTS'", ":unselected:", 0.99, 6, 6.0));
        AnalyzeResult two = placed(
            List.of(footer(6, "N5 ENGLAND Claim form")),
            pair("A debit or credit card payment", ":selected:", 0.99, 6, 5.0),
            pair("I attached a cheque or postal order, made payable to 'HMCTS'", ":selected:", 0.99, 6, 6.0));

        // When
        ExtractedField method = field(underTest.map(one), ScanField.FEE_PAYMENT_METHOD);
        ExtractedField several = field(underTest.map(two), ScanField.FEE_PAYMENT_METHOD);

        // Then
        assertThat(method.text()).isEqualTo("Debit or credit card");
        assertThat(method.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
        assertThat(several.text()).isEqualTo("Debit or credit card");
        assertThat(several.outcome()).isEqualTo(FieldOutcome.LOW_CONFIDENCE);
    }

    @Test
    void shouldReadTheFeeAccountNumberWithItsPrefixAndTheReference() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(6, "N5 ENGLAND Claim form")),
            pair("Fee account details - for use by legal professionals Your account number", ":selected:", 0.99, 6,
                 8.0),
            pair("Your account number", "123 4567", 0.9, 6, 8.4),
            pair("Your reference (if applicable)", "CASE-42", 0.92, 6, 9.0));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(field(fields, ScanField.FEE_PAYMENT_METHOD).text()).isEqualTo("Fee account (PBA)");
        ExtractedField account = field(fields, ScanField.FEE_ACCOUNT);
        assertThat(account.text()).isEqualTo("Account number: PBA1234567\nReference: CASE-42");
        assertThat(account.confidence()).isEqualTo(0.9);
        assertThat(FeeAccountReading.read(account.text())).hasValueSatisfying(reading -> {
            assertThat(reading.accountNumber()).isEqualTo("PBA1234567");
            assertThat(reading.reference()).isEqualTo("CASE-42");
        });
    }

    @Test
    void shouldNotTakeThePrintedPbaPrefixForTheReference() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(6, "N5 ENGLAND Claim form")),
            pair("Your reference (if applicable)", "PBA", 0.99, 6, 9.0));

        // When
        ExtractedField account = field(underTest.map(result), ScanField.FEE_ACCOUNT);

        // Then
        assertThat(account.outcome()).isEqualTo(FieldOutcome.MISSING);
        assertThat(account.regions()).hasSize(1);
    }

    @Test
    void shouldReadTheStatementOfTruthSignedByALegalRepresentative() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(7, "N5 ENGLAND Claim form")),
            pair("I believe that the facts stated in this claim form and any attached sheets are true.",
                 ":unselected:", 0.99, 7, 1.8),
            pair("The claimant(s) believe(s) that the facts stated in this claim form and any attached sheets are "
                     + "true. I am authorised by the claimant(s) to sign this statement.", ":selected:", 0.98, 7, 2.4),
            pair("Claimant", ":unselected:", 0.99, 7, 4.5),
            pair("Litigation friend (where Claimant is a child or a protected party)", ":unselected:", 0.99, 7, 4.8),
            pair("Claimant's legal representative (as defined by CPR 2.3(1))", ":selected:", 0.97, 7, 5.1),
            pair("Date", "01/03/2026", 0.96, 7, 5.6),
            pair("Full name", "Sarah Okafor", 0.95, 7, 6.8),
            pair("Name of claimant's legal representative's firm", "Okafor & Co", 0.94, 7, 7.4),
            pair("If signing on behalf of firm or company, give position or office held", "Partner", 0.93, 7, 8.3));

        // When
        ExtractedField statement = field(underTest.map(result), ScanField.STATEMENT_OF_TRUTH);

        // Then
        assertThat(statement.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
        assertThat(statement.pageNumber()).isEqualTo(7);
        assertThat(statement.confidence()).isEqualTo(0.93);
        assertThat(statement.regions()).hasSize(9);
        assertThat(StatementOfTruthReading.read(statement.text())).hasValueSatisfying(reading -> {
            assertThat(reading.statement()).isEqualTo(N5Statement.AGREED);
            assertThat(reading.signer()).isEqualTo(N5Signer.LEGAL_REPRESENTATIVE);
            assertThat(reading.fullName()).isEqualTo("Sarah Okafor");
            assertThat(reading.position()).isEqualTo("Partner");
            assertThat(reading.firmName()).isEqualTo("Okafor & Co");
            assertThat(reading.dateSigned()).isEqualTo(LocalDate.of(2026, 3, 1));
        });
    }

    @Test
    void shouldReadALitigationFriendWhoBelievesTheFactsAndADateInSeparateBoxes() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(7, "N5 ENGLAND Claim form")),
            pair("I believe that the facts stated in this claim form and any attached sheets are true.",
                 ":selected:", 0.99, 7, 1.8),
            pair("The claimant(s) believe(s) that the facts stated in this claim form and any attached sheets are "
                     + "true. I am authorised by the claimant(s) to sign this statement.", ":unselected:", 0.98, 7,
                 2.4),
            pair("Litigation friend (where Claimant is a child or a protected party)", ":selected:", 0.99, 7, 4.8),
            pair("Day", "03", 0.96, 7, 6.0),
            pair("Month", "11", 0.96, 7, 6.0),
            pair("Year", "2026", 0.96, 7, 6.0),
            pair("Full name", "Joan Raman", 0.95, 7, 6.8));

        // When
        ExtractedField statement = field(underTest.map(result), ScanField.STATEMENT_OF_TRUTH);

        // Then
        assertThat(StatementOfTruthReading.read(statement.text())).hasValueSatisfying(reading -> {
            assertThat(reading.statement()).isEqualTo(N5Statement.BELIEVE_TRUE);
            assertThat(reading.signer()).isEqualTo(N5Signer.LITIGATION_FRIEND);
            assertThat(reading.fullName()).isEqualTo("Joan Raman");
            assertThat(reading.position()).isNull();
            assertThat(reading.dateSigned()).isEqualTo(LocalDate.of(2026, 11, 3));
        });
    }

    @Test
    void shouldNotReadTheSigningBoxesOfAnotherPageAsTheStatementOfTruth() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(2, "N5 ENGLAND Claim form")),
            pair("Full name", "Someone Else", 0.95, 2, 2.0));

        // When
        ExtractedField statement = field(underTest.map(result), ScanField.STATEMENT_OF_TRUTH);

        // Then
        assertThat(statement.outcome()).isEqualTo(FieldOutcome.MISSING);
        assertThat(statement.regions()).isEmpty();
    }

    @Test
    void shouldKeepANameThatIsAlsoAWordPrintedOnTheForm() {
        // Given
        List<Paragraph> paragraphs = List.of(
            footer(1, "N5 ENGLAND Claim form"),
            paragraph("sectionHeading", "First claimant", 1, 0.5),
            paragraph("sectionHeading", "First defendant", 1, 3.0));
        AnalyzeResult result = result(
            paragraphs,
            pair("First name(s)", "Jane", 0.9, 1, 1.0), pair("Last name", "Day", 0.9, 1, 1.5),
            pair("First name(s)", "Mr", 0.9, 1, 3.5), pair("Last name", "Other", 0.9, 1, 4.0));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(field(fields, ScanField.CLAIMANT_NAME).text()).isEqualTo("Jane\tDay");
        assertThat(field(fields, ScanField.DEFENDANT_NAMES).text()).isEqualTo("Mr\tOther");
    }

    @Test
    void shouldNotTakeTheFirmNameForTheSignersNameWhenNoSignerIsTicked() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(7, "N5 ENGLAND Claim form")),
            pair("I believe that the facts stated in this claim form and any attached sheets are true.",
                 ":selected:", 0.99, 7, 1.8),
            pair("Claimant", ":unselected:", 0.99, 7, 4.5),
            pair("Claimant's legal representative (as defined by CPR 2.3(1))", ":unselected:", 0.97, 7, 5.1),
            pair("Full name", null, 0.95, 7, 6.8),
            pair("Name of claimant's legal representative's firm", "Russell Cooke", 0.94, 7, 7.4));

        // When
        ExtractedField statement = field(underTest.map(result), ScanField.STATEMENT_OF_TRUTH);

        // Then
        assertThat(StatementOfTruthReading.read(statement.text())).hasValueSatisfying(reading -> {
            assertThat(reading.fullName()).isNull();
            assertThat(reading.firmName()).isEqualTo("Russell Cooke");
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

    private static AnalyzeResult placed(List<Paragraph> paragraphs, KeyValuePair... pairs) {
        List<Page> pages = IntStream.rangeClosed(1, 9)
            .mapToObj(number -> new Page(number, 8.2639, 11.6806, "inch", List.of()))
            .toList();
        return new AnalyzeResult("prebuilt-layout", List.of(pairs), pages, paragraphs);
    }

    private static Paragraph printedPaymentMethods() {
        return paragraph(null, ":unselected: A debit or credit card payment :unselected: I will pay over the phone, "
            + "please call me on this number", 6, 5.2131);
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
