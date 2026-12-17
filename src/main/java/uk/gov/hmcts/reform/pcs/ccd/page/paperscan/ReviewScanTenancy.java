package uk.gov.hmcts.reform.pcs.ccd.page.paperscan;

import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;

public class ReviewScanTenancy implements CcdPageConfiguration {

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("reviewScanTenancy")
            .pageLabel("Check the tenancy, rent and arrears")
            .label("reviewScanTenancy-lineSeparator", "---")
            .readonly(PCSCase::getPaperScanDocument)
            .complex(PCSCase::getTenancyLicenceDetails)
                .optional(TenancyLicenceDetails::getTypeOfTenancyLicence)
                .optional(TenancyLicenceDetails::getTenancyLicenceDate)
            .done()
            .complex(PCSCase::getRentDetails)
                .optional(RentDetails::getCurrentRent)
                .optional(RentDetails::getFrequency)
                .optional(RentDetails::getOtherFrequency, "rentDetails_Frequency=\"OTHER\"")
                .optional(RentDetails::getDailyCharge, "rentDetails_Frequency=\"OTHER\"")
            .done()
            .complex(PCSCase::getRentArrears)
                .optional(RentArrearsSection::getTotal)
            .done();
    }
}
