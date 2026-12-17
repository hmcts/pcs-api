package uk.gov.hmcts.reform.pcs.ccd.util;

import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.service.DailyRentCalculator;

public final class DailyRentDetails {

    private DailyRentDetails() {
    }

    /**
     * Works out the daily charge for a rent paid weekly, fortnightly or monthly. Without a rent, or with a frequency
     * of other, there is no worked-out charge, so one left from earlier answers is cleared.
     */
    public static void calculate(RentDetails rent, MoneyFormatter moneyFormatter) {
        if (rent == null) {
            return;
        }
        if (rent.getCurrentRent() == null || rent.getFrequency() == null
            || rent.getFrequency() == RentPaymentFrequency.OTHER) {
            rent.setCalculatedDailyCharge(null);
            rent.setFormattedCalculatedDailyCharge(null);
            return;
        }
        var dailyCharge = DailyRentCalculator.calculate(rent.getCurrentRent(), rent.getFrequency());
        rent.setCalculatedDailyCharge(dailyCharge);
        rent.setFormattedCalculatedDailyCharge(moneyFormatter.formatFee(dailyCharge));
    }
}
