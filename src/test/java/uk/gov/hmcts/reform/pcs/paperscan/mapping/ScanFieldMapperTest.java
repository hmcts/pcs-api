package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.BoundingRegion;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Element;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.KeyValuePair;

import java.io.File;
import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ScanFieldMapperTest {

    private static final File FIXTURE = new File("wiremock/__files/ai-gateway/n5-n119-analyze-result.json");

    private final ObjectMapper objectMapper = new JacksonConfiguration().getMapper();

    private ScanFieldMapper underTest;

    @BeforeEach
    void setUp() {
        underTest = new ScanFieldMapper();
    }

    @Test
    void shouldMapEveryFieldFromTheRecordedN5AndN119Result() throws IOException {
        // Given
        AnalyzeResult result = loadFixture();

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(fields).extracting(ExtractedField::field).containsExactly(ScanField.values());
        assertThat(field(fields, ScanField.PROPERTY_ADDRESS))
            .returns("The claimant is claiming possession of:", ExtractedField::printedLabel)
            .returns("14 Acacia Avenue\nManchester\nM14 5TB", ExtractedField::text)
            .returns(1, ExtractedField::pageNumber)
            .returns(FieldOutcome.EXTRACTED, ExtractedField::outcome);
        assertThat(field(fields, ScanField.CLAIMANT_NAME).text()).isEqualTo("Greenfield Housing Association");
        assertThat(field(fields, ScanField.DEFENDANT_NAMES).text()).isEqualTo("John Smith and Jane Smith");
        assertThat(field(fields, ScanField.RENT_AMOUNT).text()).isEqualTo("£120.50");
        assertThat(field(fields, ScanField.RENT_FREQUENCY))
            .returns("weekly", ExtractedField::text)
            .returns(2, ExtractedField::pageNumber);
        assertThat(field(fields, ScanField.TOTAL_ARREARS).text()).isEqualTo("£1,445.00");
    }

    @Test
    void shouldFlagAValueReadWithLowConfidence() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(loadFixture());

        // Then
        assertThat(field(fields, ScanField.TENANCY_START_DATE))
            .returns("1 March 2019", ExtractedField::text)
            .returns(0.712, ExtractedField::confidence)
            .returns(FieldOutcome.LOW_CONFIDENCE, ExtractedField::outcome);
    }

    @Test
    void shouldReportAFieldAsMissingWhenNoLabelMatches() {
        // Given
        AnalyzeResult result = result(pair("Court fee", "£355.00", 0.97, 1));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(fields).allSatisfy(field -> {
            assertThat(field.outcome()).isEqualTo(FieldOutcome.MISSING);
            assertThat(field.text()).isNull();
        });
    }

    @Test
    void shouldReportAFieldAsMissingWhenItsLabelHasNoValue() {
        // Given
        AnalyzeResult result = result(pair("Total arrears", null, 0.6, 2));

        // When
        ExtractedField arrears = field(underTest.map(result), ScanField.TOTAL_ARREARS);

        // Then
        assertThat(arrears.outcome()).isEqualTo(FieldOutcome.MISSING);
        assertThat(arrears.printedLabel()).isEqualTo("Total arrears");
        assertThat(arrears.pageNumber()).isEqualTo(2);
    }

    @Test
    void shouldReportAValueThatCannotBeUnderstoodAsUnreadable() {
        // Given
        AnalyzeResult result = result(pair("The rent is", "see attached schedule", 0.95, 2));

        // When
        ExtractedField rent = field(underTest.map(result), ScanField.RENT_AMOUNT);

        // Then
        assertThat(rent.outcome()).isEqualTo(FieldOutcome.UNREADABLE);
        assertThat(rent.text()).isEqualTo("see attached schedule");
    }

    @Test
    void shouldMatchLabelsRegardlessOfCaseApostrophesBracketsAndSmallTypos() {
        // Given
        AnalyzeResult result = result(
            pair("DEFENDANT'S NAME", "Alex Brown", 0.9, 1),
            pair("Claimants name", "Acme Lettings Ltd", 0.9, 1),
            pair("Total rent arrers", "£500", 0.9, 2),
            pair("Date tenancy began:", "01/02/2018", 0.9, 2));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(field(fields, ScanField.DEFENDANT_NAMES).text()).isEqualTo("Alex Brown");
        assertThat(field(fields, ScanField.CLAIMANT_NAME).text()).isEqualTo("Acme Lettings Ltd");
        assertThat(field(fields, ScanField.TOTAL_ARREARS).text()).isEqualTo("£500");
        assertThat(field(fields, ScanField.TENANCY_START_DATE).text()).isEqualTo("01/02/2018");
    }

    @Test
    void shouldPreferAPairWithAValueOverAHeadingWithTheSameLabel() {
        // Given
        AnalyzeResult result = result(
            pair("Total arrears", null, 0.99, 1),
            pair("Total arrears", "£800.00", 0.6, 2));

        // When
        ExtractedField arrears = field(underTest.map(result), ScanField.TOTAL_ARREARS);

        // Then
        assertThat(arrears.text()).isEqualTo("£800.00");
        assertThat(arrears.pageNumber()).isEqualTo(2);
        assertThat(arrears.outcome()).isEqualTo(FieldOutcome.LOW_CONFIDENCE);
    }

    @Test
    void shouldNotReadTheRentAmountFromTheRentArrearsLabel() {
        // Given
        AnalyzeResult result = result(pair("Rent arrears", "£1,000.00", 0.9, 2));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(field(fields, ScanField.RENT_AMOUNT).outcome()).isEqualTo(FieldOutcome.MISSING);
        assertThat(field(fields, ScanField.TOTAL_ARREARS).text()).isEqualTo("£1,000.00");
    }

    @Test
    void shouldGiveAPairToOnlyTheFieldItsLabelMatchesBest() {
        // Given
        AnalyzeResult result = result(pair("Rent payable", "weekly", 0.9, 2));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(field(fields, ScanField.RENT_FREQUENCY).text()).isEqualTo("weekly");
        assertThat(field(fields, ScanField.RENT_AMOUNT).outcome()).isEqualTo(FieldOutcome.MISSING);
    }

    @Test
    void shouldPreferTheClosestLabelWhenSeveralPairsMatch() {
        // Given
        AnalyzeResult result = result(
            pair("Rent payable", "monthly", 0.9, 2),
            pair("Rent", "£90", 0.9, 2),
            pair("Rent amount", "£450.00", 0.7, 2));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(field(fields, ScanField.RENT_AMOUNT).text()).isEqualTo("£450.00");
        assertThat(field(fields, ScanField.RENT_FREQUENCY).text()).isEqualTo("monthly");
    }

    @Test
    void shouldNotConfuseTheClaimantsLabelWithTheDefendantsLabel() {
        // Given
        AnalyzeResult result = result(pair("Defendant(s) name(s)", "Sam Jones", 0.9, 1));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(field(fields, ScanField.CLAIMANT_NAME).outcome()).isEqualTo(FieldOutcome.MISSING);
        assertThat(field(fields, ScanField.DEFENDANT_NAMES).text()).isEqualTo("Sam Jones");
    }

    @Test
    void shouldReturnEveryFieldAsMissingForAnEmptyResult() {
        // When
        List<ExtractedField> fields = underTest.map(new AnalyzeResult("prebuilt-layout", null, null));

        // Then
        assertThat(fields).hasSize(ScanField.values().length)
            .allMatch(field -> field.outcome() == FieldOutcome.MISSING);
    }

    private AnalyzeResult loadFixture() throws IOException {
        JsonNode analyzeResult = objectMapper.readTree(FIXTURE).path("analyzeResult");
        return objectMapper.treeToValue(analyzeResult, AnalyzeOperation.AnalyzeResult.class);
    }

    private static ExtractedField field(List<ExtractedField> fields, ScanField scanField) {
        return fields.stream().filter(field -> field.field() == scanField).findFirst().orElseThrow();
    }

    private static AnalyzeResult result(KeyValuePair... pairs) {
        return new AnalyzeResult("prebuilt-layout", List.of(pairs), List.of());
    }

    private static KeyValuePair pair(String key, String value, double confidence, int page) {
        List<BoundingRegion> regions = List.of(new BoundingRegion(page));
        return new KeyValuePair(new Element(key, regions),
                                value == null ? null : new Element(value, regions),
                                confidence);
    }
}
