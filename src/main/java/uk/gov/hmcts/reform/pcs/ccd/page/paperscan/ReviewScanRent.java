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
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.util.DailyRentDetails;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;

/**
 * The rent and arrears. Its mid-event works out the daily charge for the page that follows, as the online rent page
 * does.
 */
@Component
@RequiredArgsConstructor
public class ReviewScanRent implements CcdPageConfiguration {

    private static final String FREQUENCY_OTHER = "rentDetails_Frequency=\"OTHER\"";

    private final MoneyFormatter moneyFormatter;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("reviewScanRent", this::midEvent)
            .pageLabel("Check the rent and arrears")
            .label("reviewScanRent-lineSeparator", "---")
            .readonly(PCSCase::getPaperScanDocument)
            .complex(PCSCase::getRentDetails)
                .mandatory(RentDetails::getCurrentRent)
                .mandatory(RentDetails::getFrequency)
                .mandatory(RentDetails::getOtherFrequency, FREQUENCY_OTHER)
                .mandatory(RentDetails::getDailyCharge, FREQUENCY_OTHER)
                .readonly(RentDetails::getCalculatedDailyCharge, NEVER_SHOW)
            .done()
            .complex(PCSCase::getRentArrears)
                .optional(RentArrearsSection::getTotal)
            .done();
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        DailyRentDetails.calculate(caseData.getRentDetails(), moneyFormatter);

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(caseData)
            .build();
    }
}
