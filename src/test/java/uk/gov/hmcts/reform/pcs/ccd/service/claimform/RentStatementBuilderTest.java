package uk.gov.hmcts.reform.pcs.ccd.service.claimform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPeriodEntry;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.document.model.rentstatement.RentStatementPayload;
import uk.gov.hmcts.reform.pcs.document.model.rentstatement.RentStatementRow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The statement cases mirror pcs-frontend {@code rentHistory.test.ts} (rentTableWithArrears and
 * rentStatementPeriods), so the document agrees with what the citizen saw in the journey.
 */
class RentStatementBuilderTest {

    private final RentStatementBuilder underTest = new RentStatementBuilder();

    @Test
    void returnsNothingWithoutRows() {
        assertThat(underTest.build(null, false)).isEmpty();
        assertThat(underTest.build(List.of(), false)).isEmpty();
    }

    @Test
    void keepsARunningTotalListingExtraPaymentsUnderTheirPeriod() {
        // frontend: 'keeps a running total, listing extra payments under their period'
        RentStatementPayload payload = build(
            due("2026-07-01", "2026-07-01", "1000"),
            payment("2026-06-01", "2026-06-15", "200"),
            period("2026-06-01", "2026-06-01", "1000", "2026-06-05", "50"));

        assertThat(cumulative(payload)).containsExactly("£950.00", "£750.00", "£1,750.00");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDateDue)
            .containsExactly("1 June 2026", "", "1 July 2026");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDatePaid)
            .containsExactly("5 June 2026", "15 June 2026", "N/A");
        assertThat(payload.getTotalArrears()).isEqualTo("£1,750.00");
    }

    @Test
    void writesDatesWithWelshMonthNamesForAWelshClaim() {
        RentStatementPayload payload = buildWelsh(
            period("2026-01-28", "2026-01-28", "1000", "2026-02-03", "50"),
            due("2026-03-28", "2026-03-28", "1000"));

        assertThat(payload.isWelsh()).isTrue();
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDateDue)
            .containsExactly("28 Ionawr 2026", "28 Mawrth 2026");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDatePaid)
            .containsExactly("3 Chwefror 2026", RentStatementBuilder.NO_PAYMENT_DATE_WELSH);
        // money is formatted as for English
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountDue)
            .containsExactly("£1,000.00", "£1,000.00");
    }

    @Test
    void writesDatesWithEnglishMonthNamesForAnEnglishClaim() {
        RentStatementPayload payload = build(due("2026-01-28", "2026-01-28", "1000"));

        assertThat(payload.isWelsh()).isFalse();
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDateDue)
            .containsExactly("28 January 2026");
    }

    @Test
    void totalsTheArrearsOverEveryPeriod() {
        // frontend: 'numbers each period and its payments' / 'totals the arrears over every period'
        RentStatementPayload payload = build(
            due("2026-06-01", "2026-06-01", "1000"),
            period("2026-07-01", "2026-07-01", "1000", "2026-07-06", "50"),
            payment("2026-07-01", "2026-07-15", "50"));

        assertThat(cumulative(payload)).containsExactly("£1,000.00", "£1,950.00", "£1,900.00");
        assertThat(payload.getTotalArrears()).isEqualTo("£1,900.00");
    }

    @Test
    void putsAPeriodsPaymentsInTheOrderOfTheirDatesWhicheverWasAddedFirst() {
        // frontend: 'numbers the payments in a period in the order of their dates'
        RentStatementPayload payload = build(
            period("2026-07-01", "2026-07-01", "1000", "2026-07-21", "50"),
            payment("2026-07-01", "2026-07-06", "60"),
            payment("2026-07-01", "2026-07-15", "70"));

        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDatePaid)
            .containsExactly("6 July 2026", "15 July 2026", "21 July 2026");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountPaid)
            .containsExactly("£60.00", "£70.00", "£50.00");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountDue)
            .containsExactly("£1,000.00", "", "");
        assertThat(cumulative(payload)).containsExactly("£940.00", "£870.00", "£820.00");
        assertThat(payload.getTotalArrears()).isEqualTo("£820.00");
    }

    @Test
    void putsAPaymentWithoutADateLast() {
        RentStatementPayload payload = build(
            due("2026-07-01", "2026-07-01", "1000"),
            new CitizenClaimRentPeriodEntry(date("2026-07-01"), null, null, null, money("10")),
            payment("2026-07-01", "2026-07-02", "20"));

        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDatePaid)
            .containsExactly("2 July 2026", "N/A");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountPaid)
            .containsExactly("£20.00", "£10.00");
        assertThat(cumulative(payload)).containsExactly("£980.00", "£970.00");
    }

    @Test
    void putsAnUndatedRentDueFirstSoASameEntryPaymentSitsOnItsRow() {
        RentStatementPayload payload = build(
            new CitizenClaimRentPeriodEntry(null, null, money("1000"), null, null),
            new CitizenClaimRentPeriodEntry(null, null, null, date("2026-06-02"), money("100")));

        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDateDue)
            .containsExactly("");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountDue)
            .containsExactly("£1,000.00");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDatePaid)
            .containsExactly("2 June 2026");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountPaid)
            .containsExactly("£100.00");
        assertThat(cumulative(payload)).containsExactly("£900.00");
    }

    @Test
    void keepsTwoUndatedRentDuesAsTheirOwnRowsWithoutFailing() {
        RentStatementPayload payload = build(
            new CitizenClaimRentPeriodEntry(null, null, money("1000"), null, null),
            new CitizenClaimRentPeriodEntry(null, null, money("500"), null, null));

        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountDue)
            .containsExactly("£1,000.00", "£500.00");
        assertThat(cumulative(payload)).containsExactly("£1,000.00", "£1,500.00");
    }

    @Test
    void showsAPaymentWithoutADateAsNotAvailable() {
        RentStatementPayload payload = build(
            due("2026-07-01", "2026-07-01", "1000"),
            new CitizenClaimRentPeriodEntry(date("2026-07-01"), null, null, null, money("10")));

        assertThat(payload.getRentStatementRows()).singleElement().satisfies(row -> {
            assertThat(row.getDatePaid()).isEqualTo("N/A");
            assertThat(row.getAmountPaid()).isEqualTo("£10.00");
        });
    }

    @Test
    void putsRentDueAmountsInDateOrderWhateverOrderTheyWereGiven() {
        RentStatementPayload payload = build(
            due("2026-06-01", "2026-06-15", "200"),
            due("2026-06-01", "2026-06-01", "1000"));

        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDateDue)
            .containsExactly("1 June 2026", "15 June 2026");
        assertThat(cumulative(payload)).containsExactly("£1,000.00", "£1,200.00");
    }

    @Test
    void doesNotPutAPaymentOnARentDueThatFellAfterIt() {
        RentStatementPayload payload = build(
            due("2026-06-01", "2026-06-01", "1000"),
            due("2026-06-01", "2026-06-15", "200"),
            payment("2026-06-01", "2026-06-02", "100"),
            payment("2026-06-01", "2026-06-03", "100"));

        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDateDue)
            .containsExactly("1 June 2026", "", "15 June 2026");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDatePaid)
            .containsExactly("2 June 2026", "3 June 2026", "N/A");
        assertThat(cumulative(payload)).containsExactly("£900.00", "£800.00", "£1,000.00");
    }

    @Test
    void treatsOneEntryWithBothAmountsAsADueAndAPayment() {
        RentStatementPayload payload = build(
            payment("2026-06-01", "2026-06-02", "50"),
            period("2026-06-01", "2026-06-10", "1000", "2026-06-12", "300"));

        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDateDue)
            .containsExactly("", "10 June 2026");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountDue)
            .containsExactly("", "£1,000.00");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDatePaid)
            .containsExactly("2 June 2026", "12 June 2026");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountPaid)
            .containsExactly("£50.00", "£300.00");
        assertThat(cumulative(payload)).containsExactly("-£50.00", "£650.00");
    }

    @Test
    void mergesDuesAndPaymentsChronologically() {
        RentStatementPayload payload = build(
            due("2026-06-01", "2026-06-01", "1000"),
            due("2026-06-01", "2026-06-15", "200"),
            payment("2026-06-01", "2026-06-02", "100"),
            payment("2026-06-01", "2026-06-03", "100"),
            payment("2026-06-01", "2026-06-20", "500"));

        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDateDue)
            .containsExactly("1 June 2026", "", "15 June 2026");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountDue)
            .containsExactly("£1,000.00", "", "£200.00");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDatePaid)
            .containsExactly("2 June 2026", "3 June 2026", "20 June 2026");
        assertThat(cumulative(payload)).containsExactly("£900.00", "£800.00", "£500.00");
    }

    @Test
    void showsAPeriodWithNoPaymentAsNotAvailableAndNothingPaid() {
        RentStatementPayload payload = build(due("2026-06-01", "2026-06-03", "1000"));

        assertThat(payload.getRentStatementRows()).singleElement().satisfies(row -> {
            assertThat(row.getDateDue()).isEqualTo("3 June 2026");
            assertThat(row.getAmountDue()).isEqualTo("£1,000.00");
            assertThat(row.getDatePaid()).isEqualTo("N/A");
            assertThat(row.getAmountPaid()).isEqualTo("£0.00");
            assertThat(row.getCumulativeArrears()).isEqualTo("£1,000.00");
        });
    }

    @Test
    void sortsPeriodsAndPutsTheRowHoldingTheRentDueFirst() {
        // the payment-only row is stored ahead of the row that holds the rent due
        RentStatementPayload payload = build(
            payment("2026-06-01", "2026-06-02", "100"),
            due("2026-07-01", "2026-07-01", "1000"),
            due("2026-06-01", "2026-06-01", "1000"));

        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDateDue)
            .containsExactly("1 June 2026", "1 July 2026");
        assertThat(cumulative(payload)).containsExactly("£900.00", "£1,900.00");
    }

    @Test
    void showsEveryRentDueAmountOfAPeriodWithNoPayment() {
        RentStatementPayload payload = build(
            due("2026-06-01", "2026-06-01", "1000"),
            due("2026-06-01", "2026-06-15", "200"),
            due("2026-07-01", "2026-07-01", "1000"));

        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDateDue)
            .containsExactly("1 June 2026", "15 June 2026", "1 July 2026");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountDue)
            .containsExactly("£1,000.00", "£200.00", "£1,000.00");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDatePaid)
            .containsExactly("N/A", "N/A", "N/A");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountPaid)
            .containsExactly("£0.00", "£0.00", "£0.00");
        assertThat(cumulative(payload)).containsExactly("£1,000.00", "£1,200.00", "£2,200.00");
        assertThat(payload.getTotalArrears()).isEqualTo("£2,200.00");
    }

    @Test
    void putsTheOnlyPaymentOnTheFirstOfTwoDueRows() {
        RentStatementPayload payload = build(
            due("2026-06-01", "2026-06-01", "1000"),
            due("2026-06-01", "2026-06-15", "200"),
            payment("2026-06-01", "2026-06-05", "500"));

        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountDue)
            .containsExactly("£1,000.00", "£200.00");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDatePaid)
            .containsExactly("5 June 2026", "N/A");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountPaid)
            .containsExactly("£500.00", "£0.00");
        assertThat(cumulative(payload)).containsExactly("£500.00", "£700.00");
        assertThat(payload.getTotalArrears()).isEqualTo("£700.00");
    }

    @Test
    void pairsPaymentsWithDueRowsAndListsTheRestWithoutADueAmount() {
        RentStatementPayload payload = build(
            due("2026-06-01", "2026-06-01", "1000"),
            due("2026-06-01", "2026-06-15", "200"),
            payment("2026-06-01", "2026-06-05", "300"),
            payment("2026-06-01", "2026-06-20", "400"),
            payment("2026-06-01", "2026-06-25", "100"));

        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDateDue)
            .containsExactly("1 June 2026", "15 June 2026", "");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountDue)
            .containsExactly("£1,000.00", "£200.00", "");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDatePaid)
            .containsExactly("5 June 2026", "20 June 2026", "25 June 2026");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getAmountPaid)
            .containsExactly("£300.00", "£400.00", "£100.00");
        assertThat(cumulative(payload)).containsExactly("£700.00", "£500.00", "£400.00");
        assertThat(payload.getTotalArrears()).isEqualTo("£400.00");
    }

    @Test
    void showsAnOverpaymentAsNegativeArrears() {
        RentStatementPayload payload = build(period("2026-06-01", "2026-06-01", "100", "2026-06-02", "150"));

        assertThat(cumulative(payload)).containsExactly("-£50.00");
        assertThat(payload.getTotalArrears()).isEqualTo("-£50.00");
    }

    @Test
    void worksThroughTheBusinessAnalystsExample() {
        // £1000 due on the 28th monthly Jan-Jul 2026; payments of £100 on 28 Jan, 30 Jan, 28 Apr, 3 May, 10 May.
        // A period runs to the day before the next due date, so the May payments belong to the 28 April period.
        RentStatementPayload payload = build(
            period("2026-01-28", "2026-01-28", "1000", "2026-01-28", "100"),
            payment("2026-01-28", "2026-01-30", "100"),
            due("2026-02-28", "2026-02-28", "1000"),
            due("2026-03-28", "2026-03-28", "1000"),
            period("2026-04-28", "2026-04-28", "1000", "2026-04-28", "100"),
            payment("2026-04-28", "2026-05-03", "100"),
            payment("2026-04-28", "2026-05-10", "100"),
            due("2026-05-28", "2026-05-28", "1000"),
            due("2026-06-28", "2026-06-28", "1000"),
            due("2026-07-28", "2026-07-28", "1000"));

        assertThat(cumulative(payload)).containsExactly(
            "£900.00", "£800.00", "£1,800.00", "£2,800.00", "£3,700.00", "£3,600.00", "£3,500.00",
            "£4,500.00", "£5,500.00", "£6,500.00");
        assertThat(payload.getTotalArrears()).isEqualTo("£6,500.00");
        assertThat(payload.getRentStatementRows().get(1)).satisfies(row -> {
            assertThat(row.getDateDue()).isEmpty();
            assertThat(row.getAmountDue()).isEmpty();
            assertThat(row.getDatePaid()).isEqualTo("30 January 2026");
            assertThat(row.getAmountPaid()).isEqualTo("£100.00");
        });
    }

    @Test
    void serialisesToTheTemplatesPropertyNames() throws Exception {
        RentStatementPayload payload = build(period("2026-06-01", "2026-06-01", "1000", "2026-06-05", "50"));

        ObjectMapper mapper = new JacksonConfiguration().draftCaseDataObjectMapper();
        JsonNode json = mapper.readTree(mapper.writeValueAsString(payload));

        assertThat(json.fieldNames()).toIterable().containsExactlyInAnyOrder("rentStatementRows", "totalArrears");
        assertThat(json.get("totalArrears").asText()).isEqualTo("£950.00");
        JsonNode row = json.get("rentStatementRows").get(0);
        assertThat(row.fieldNames()).toIterable()
            .containsExactlyInAnyOrder("dateDue", "amountDue", "datePaid", "amountPaid", "cumulativeArrears");
        assertThat(row.get("dateDue").asText()).isEqualTo("1 June 2026");
        assertThat(row.get("cumulativeArrears").asText()).isEqualTo("£950.00");
    }

    @Test
    void putsAnUndatedDueFirstSoThePaymentLandsOnTheDatedDueWhenThereIsNoPeriodStart() {
        RentStatementPayload payload = build(
            new CitizenClaimRentPeriodEntry(null, date("2026-03-01"), money("500"), null, null),
            new CitizenClaimRentPeriodEntry(null, null, money("500"), null, null),
            new CitizenClaimRentPeriodEntry(null, null, null, date("2026-03-05"), money("500")));

        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDateDue)
            .containsExactly("", "1 March 2026");
        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDatePaid)
            .containsExactly(RentStatementBuilder.NO_PAYMENT_DATE, "5 March 2026");
        assertThat(cumulative(payload)).containsExactly("£500.00", "£500.00");
    }

    private RentStatementPayload build(CitizenClaimRentPeriodEntry... entries) {
        return underTest.build(new ArrayList<>(List.of(entries)), false).orElseThrow();
    }

    private RentStatementPayload buildWelsh(CitizenClaimRentPeriodEntry... entries) {
        return underTest.build(new ArrayList<>(List.of(entries)), true).orElseThrow();
    }

    private static List<String> cumulative(RentStatementPayload payload) {
        return payload.getRentStatementRows().stream().map(RentStatementRow::getCumulativeArrears).toList();
    }

    private static CitizenClaimRentPeriodEntry due(String periodStart, String dateDue, String amountDue) {
        return new CitizenClaimRentPeriodEntry(date(periodStart), date(dateDue), money(amountDue), null, null);
    }

    private static CitizenClaimRentPeriodEntry payment(String periodStart, String datePaid, String amountPaid) {
        return new CitizenClaimRentPeriodEntry(date(periodStart), null, null, date(datePaid), money(amountPaid));
    }

    private static CitizenClaimRentPeriodEntry period(String periodStart, String dateDue, String amountDue,
                                                      String datePaid, String amountPaid) {
        return new CitizenClaimRentPeriodEntry(
            date(periodStart), date(dateDue), money(amountDue), date(datePaid), money(amountPaid));
    }

    private static LocalDate date(String iso) {
        return LocalDate.parse(iso);
    }

    private static BigDecimal money(String pounds) {
        return new BigDecimal(pounds);
    }

    @Test
    void takesTheFirstRowsDueDateFromTheEarliestPaymentWhenNoRentWasDue() {
        RentStatementPayload payload = build(
            new CitizenClaimRentPeriodEntry(date("2026-07-01"), date("2026-07-10"), null,
                                            date("2026-07-15"), money("70")),
            new CitizenClaimRentPeriodEntry(date("2026-07-01"), date("2026-07-01"), null,
                                            date("2026-07-06"), money("60")));

        assertThat(payload.getRentStatementRows()).extracting(RentStatementRow::getDatePaid)
            .containsExactly("6 July 2026", "15 July 2026");
        assertThat(payload.getRentStatementRows().getFirst().getDateDue()).isEqualTo("1 July 2026");
    }

}
