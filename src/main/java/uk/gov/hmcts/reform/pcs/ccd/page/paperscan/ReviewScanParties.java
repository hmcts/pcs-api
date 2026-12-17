package uk.gov.hmcts.reform.pcs.ccd.page.paperscan;

import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;

public class ReviewScanParties implements CcdPageConfiguration {

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("reviewScanParties")
            .pageLabel("Check the claimant and defendants")
            .label("reviewScanParties-lineSeparator", "---")
            .readonly(PCSCase::getPaperScanDocument)
            .complex(PCSCase::getClaimantInformation)
                .mandatory(ClaimantInformation::getFallbackClaimantName)
            .done()
            .complex(PCSCase::getDefendant1)
                .mandatory(DefendantDetails::getNameKnown)
                .mandatory(DefendantDetails::getFirstName)
                .mandatory(DefendantDetails::getLastName)
            .done()
            .mandatory(PCSCase::getClaimantType)
            .mandatory(PCSCase::getAddAnotherDefendant)
            .list(PCSCase::getAdditionalDefendants, "addAnotherDefendant=\"YES\"")
                .mandatory(DefendantDetails::getNameKnown)
                .mandatory(DefendantDetails::getFirstName)
                .mandatory(DefendantDetails::getLastName)
            .done();
    }
}
