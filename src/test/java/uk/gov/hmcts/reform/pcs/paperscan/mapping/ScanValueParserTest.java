package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanValueParser.Frequency;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanValueParser.PersonName;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ScanValueParserTest {

    @Test
    void shouldSplitAMultiLineAddressAndPickOutThePostcode() {
        // When
        AddressUK address = ScanValueParser.address("14 Acacia Avenue\nChorlton\nManchester\nm145tb").orElseThrow();

        // Then
        assertThat(address.getAddressLine1()).isEqualTo("14 Acacia Avenue");
        assertThat(address.getAddressLine2()).isEqualTo("Chorlton");
        assertThat(address.getPostTown()).isEqualTo("Manchester");
        assertThat(address.getPostCode()).isEqualTo("M14 5TB");
    }

    @Test
    void shouldReadACommaSeparatedAddress() {
        // When
        AddressUK address = ScanValueParser.address("Flat 2, 9 High Street, Leeds, LS1 4AB").orElseThrow();

        // Then
        assertThat(address.getAddressLine1()).isEqualTo("Flat 2");
        assertThat(address.getAddressLine2()).isEqualTo("9 High Street");
        assertThat(address.getPostTown()).isEqualTo("Leeds");
        assertThat(address.getPostCode()).isEqualTo("LS1 4AB");
    }

    @ParameterizedTest
    @CsvSource({
        "1 March 2019, 2019-03-01",
        "1st March 2019, 2019-03-01",
        "01/03/2019, 2019-03-01",
        "1/3/19, 2019-03-01",
        "on 12 Dec 2020, 2020-12-12",
        "2018-07-04, 2018-07-04",
        "31.01.2017, 2017-01-31"
    })
    void shouldReadDatesWrittenInCommonWays(String text, LocalDate expected) {
        assertThat(ScanValueParser.date(text)).contains(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "sometime in 2019", "31/02/2019"})
    void shouldNotReadAnInvalidDate(String text) {
        assertThat(ScanValueParser.date(text)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "£120.50|120.50",
        "£1,445.00|1445.00",
        "GBP 80|80.00",
        "£ 95.5 per week|95.50"
    })
    void shouldReadMoney(String text, BigDecimal expected) {
        assertThat(ScanValueParser.money(text)).contains(expected);
    }

    @Test
    void shouldNotReadMoneyFromTextWithNoAmount() {
        assertThat(ScanValueParser.money("nil")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        "weekly, WEEKLY",
        "Per week, WEEKLY",
        "fortnightly, FORTNIGHTLY",
        "Monthly, MONTHLY",
        "calendar month, MONTHLY"
    })
    void shouldReadStandardRentFrequencies(String text, RentPaymentFrequency expected) {
        assertThat(ScanValueParser.frequency(text)).map(Frequency::frequency).contains(expected);
    }

    @Test
    void shouldTreatAMultipleOfAPeriodAsOtherAndKeepTheDescription() {
        // When
        Frequency frequency = ScanValueParser.frequency("every 4 weeks").orElseThrow();

        // Then
        assertThat(frequency.frequency()).isEqualTo(RentPaymentFrequency.OTHER);
        assertThat(frequency.otherDescription()).isEqualTo("every 4 weeks");
    }

    @Test
    void shouldSplitSeveralDefendantsAndDropTitles() {
        // When
        List<PersonName> names = ScanValueParser.personNames("Mr John Smith and Mrs Jane A Smith & Sam O'Neil");

        // Then
        assertThat(names).containsExactly(
            new PersonName("John", "Smith"),
            new PersonName("Jane A", "Smith"),
            new PersonName("Sam", "O'Neil"));
    }
}
