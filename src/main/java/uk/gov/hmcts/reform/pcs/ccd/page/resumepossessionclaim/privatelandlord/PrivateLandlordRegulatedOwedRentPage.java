package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.ENGLAND;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;
import static uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordPageContent.REGULATED_TENANCY;

/**
 * Asked after a regulated tenancy's Ground 1 (rent arrears or breach of the tenancy), so the rent pages are shown
 * only for rent arrears.
 */
@Component
public class PrivateLandlordRegulatedOwedRentPage implements CcdPageConfiguration {

    public static final String PAGE_ID = "privateLandlordRegulatedOwedRent";

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page(PAGE_ID)
            .pageLabel("Are you claiming possession because you’re owed rent?")
            .showCondition(and(
                REGULATED_TENANCY,
                "plGrounds_RegulatedDiscretionaryGroundsCONTAINS\"REGULATED_GROUND_1\"",
                ENGLAND))
            .label(PAGE_ID + "-lineSeparator", "---")
            .complex(PCSCase::getPrivateLandlordClaim)
            .complex(PrivateLandlordClaim::getGroundsForPossession)
                .mandatory(PrivateLandlordGroundsForPossession::getRegulatedOwedRent)
            .done()
            .done()
            .label(PAGE_ID + "-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

}
