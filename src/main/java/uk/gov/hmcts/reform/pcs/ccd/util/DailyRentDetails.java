package uk.gov.hmcts.reform.pcs.ccd.util;

import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.service.DailyRentCalculator;

public final class DailyRentDetails {

    private DailyRentDetails() {
    }

    /**
     * Works out the daily charge for a rent paid weekly, fortnightly or monthly, as the online rent page does.
     */
    public static void calculate(RentDetails rent, MoneyFormatter moneyFormatter) {
        if (rent == null || rent.getCurrentRent() == null || rent.getFrequency() == null
            || rent.getFrequency() == RentPaymentFrequency.OTHER) {
            return;
        }
        var dailyCharge = DailyRentCalculator.calculate(rent.getCurrentRent(), rent.getFrequency());
        rent.setCalculatedDailyCharge(dailyCharge);
        rent.setFormattedCalculatedDailyCharge(moneyFormatter.formatFee(dailyCharge));
    }
}
