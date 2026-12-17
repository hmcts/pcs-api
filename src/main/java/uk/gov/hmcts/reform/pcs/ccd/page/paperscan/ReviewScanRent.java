package uk.gov.hmcts.reform.pcs.ccd.page.paperscan;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.service.DailyRentCalculator;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;

@Component
@RequiredArgsConstructor
public class ReviewScanRent implements CcdPageConfiguration {

    private static final String FREQUENCY_OTHER = "rentDetails_Frequency=\"OTHER\"";
    private static final String FREQUENCY_STANDARD = "rentDetails_Frequency=\"WEEKLY\""
        + " OR rentDetails_Frequency=\"FORTNIGHTLY\" OR rentDetails_Frequency=\"MONTHLY\"";

    private final MoneyFormatter moneyFormatter;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("reviewScanRent", this::midEvent)
            .pageLabel("Check the rent and arrears")
            .label("reviewScanRent-lineSeparator", "---")
            .readonly(PCSCase::getPaperScanDocument)
            .complex(PCSCase::getRentDetails)
                .optional(RentDetails::getCurrentRent)
                .optional(RentDetails::getFrequency)
                .optional(RentDetails::getOtherFrequency, FREQUENCY_OTHER)
                .optional(RentDetails::getDailyCharge, FREQUENCY_OTHER)
                .readonly(RentDetails::getCalculatedDailyCharge, NEVER_SHOW)
                .readonly(RentDetails::getFormattedCalculatedDailyCharge, FREQUENCY_STANDARD)
                .optional(RentDetails::getPerDayCorrect, FREQUENCY_STANDARD)
            .done()
            .complex(PCSCase::getRentArrears)
                .optional(RentArrearsSection::getTotal)
            .done();
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        RentDetails rent = caseData.getRentDetails();

        if (rent != null && rent.getFrequency() != null && rent.getFrequency() != RentPaymentFrequency.OTHER
            && rent.getCurrentRent() != null) {
            var dailyCharge = DailyRentCalculator.calculate(rent.getCurrentRent(), rent.getFrequency());
            rent.setCalculatedDailyCharge(dailyCharge);
            rent.setFormattedCalculatedDailyCharge(moneyFormatter.formatFee(dailyCharge));
        }

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(caseData)
            .build();
    }
}
