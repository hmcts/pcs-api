package uk.gov.hmcts.reform.pcs.ccd.page.paperscan;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;

/**
 * Confirms the daily charge worked out from the rent, for a rent paid weekly, fortnightly or monthly.
 */
@Component
public class ReviewScanDailyRent implements CcdPageConfiguration {

    private static final String FREQUENCY_STANDARD = "rentDetails_Frequency=\"WEEKLY\""
        + " OR rentDetails_Frequency=\"FORTNIGHTLY\" OR rentDetails_Frequency=\"MONTHLY\"";

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("reviewScanDailyRent")
            .pageLabel("Check the daily rent")
            .showCondition(FREQUENCY_STANDARD)
            .label("reviewScanDailyRent-lineSeparator", "---")
            .complex(PCSCase::getRentDetails)
                .readonly(RentDetails::getFormattedCalculatedDailyCharge)
                .optional(RentDetails::getPerDayCorrect)
            .done();
    }
}
