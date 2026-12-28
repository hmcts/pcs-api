package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.BoundingRegion;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Element;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.KeyValuePair;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Line;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Page;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Paragraph;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Span;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Table;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Word;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The particulars of claim: what is written under a question, the notice, the underlessee or mortgagee, the claim in
 * the alternative to possession, the attached schedule of arrears, the statement of truth of the N119 and the Wales
 * form, on the real results of the filled scans and on small results made for one case each.
 */
class ScanFieldMapperParticularsTest {

    private static final String RESULTS = "wiremock/__files/document-intelligence/";
    private static final double CONFIDENT = 0.99;

    private final ObjectMapper objectMapper = new JacksonConfiguration().getMapper();
    private final ScanFieldMapper underTest = new ScanFieldMapper();

    @Test
    void shouldReadWhatIsWrittenUnderEachQuestionAndOutlineTheLinesItWasReadFrom() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(scan("private-landlord-arrears"));

        // Then
        ExtractedField reasons = field(fields, ScanField.GROUND_REASONS);
        assertThat(reasons.text()).startsWith("The claimants rely on grounds 8, 10 and 11 of Schedule 2")
            .contains("\n\nGround 8: when the notice was served").contains("\n\nGround 11: the defendants");
        assertThat(reasons).returns(11, ExtractedField::pageNumber).returns(FieldOutcome.EXTRACTED,
                                                                              ExtractedField::outcome);
        assertThat(reasons.regions()).isNotEmpty().allSatisfy(region -> {
            assertThat(region.page()).isEqualTo(11);
            assertThat(region.polygon()).hasSize(8);
        });
        assertThat(field(fields, ScanField.ARREARS_RECOVERY).text()).startsWith("Reminder letters were sent");
        assertThat(field(fields, ScanField.DEFENDANT_CIRCUMSTANCES).text()).startsWith("The first defendant works");
        assertThat(field(fields, ScanField.CLAIMANT_CIRCUMSTANCES).text())
            .startsWith("The claimants are private landlords");
    }

    @Test
    void shouldNotTakeThePrintedTextOfTheFormOrTheNextQuestionAsWhatWasWritten() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(scan("legal-rep-org-claimant"));

        // Then
        assertThat(field(fields, ScanField.CLAIMANT_CIRCUMSTANCES).text())
            .startsWith("The claimant is a registered provider of social housing")
            .doesNotContain("Forfeiture").doesNotContain("underlessee");
        assertThat(field(fields, ScanField.ALTERNATIVES_REASON).text())
            .startsWith("The conduct is set out in section 4.1").doesNotContain("Statement of truth");
        assertThat(field(fields, ScanField.GROUND_REASONS).text()).doesNotContain("Details are set out below");
    }

    @Test
    void shouldReadOnlyTheWritingOfAParagraphThatDocumentIntelligenceMergedWithTheHeading() {
        // Given
        String heading = "8.1 The claimant is asking the court to take the following financial or other information "
            + "into account when making its decision whether or not to grant an order for possession:";
        String written = "The claimant owns one flat and relies on the rent.";
        AnalyzeResult result = withLines(heading + " " + written, 9,
                                         List.of("8.1 The claimant is asking the court to take the following",
                                                 "financial or other information into account when making its",
                                                 "decision whether or not to grant an order for possession:",
                                                 "The claimant owns one flat", "and relies on the rent."));

        // When
        ExtractedField field = field(underTest.map(result), ScanField.CLAIMANT_CIRCUMSTANCES);

        // Then
        assertThat(field.text()).isEqualTo(written);
        assertThat(field.regions()).hasSize(2);
        assertThat(field.regions()).extracting(region -> region.polygon().get(1))
            .as("the fourth and fifth lines, as fractions of the height of the page")
            .containsExactly(0.3424, 0.4281);
    }

    @Test
    void shouldStopTheWritingAtTheNextNumberedQuestionAndAtAHeading() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(9, "N119 Particulars of claim"),
                    paragraph(null, "5. The following steps have already been taken to recover any arrears:", 9, 1),
                    paragraph(null, "Letters were sent.", 9, 2),
                    paragraph(null, "Then a call was made.", 9, 3),
                    paragraph("sectionHeading", "About the defendant", 9, 4),
                    paragraph(null, "Not part of the answer.", 9, 5)));

        // When
        ExtractedField field = field(underTest.map(result), ScanField.ARREARS_RECOVERY);

        // Then
        assertThat(field.text()).isEqualTo("Letters were sent.\n\nThen a call was made.");
    }

    @Test
    void shouldReportAQuestionWithNothingWrittenUnderItAsMissing() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(9, "N119 Particulars of claim"),
                    paragraph(null, "5. The following steps have already been taken to recover any arrears:", 9, 1),
                    paragraph(null, "6. The appropriate :selected: notice to quit :unselected: other", 9, 3)));

        // When
        ExtractedField field = field(underTest.map(result), ScanField.ARREARS_RECOVERY);

        // Then
        assertThat(field.outcome()).isEqualTo(FieldOutcome.MISSING);
    }

    @Test
    void shouldReadTheNoticeTypeAndTheDayItWasServed() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(scan("private-landlord-arrears"));

        // Then
        ExtractedField notice = field(fields, ScanField.NOTICE);
        assertThat(NoticeReading.read(notice.text())).hasValueSatisfying(reading -> {
            assertThat(reading.type()).isEqualTo(NoticeReading.Type.NOTICE_SEEKING_POSSESSION);
            assertThat(reading.dateServed()).hasToString("2026-09-03");
        });
        assertThat(notice.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
    }

    @Test
    void shouldReadTheWordsWrittenBesideOtherNotice() throws IOException {
        // When
        ExtractedField notice = field(underTest.map(scan("mortgage-claim")), ScanField.NOTICE);

        // Then
        assertThat(NoticeReading.read(notice.text())).hasValueSatisfying(reading -> {
            assertThat(reading.type()).isEqualTo(NoticeReading.Type.OTHER);
            assertThat(reading.otherText()).isEqualTo("Letter under the mortgage arrears pre-action protocol");
            assertThat(reading.dateServed()).hasToString("2026-10-01");
        });
    }

    @Test
    void shouldNotReadANoticeWhenTwoTypesAreTickedAndNoDayServedIsWritten() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(9, "N119 Particulars of claim"),
                    paragraph(null, "6. The appropriate :selected: notice to quit :selected: notice seeking possession",
                              9, 1)),
            pair("notice to quit", ":selected:", CONFIDENT, 9, 2),
            pair("notice seeking possession", ":selected:", CONFIDENT, 9, 3));

        // When
        ExtractedField notice = field(underTest.map(result), ScanField.NOTICE);

        // Then
        assertThat(notice.outcome()).isEqualTo(FieldOutcome.UNREADABLE);
        assertThat(NoticeReading.read(notice.text())).isEmpty();
    }

    @Test
    void shouldReadTheClaimForDemotionWithItsSectionOfTheHousingActAndTheClaimantItIsMadeBy() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(scan("legal-rep-org-claimant"));

        // Then
        assertThat(AlternativesReading.read(field(fields, ScanField.ALTERNATIVES_TO_POSSESSION).text()))
            .hasValueSatisfying(reading -> {
                assertThat(reading.demotion()).isTrue();
                assertThat(reading.suspension()).isFalse();
                assertThat(reading.demotionAct()).isEqualTo("SECTION_6A_2");
                assertThat(reading.suspensionAct()).isNull();
                assertThat(reading.claimantKind()).isEqualTo(AlternativesReading.ClaimantKind.REGISTERED_PROVIDER);
            });
        assertThat(ExpressTermsReading.read(field(fields, ScanField.EXPRESS_TERMS).text()))
            .hasValueSatisfying(reading -> {
                assertThat(reading.served()).isTrue();
                assertThat(reading.details()).startsWith("A statement of the express terms");
            });
        assertThat(field(fields, ScanField.ALTERNATIVES_REASON).text()).startsWith("The conduct is set out");
    }

    @Test
    void shouldReadNoClaimInTheAlternativeWhenTheFormsAnswerNo() throws IOException {
        // When
        ExtractedField field = field(underTest.map(scan("private-landlord-arrears")),
                                     ScanField.ALTERNATIVES_TO_POSSESSION);

        // Then
        assertThat(AlternativesReading.read(field.text())).hasValueSatisfying(reading -> {
            assertThat(reading.demotion()).isFalse();
            assertThat(reading.suspension()).isFalse();
        });
        assertThat(field.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
    }

    @Test
    void shouldFlagDemotionAnswersThatDisagree() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(5, "N5 ENGLAND Claim form"), footer(14, "N119 Particulars of claim"),
                    paragraph(null, "3.3 Is the claimant claiming demotion of tenancy? :selected: Yes :unselected: No",
                              5, 1),
                    paragraph(null, "11. The :unselected: demotion claim :unselected: suspension claim", 14, 1)),
            pair("Yes", ":unselected:", CONFIDENT, 5, 2), pair("No", ":selected:", CONFIDENT, 5, 3),
            pair("demotion claim", ":selected:", CONFIDENT, 14, 2));

        // When
        ExtractedField field = field(underTest.map(result), ScanField.ALTERNATIVES_TO_POSSESSION);

        // Then
        assertThat(field.outcome()).isEqualTo(FieldOutcome.LOW_CONFIDENCE);
    }

    @Test
    void shouldReadWhetherThereIsAnUnderlesseeOrMortgageeAndWhoTheyAre() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(13, "N119 Particulars of claim"),
                    paragraph(null, "9.1 :unselected: There is no underlessee or mortgagee entitled to claim relief "
                        + "against forfeiture. or :selected: Give the name and address of person", 13, 1)),
            pair("There is no underlessee or mortgagee entitled to claim relief against forfeiture.", ":unselected:",
                 CONFIDENT, 13, 2),
            pair("Give the name and address of person who is entitled to claim relief against forfeiture",
                 ":selected:", CONFIDENT, 13, 3),
            pair("Name", "Halifax Building Society", CONFIDENT, 13, 4),
            pair("First line of address", "1 Bank Street", CONFIDENT, 13, 5),
            pair("Town or city", "Leeds", CONFIDENT, 13, 6),
            pair("Postcode", "LS1 1AA", CONFIDENT, 13, 7));

        // When
        ExtractedField field = field(underTest.map(result), ScanField.UNDERLESSEE_OR_MORTGAGEE);

        // Then
        assertThat(UnderlesseeReading.read(field.text())).hasValueSatisfying(reading -> {
            assertThat(reading.present()).isTrue();
            assertThat(reading.name()).isEqualTo("Halifax Building Society");
            assertThat(reading.addressBoxes()).isEqualTo("1 Bank Street\t\tLeeds\t\tLS1 1AA");
        });
        assertThat(field.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
    }

    @Test
    void shouldReadThatThereIsNoUnderlesseeOrMortgagee() throws IOException {
        // When
        ExtractedField field = field(underTest.map(scan("private-landlord-arrears")),
                                     ScanField.UNDERLESSEE_OR_MORTGAGEE);

        // Then
        assertThat(UnderlesseeReading.read(field.text())).hasValueSatisfying(
            reading -> assertThat(reading.present()).isFalse());
    }

    @Test
    void shouldReadTheScheduleOfArrearsAndTakeTheTotalFromItsLastBalance() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(scan("private-landlord-arrears"));

        // Then
        ExtractedField schedule = field(fields, ScanField.ARREARS_SCHEDULE);
        assertThat(ArrearsScheduleReading.read(schedule.text())).hasValueSatisfying(reading -> {
            assertThat(reading.rows()).hasSize(19);
            assertThat(reading.closingBalance()).hasValueSatisfying(
                closing -> assertThat(closing).isEqualByComparingTo("6500.00"));
            assertThat(reading.addsUp()).isTrue();
            assertThat(reading.inDateOrder()).isTrue();
            assertThat(reading.balanceOn(java.time.LocalDate.parse("2026-09-03"))).hasValueSatisfying(
                balance -> assertThat(balance).isEqualByComparingTo("4075.00"));
        });
        assertThat(schedule).returns(FieldOutcome.EXTRACTED, ExtractedField::outcome).returns(18,
                                                                                           ExtractedField::pageNumber);
        assertThat(schedule.regions()).isNotEmpty();
        assertThat(ScanValueParser.money(field(fields, ScanField.TOTAL_ARREARS).text())).hasValueSatisfying(
            total -> assertThat(total).isEqualByComparingTo("6500.00"));
    }

    @Test
    void shouldTakeTheTotalFromTheScheduleOfTheWalesScanThatHasNoLabelledTotal() throws IOException {
        // When
        ExtractedField total = field(underTest.map(scan("wales-property")), ScanField.TOTAL_ARREARS);

        // Then
        assertThat(total.text()).isEqualTo("4425.00");
        assertThat(total.printedLabel()).contains("last row");
    }

    @Test
    void shouldFlagAScheduleWhoseBalancesDoNotAddUpOrWhoseDatesAreOutOfOrder() throws IOException {
        // When
        ExtractedField schedule = field(underTest.map(scan("handwritten")), ScanField.ARREARS_SCHEDULE);

        // Then
        assertThat(schedule.outcome()).isEqualTo(FieldOutcome.LOW_CONFIDENCE);
        assertThat(ArrearsScheduleReading.read(schedule.text())).hasValueSatisfying(reading -> {
            assertThat(reading.addsUp()).isFalse();
            assertThat(reading.inDateOrder()).isFalse();
        });
    }

    @Test
    void shouldReadAScheduleWithMarksAndStraySymbolsInItsCellsAndNoBalanceOnTheLastRow() {
        // Given
        List<Cell> cells = new ArrayList<>();
        row(cells, 0, "Date", "Description", "Amount due (£)", "Amount paid (£)", "Balance (£)");
        row(cells, 1, "01/05/2026", "Rent due", "725.00", ":selected:", "725.00");
        row(cells, 2, "06/05/2026", "Payment received", "", "·100.00", "625.00");
        row(cells, 3, "01/06/2026", "Rent due", "725.00", "", "");
        row(cells, 4, "", "Total", "1,450.00", "100.00", "1,350.00");
        AnalyzeResult result = tableResult(cells, 5);

        // When
        ExtractedField schedule = field(underTest.map(result), ScanField.ARREARS_SCHEDULE);

        // Then
        assertThat(ArrearsScheduleReading.read(schedule.text())).hasValueSatisfying(reading -> {
            assertThat(reading.rows()).hasSize(3);
            assertThat(reading.rows().get(1).paid()).isEqualByComparingTo("100.00");
            assertThat(reading.closingBalance()).hasValueSatisfying(
                closing -> assertThat(closing).isEqualByComparingTo("1350.00"));
        });
        assertThat(schedule.outcome()).isEqualTo(FieldOutcome.LOW_CONFIDENCE);
    }

    @Test
    void shouldNotTakeATableThatIsNotAScheduleOfArrears() {
        // Given
        List<Cell> cells = new ArrayList<>();
        row(cells, 0, "Day", "Month", "Year");
        row(cells, 1, "03", "09", "2026");

        // When
        List<ExtractedField> fields = underTest.map(tableResult(cells, 3));

        // Then
        assertThat(field(fields, ScanField.ARREARS_SCHEDULE).outcome()).isEqualTo(FieldOutcome.MISSING);
        assertThat(field(fields, ScanField.TOTAL_ARREARS).outcome()).isEqualTo(FieldOutcome.MISSING);
    }

    @Test
    void shouldCrossCheckTheStatementOfTruthOfTheClaimFormWithTheOneOnTheLastPageOfTheN119() throws IOException {
        // When
        ExtractedField statement = field(underTest.map(scan("legal-rep-org-claimant")), ScanField.STATEMENT_OF_TRUTH);

        // Then
        assertThat(statement.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
        assertThat(StatementOfTruthReading.read(statement.text())).hasValueSatisfying(reading -> {
            assertThat(reading.signer()).isEqualTo(N5Signer.LEGAL_REPRESENTATIVE);
            assertThat(reading.fullName()).isEqualTo("Rowena Ledgerfield");
        });
        assertThat(statement.pageNumber()).isEqualTo(7);
    }

    @Test
    void shouldPreferTheClaimFormsStatementAndFlagAnN119ThatDisagreesWithIt() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(7, "N5 ENGLAND Claim form"), footer(9, "N119 Particulars of claim")),
            pair("I believe that the facts stated in this claim form and any attached sheets are true.",
                 ":selected:", CONFIDENT, 7, 1),
            pair("Claimant", ":selected:", CONFIDENT, 7, 2),
            pair("Full name", "Priya Raman", CONFIDENT, 7, 3),
            pair("I believe that the facts stated in these particulars of claim are true.", ":selected:", CONFIDENT,
                 9, 1),
            pair("Claimant", ":selected:", CONFIDENT, 9, 2),
            pair("Full name", "Priyanka Raman", CONFIDENT, 9, 3),
            pair("If signing on behalf of firm or company give position or office held", "Landlord", CONFIDENT, 9,
                 4));

        // When
        ExtractedField statement = field(underTest.map(result), ScanField.STATEMENT_OF_TRUTH);

        // Then
        assertThat(statement.outcome()).isEqualTo(FieldOutcome.LOW_CONFIDENCE);
        assertThat(StatementOfTruthReading.read(statement.text())).hasValueSatisfying(reading -> {
            assertThat(reading.fullName()).isEqualTo("Priya Raman");
            assertThat(reading.position()).isEqualTo("Landlord");
        });
    }

    @Test
    void shouldUseTheN119sStatementWhenTheClaimFormsIsBlank() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(9, "N119 Particulars of claim")),
            pair("I believe that the facts stated in these particulars of claim are true.", ":selected:", CONFIDENT,
                 9, 1),
            pair("Claimant", ":selected:", CONFIDENT, 9, 2),
            pair("Full name", null, CONFIDENT, 9, 3),
            pair("Name of claimant's legal representative's firm", "Priya Raman", CONFIDENT, 9, 4));

        // When
        ExtractedField statement = field(underTest.map(result), ScanField.STATEMENT_OF_TRUTH);

        // Then
        assertThat(StatementOfTruthReading.read(statement.text())).hasValueSatisfying(reading -> {
            assertThat(reading.fullName()).as("the name is not a firm when the signer is not a legal representative")
                .isEqualTo("Priya Raman");
            assertThat(reading.firmName()).isNull();
            assertThat(reading.statement()).isEqualTo(N5Statement.BELIEVE_TRUE);
        });
    }

    @Test
    void shouldReadTheTypeOfOccupationContractAndTheDateItBeganFromQuestion3aOfTheWalesForm() throws IOException {
        // When
        List<ExtractedField> fields = underTest.map(scan("wales-property"));

        // Then
        ExtractedField type = field(fields, ScanField.TENANCY_TYPE);
        assertThat(type.text()).isEqualTo("periodic standard occupation contract");
        assertThat(type.outcome()).isEqualTo(FieldOutcome.EXTRACTED);
        assertThat(ScanValueParser.date(field(fields, ScanField.TENANCY_START_DATE).text())).hasValueSatisfying(
            date -> assertThat(date).hasToString("2023-09-01"));
    }

    @Test
    void shouldReadTheWalesRentPeriodFromTheWordTheCircledMarkSitsOn() throws IOException {
        // When
        ExtractedField period = field(underTest.map(scan("wales-property")), ScanField.RENT_FREQUENCY);

        // Then
        assertThat(period.text()).isEqualTo("month");
        assertThat(period.outcome()).isNotEqualTo(FieldOutcome.UNREADABLE);
    }

    @Test
    void shouldLeaveTheWalesRentPeriodEmptyAndFlagItWithTheTextReadWhenTheMarkIsOnNoWord() throws IOException {
        // Given
        ObjectNode analyzeResult = (ObjectNode) objectMapper.readTree(new File(RESULTS + "wales-property.json"))
            .path("analyzeResult");
        ArrayNode marks = (ArrayNode) analyzeResult.path("pages").get(8).path("selectionMarks");
        for (JsonNode mark : marks) {
            if (mark.path("polygon").get(1).asDouble() > 5.3 && mark.path("polygon").get(1).asDouble() < 6.2) {
                ArrayNode polygon = (ArrayNode) mark.path("polygon");
                polygon.removeAll();
                List.of(1.0, 5.5, 1.3, 5.5, 1.3, 5.8, 1.0, 5.8).forEach(polygon::add);
            }
        }
        AnalyzeResult result = objectMapper.treeToValue(analyzeResult, AnalyzeResult.class);

        // When
        ExtractedField period = field(underTest.map(result), ScanField.RENT_FREQUENCY);

        // Then
        assertThat(period.outcome()).isEqualTo(FieldOutcome.UNREADABLE);
        assertThat(period.text()).contains("is payable each (week) (fortnight) (month)");
        assertThat(ScanValueParser.frequency(period.text())).isEmpty();
    }

    @Test
    void shouldGiveAPageThatPrintsNoFooterTheFormOfThePagesBeforeItUpToTheLastPageOfTheForm() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(9, "N119 WALES Particulars of claim"),
                    paragraph(null, "5. The following steps have already been taken to recover any arrears:", 10, 1),
                    paragraph(null, "Letters were sent.", 10, 2),
                    paragraph(null, "Find out how HM Courts & Tribunals Service uses personal information", 11, 1),
                    paragraph(null, "Rent statement", 12, 1)));

        // When
        FormLayout layout = FormLayout.of(result);

        // Then
        assertThat(layout.formOfPage(10)).isEqualTo(Form.N119);
        assertThat(layout.formOfPage(11)).isEqualTo(Form.N119);
        assertThat(layout.formOfPage(12)).isEqualTo(Form.OTHER);
    }

    @Test
    void shouldStartASectionAtHeadingsThatTheFormNumbersOrTitlesInAnyOfItsLayouts() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(13, "N119 Particulars of claim"),
                    paragraph(null, "8.1 The claimant is asking the court to take the following information", 13, 1),
                    paragraph("sectionHeading", "9. Forfeiture", 13, 2),
                    paragraph(null, "9.1 :selected: There is no underlessee or mortgagee entitled", 13, 3),
                    paragraph(null, "3. (a) The premises are let to the defendant(s) under a contract", 13, 4),
                    paragraph(null, "4. · The reason the claimant(s) is asking for possession is:", 13, 5),
                    paragraph(null, "9a. The claimant(s) is/are asking the court to take the following", 13, 6),
                    paragraph("sectionHeading", "Statement of truth", 13, 7)));

        // When
        List<String> sections = FormLayout.of(result).lines().stream().map(FormLayout.Item::section).toList();

        // Then
        assertThat(sections).containsExactly("8.1", "9", "9.1", "3", "4", "9a", FormLayout.STATEMENT_OF_TRUTH_SECTION);
    }

    @Test
    void shouldKeepParagraphsTheClaimantNumberedInTheReasonsForPossession() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(9, "N119 Particulars of claim"),
                    paragraph(null, "4.1 The reason the claimant is seeking possession is provided in section 3.1 of "
                        + "the claim form:", 9, 1),
                    paragraph(null, "1. The tenant has not paid rent since March.", 9, 2),
                    paragraph(null, "2. The tenant has been warned twice in writing.", 9, 3),
                    paragraph(null, "12.50 was paid in April and nothing since.", 9, 4),
                    paragraph(null, "5. The following steps have already been taken to recover any arrears:", 9, 5),
                    paragraph(null, "Letters were sent.", 9, 6)));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        assertThat(field(fields, ScanField.GROUND_REASONS).text()).isEqualTo(
            "1. The tenant has not paid rent since March.\n\n2. The tenant has been warned twice in writing.\n\n"
                + "12.50 was paid in April and nothing since.");
        assertThat(field(fields, ScanField.ARREARS_RECOVERY).text()).isEqualTo("Letters were sent.");
    }

    @Test
    void shouldKeepLetteredParagraphsTheClaimantWroteInTheStepsToRecoverTheArrears() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(9, "N119 Particulars of claim"),
                    paragraph(null, "5. The following steps have already been taken to recover any arrears:", 9, 1),
                    paragraph(null, "(a) Letters were sent in May.", 9, 2),
                    paragraph(null, "(b) A call was made in June.", 9, 3),
                    paragraph(null, "6. The appropriate :selected: notice to quit :unselected: other", 9, 4)));

        // When
        ExtractedField field = field(underTest.map(result), ScanField.ARREARS_RECOVERY);

        // Then
        assertThat(field.text()).isEqualTo("(a) Letters were sent in May.\n\n(b) A call was made in June.");
    }

    @Test
    void shouldNotStartASectionAtAParagraphTheClaimantNumbered() {
        // Given
        AnalyzeResult result = placed(
            List.of(footer(9, "N119 Particulars of claim"),
                    paragraph(null, "4.1 The reason the claimant is seeking possession is provided in section 3.1 of "
                        + "the claim form:", 9, 1),
                    paragraph(null, "1. The tenant has not paid rent since March.", 9, 2),
                    paragraph(null, "5. The following steps have already been taken to recover any arrears:", 9, 3)));

        // When
        List<String> sections = FormLayout.of(result).lines().stream().map(FormLayout.Item::section).toList();

        // Then
        assertThat(sections).containsExactly("4.1", "4.1", "5");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldReadAScheduleThatContinuesOnTheNextPageWithOrWithoutARepeatedHeader(boolean repeatHeader)
        throws IOException {
        // Given
        AnalyzeResult scan = scan("private-landlord-arrears");
        Table schedule = scan.tables().get(1);
        int split = 11;
        Table first = part(schedule, 0, split, false, 18);
        Table second = part(schedule, split, schedule.rowCount(), repeatHeader, 19);
        AnalyzeResult result = new AnalyzeResult("prebuilt-layout", List.of(),
                                                 List.of(new Page(18, 8.2639, 11.6806, "inch", List.of()),
                                                         new Page(19, 8.2639, 11.6806, "inch", List.of())),
                                                 List.of(), List.of(first, second));

        // When
        List<ExtractedField> fields = underTest.map(result);

        // Then
        ExtractedField total = field(fields, ScanField.TOTAL_ARREARS);
        assertThat(total.text()).isEqualTo("6500.00");
        assertThat(ArrearsScheduleReading.read(field(fields, ScanField.ARREARS_SCHEDULE).text()))
            .hasValueSatisfying(reading -> assertThat(reading.rows()).hasSize(schedule.rowCount() - 1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-£50.00", "-50.00", "(50.00)", "(£50.00)", "£50.00 CR", "50.00CR", "50.00 cr"})
    void shouldReadAnAmountInCreditAsNegativeAndNotPreFillTheTotalArrears(String balance) {
        // Given
        List<Cell> cells = new ArrayList<>();
        row(cells, 0, "Date", "Description", "Amount due (£)", "Amount paid (£)", "Balance (£)");
        row(cells, 1, "01/05/2026", "Overpayment", "", "", balance);

        // When
        List<ExtractedField> fields = underTest.map(tableResult(cells, 5));

        // Then
        ExtractedField total = field(fields, ScanField.TOTAL_ARREARS);
        assertThat(total.text()).isEqualTo("-50.00");
        assertThat(total.outcome()).isEqualTo(FieldOutcome.LOW_CONFIDENCE);
        PCSCase caseData = PCSCase.builder().build();
        ScanField.TOTAL_ARREARS.applyTo(caseData, total.text());
        assertThat(caseData.getRentArrears()).isNull();
    }

    @Test
    void shouldReadACreditPaymentAsNegativeAndAddItToTheBalance() {
        // Given
        List<Cell> cells = new ArrayList<>();
        row(cells, 0, "Date", "Description", "Amount due (£)", "Amount paid (£)", "Balance (£)");
        row(cells, 1, "01/05/2026", "Rent due", "725.00", "", "725.00");
        row(cells, 2, "06/05/2026", "Refund", "(100.00)", "", "625.00");

        // When
        ExtractedField schedule = field(underTest.map(tableResult(cells, 5)), ScanField.ARREARS_SCHEDULE);

        // Then
        assertThat(ArrearsScheduleReading.read(schedule.text())).hasValueSatisfying(
            reading -> assertThat(reading.rows().get(1).due()).isEqualByComparingTo("-100.00"));
    }

    @Test
    void shouldKeepARowWhoseDescriptionHoldsATab() {
        // Given
        List<Cell> cells = new ArrayList<>();
        row(cells, 0, "Date", "Description", "Amount due (£)", "Amount paid (£)", "Balance (£)");
        row(cells, 1, "01/05/2026", "Rent\tdue", "725.00", "", "725.00");
        row(cells, 2, "01/06/2026", "Rent due", "725.00", "", "1,450.00");

        // When
        ExtractedField schedule = field(underTest.map(tableResult(cells, 5)), ScanField.ARREARS_SCHEDULE);

        // Then
        assertThat(ArrearsScheduleReading.read(schedule.text())).hasValueSatisfying(reading -> {
            assertThat(reading.rows()).hasSize(2);
            assertThat(reading.rows().getFirst().description()).isEqualTo("Rent due");
        });
    }

    private static Table part(Table schedule, int from, int to, boolean withHeader, int page) {
        List<uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Cell> cells = new ArrayList<>();
        int next = 0;
        if (withHeader) {
            next = 1;
            cells.addAll(rowOf(schedule, 0, 0));
        }
        for (int row = from; row < to; row++) {
            if (row == 0 && withHeader) {
                continue;
            }
            cells.addAll(rowOf(schedule, row, next++));
        }
        return new Table(next, schedule.columnCount(), cells,
                         List.of(new BoundingRegion(page, polygon(0.5, 1.0))));
    }

    private static List<uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Cell> rowOf(
        Table schedule, int row, int newRow) {
        return schedule.cells().stream().filter(cell -> cell.rowIndex() == row)
            .map(cell -> new uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Cell(
                cell.kind(), newRow, cell.columnIndex(), cell.content(), cell.boundingRegions(), cell.spans()))
            .toList();
    }

    private AnalyzeResult scan(String name) throws IOException {
        JsonNode analyzeResult = objectMapper.readTree(new File(RESULTS + name + ".json")).path("analyzeResult");
        return objectMapper.treeToValue(analyzeResult, AnalyzeResult.class);
    }

    private static ExtractedField field(List<ExtractedField> fields, ScanField scanField) {
        return fields.stream().filter(field -> field.field() == scanField).findFirst().orElseThrow();
    }

    private static AnalyzeResult placed(List<Paragraph> paragraphs, KeyValuePair... pairs) {
        List<Page> pages = IntStream.rangeClosed(1, 14)
            .mapToObj(number -> new Page(number, 8.2639, 11.6806, "inch", List.of()))
            .toList();
        return new AnalyzeResult("prebuilt-layout", List.of(pairs), pages, paragraphs);
    }

    /**
     * A page of one paragraph that Document Intelligence read as {@code lines}, each starting where the text of the
     * paragraph reaches it, with a word to say how sure it is of each line.
     */
    private static AnalyzeResult withLines(String content, int pageNumber, List<String> lineTexts) {
        List<Line> lines = new ArrayList<>();
        List<Word> words = new ArrayList<>();
        int offset = 0;
        for (int i = 0; i < lineTexts.size(); i++) {
            String text = lineTexts.get(i);
            int start = content.indexOf(text, offset);
            lines.add(new Line(text, List.of(0.8, 1.0 + i, 3.0, 1.0 + i, 3.0, 1.2 + i, 0.8, 1.2 + i),
                               List.of(new Span(start, text.length()))));
            words.add(new Word(text.split(" ")[0], CONFIDENT, new Span(start, 1)));
            offset = start;
        }
        Paragraph paragraph = new Paragraph(null, content,
                                            List.of(new BoundingRegion(pageNumber, polygon(0.8, 1.0))),
                                            List.of(new Span(0, content.length())));
        Paragraph footer = footer(pageNumber, "N119 Particulars of claim");
        Page page = new Page(pageNumber, 8.2639, 11.6806, "inch", List.of(), words, lines);
        return new AnalyzeResult("prebuilt-layout", List.of(), List.of(page), List.of(footer, paragraph));
    }

    private static AnalyzeResult tableResult(List<Cell> cells, int columns) {
        List<uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Cell> converted = cells.stream()
            .map(cell -> new uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Cell(
                cell.row() == 0 ? "columnHeader" : null, cell.row(), cell.column(), cell.content(),
                List.of(), null)).toList();
        int rows = cells.stream().mapToInt(Cell::row).max().orElse(0) + 1;
        uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Table table =
            new uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Table(
                rows, columns, converted, List.of(new BoundingRegion(18, polygon(0.5, 1.0))));
        return new AnalyzeResult("prebuilt-layout", List.of(),
                                 List.of(new Page(18, 8.2639, 11.6806, "inch", List.of())), List.of(), List.of(table));
    }

    private record Cell(int row, int column, String content) {
    }

    private static void row(List<Cell> cells, int row, String... contents) {
        for (int column = 0; column < contents.length; column++) {
            cells.add(new Cell(row, column, contents[column]));
        }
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
