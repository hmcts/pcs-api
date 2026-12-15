package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;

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
