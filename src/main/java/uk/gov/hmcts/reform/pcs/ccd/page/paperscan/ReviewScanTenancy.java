package uk.gov.hmcts.reform.pcs.ccd.page.paperscan;

import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;

public class ReviewScanTenancy implements CcdPageConfiguration {

    static final String NOT_WALES = "legislativeCountry!=\"Wales\"";

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("reviewScanTenancy")
            .pageLabel("Check the tenancy or licence")
            .showCondition(NOT_WALES)
            .label("reviewScanTenancy-lineSeparator", "---")
            .readonly(PCSCase::getPaperScanDocument)
            .complex(PCSCase::getTenancyLicenceDetails)
                .mandatory(TenancyLicenceDetails::getTypeOfTenancyLicence)
                .mandatory(TenancyLicenceDetails::getDetailsOfOtherTypeOfTenancyLicence,
                           "tenancy_TypeOfTenancyLicence=\"OTHER\"")
                .optional(TenancyLicenceDetails::getTenancyLicenceDate)
            .done();
    }
}
