package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentIntervalUnit;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DailyRentCalculatorTest {

    @ParameterizedTest
    @CsvSource({
        "WEEKLY, 300.00, 42.86",
        "MONTHLY, 300.00, 9.86",
        "FORTNIGHTLY, 300.00, 21.43",
        "FORTNIGHTLY, 140.00, 10.00",
        "MONTHLY, 1250.00, 41.06"
    })
    void shouldDivideTheRentByTheLengthOfThePeriodToTwoDecimalPlaces(
        RentPaymentFrequency frequency, BigDecimal rent, BigDecimal expected) {

        assertThat(DailyRentCalculator.calculate(rent, frequency)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
        "100.00, 2, DAYS, 50.00",
        "300.00, 2, WEEKS, 21.43",
        "300.00, 1, MONTHS, 9.86",
        "1250.00, 1, MONTHS, 41.06",
        "600.00, 2, MONTHS, 9.86",
        "3650.00, 1, YEARS, 10.00",
        "3650.00, 2, YEARS, 5.00"
    })
    void shouldDivideTheRentByTheNumberOfDaysInEachIntervalToTwoDecimalPlaces(
        BigDecimal rent, int count, CitizenClaimRentIntervalUnit unit, BigDecimal expected) {

        assertThat(DailyRentCalculator.calculate(rent, count, unit)).isEqualTo(expected);
    }

    @Test
    void shouldNotCalculateADailyRentForAnOtherFrequency() {
        assertThatThrownBy(() -> DailyRentCalculator.calculate(BigDecimal.TEN, RentPaymentFrequency.OTHER))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldStoreTheEnteredDailyChargeForAnOtherFrequency() {
        RentDetails rentDetails = RentDetails.builder()
            .frequency(RentPaymentFrequency.OTHER)
            .dailyCharge(new BigDecimal("12.34"))
            .calculatedDailyCharge(new BigDecimal("99.99"))
            .build();

        assertThat(DailyRentCalculator.dailyCharge(rentDetails)).isEqualTo(new BigDecimal("12.34"));
    }

    @Test
    void shouldStoreTheCalculatedDailyChargeForAFixedFrequency() {
        RentDetails rentDetails = RentDetails.builder()
            .frequency(RentPaymentFrequency.WEEKLY)
            .dailyCharge(new BigDecimal("12.34"))
            .calculatedDailyCharge(new BigDecimal("42.86"))
            .build();

        assertThat(DailyRentCalculator.dailyCharge(rentDetails)).isEqualTo(new BigDecimal("42.86"));
    }
}
