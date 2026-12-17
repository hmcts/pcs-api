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
    void shouldLeaveTheDailyChargeForOtherFrequenciesAndIncompleteRentAlone() {
        // Given
        RentDetails other = RentDetails.builder()
            .currentRent(new BigDecimal("100")).frequency(RentPaymentFrequency.OTHER).build();
        RentDetails noAmount = RentDetails.builder().frequency(RentPaymentFrequency.MONTHLY).build();

        // When
        DailyRentDetails.calculate(other, moneyFormatter);
        DailyRentDetails.calculate(noAmount, moneyFormatter);
        DailyRentDetails.calculate(null, moneyFormatter);

        // Then
        assertThat(other.getCalculatedDailyCharge()).isNull();
        assertThat(noAmount.getCalculatedDailyCharge()).isNull();
    }
}
