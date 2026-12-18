package uk.gov.hmcts.reform.pcs.ccd.service;

import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentIntervalUnit;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Calculates the daily rent charge from a rent amount and payment frequency.
 */
public final class DailyRentCalculator {

    private DailyRentCalculator() {
    }

    /**
     * The rent amount per day for a fixed frequency, to two decimal places.
     *
     * @throws IllegalArgumentException for {@link RentPaymentFrequency#OTHER}, which has no fixed length
     */
    public static BigDecimal calculate(BigDecimal rentAmount, RentPaymentFrequency frequency) {
        return rentAmount.divide(divisor(frequency), 2, RoundingMode.HALF_UP);
    }

    /**
     * The rent amount per day when rent is paid every {@code count} {@code unit}s, to two decimal places.
     * A month is the same 30.44 days as {@link RentPaymentFrequency#MONTHLY}, so every one month gives the
     * same figure as monthly rent.
     */
    public static BigDecimal calculate(BigDecimal rentAmount, int count, CitizenClaimRentIntervalUnit unit) {
        BigDecimal daysPerUnit = switch (unit) {
            case DAYS -> BigDecimal.ONE;
            case WEEKS -> new BigDecimal("7.0");
            case MONTHS -> new BigDecimal("30.44");
            case YEARS -> new BigDecimal("365");
        };

        return rentAmount.divide(daysPerUnit.multiply(BigDecimal.valueOf(count)), 2, RoundingMode.HALF_UP);
    }

    /**
     * The number of days a rent payment covers for a fixed frequency.
     *
     * @throws IllegalArgumentException for {@link RentPaymentFrequency#OTHER}, which has no fixed length
     */
    public static BigDecimal divisor(RentPaymentFrequency frequency) {
        return switch (frequency) {
            case WEEKLY -> new BigDecimal("7.0");
            case FORTNIGHTLY -> new BigDecimal("14.0");
            case MONTHLY -> new BigDecimal("30.44");
            default ->
                throw new IllegalArgumentException("Daily rent calculation not supported for frequency: " + frequency);
        };
    }

    /**
     * The daily charge to store for rent details: the amount the user entered when the frequency is other,
     * otherwise the one already calculated from the rent and frequency.
     */
    public static BigDecimal dailyCharge(RentDetails rentDetails) {
        if (rentDetails.getFrequency() == RentPaymentFrequency.OTHER) {
            return rentDetails.getDailyCharge();
        }
        return rentDetails.getCalculatedDailyCharge();
    }
}
