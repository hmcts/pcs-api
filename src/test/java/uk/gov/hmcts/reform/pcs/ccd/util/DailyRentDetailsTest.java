package uk.gov.hmcts.reform.pcs.ccd.util;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class DailyRentDetailsTest {

    private final MoneyFormatter moneyFormatter = new MoneyFormatter();

    @Test
    void shouldWorkOutAndFormatTheDailyChargeForAWeeklyRent() {
        // Given
        RentDetails rent = RentDetails.builder()
            .currentRent(new BigDecimal("120.50")).frequency(RentPaymentFrequency.WEEKLY).build();

        // When
        DailyRentDetails.calculate(rent, moneyFormatter);

        // Then
        assertThat(rent.getCalculatedDailyCharge()).isEqualByComparingTo("17.21");
        assertThat(rent.getFormattedCalculatedDailyCharge()).isNotBlank();
    }

    @Test
    void shouldClearAStaleDailyChargeWhenTheRentOrFrequencyWasCleared() {
        // Given
        RentDetails noRent = RentDetails.builder().frequency(RentPaymentFrequency.WEEKLY)
            .calculatedDailyCharge(new BigDecimal("17.21")).formattedCalculatedDailyCharge("£17.21").build();
        RentDetails noFrequency = RentDetails.builder().currentRent(new BigDecimal("100"))
            .calculatedDailyCharge(new BigDecimal("3.00")).build();
        RentDetails other = RentDetails.builder().currentRent(new BigDecimal("100"))
            .frequency(RentPaymentFrequency.OTHER).calculatedDailyCharge(new BigDecimal("3.00")).build();

        // When
        DailyRentDetails.calculate(noRent, moneyFormatter);
        DailyRentDetails.calculate(noFrequency, moneyFormatter);
        DailyRentDetails.calculate(other, moneyFormatter);

        // Then
        assertThat(noRent.getCalculatedDailyCharge()).isNull();
        assertThat(noRent.getFormattedCalculatedDailyCharge()).isNull();
        assertThat(noFrequency.getCalculatedDailyCharge()).isNull();
        assertThat(other.getCalculatedDailyCharge()).isNull();
    }

    @Test
    void shouldDoNothingWithoutRentDetails() {
        DailyRentDetails.calculate(null, moneyFormatter);
    }
}
