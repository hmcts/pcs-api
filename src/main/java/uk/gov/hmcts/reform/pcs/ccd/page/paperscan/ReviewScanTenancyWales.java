package uk.gov.hmcts.reform.pcs.ccd.page.paperscan;

import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;

public class ReviewScanTenancyWales implements CcdPageConfiguration {

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("reviewScanTenancyWales")
            .pageLabel("Check the occupation contract or licence")
            .showCondition(ShowConditions.WALES)
            .label("reviewScanTenancyWales-lineSeparator", "---")
            .readonly(PCSCase::getPaperScanDocument)
            .complex(PCSCase::getOccupationLicenceDetailsWales)
                .mandatory(OccupationLicenceDetailsWales::getOccupationLicenceTypeWales)
                .mandatory(OccupationLicenceDetailsWales::getOtherLicenceTypeDetails,
                           "occupationLicenceTypeWales=\"OTHER\"")
                .optional(OccupationLicenceDetailsWales::getLicenceStartDate)
            .done();
    }
}
