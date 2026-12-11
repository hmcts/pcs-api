package uk.gov.hmcts.reform.pcs.ccd.service.routing;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;

/**
 * Routing policy for a regulated tenancy. Shows the rent pages when Ground 1 (rent arrears or breach of the
 * tenancy) is chosen and the claimant says they are owed rent.
 */
@Component
public class RegulatedTenancyRentSectionRoutingPolicy implements RentSectionRoutingPolicy {

    @Override
    public YesOrNo shouldShowRentSection(PCSCase caseData) {
        PrivateLandlordGroundsForPossession grounds = caseData.privateLandlordClaim().getGroundsForPossession();
        return YesOrNo.from(grounds != null
                                && grounds.hasRegulatedGround1()
                                && grounds.getRegulatedOwedRent() == VerticalYesNo.YES);
    }

    @Override
    public boolean supports(CombinedLicenceType tenancyType) {
        return CombinedLicenceType.REGULATED_TENANCY == tenancyType;
    }
}
