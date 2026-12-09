package uk.gov.hmcts.reform.pcs.ccd.service.routing;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredNoArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundOption;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredMandatoryGround.SERIOUS_RENT_ARREARS_GROUND8;
import static uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType.ASSURED_TENANCY;

/**
 * Routing policy for Assured Tenancy.
 * Handles both "Yes" and "No" flows for grounds for possession.
 * Shows Rent Details page when grounds 8, 10, or 11 are selected.
 */
@Component
public class AssuredTenancyRentSectionRoutingPolicy implements RentSectionRoutingPolicy {

    @Override
    public YesOrNo shouldShowRentSection(PCSCase caseData) {
        if (caseData.getClaimDueToRentArrears() == YesOrNo.YES) {
            return YesOrNo.YES;
        } else {
            return checkNoRentArrearsGrounds(caseData);
        }
    }

    private YesOrNo checkNoRentArrearsGrounds(PCSCase caseData) {
        if (caseData.isLegalRepPrivateLandlordClaim()) {
            return YesOrNo.from(
                hasPrivateLandlordRentArrearsGround(caseData.privateLandlordClaim().getGroundsForPossession()));
        }

        AssuredNoArrearsPossessionGrounds options = caseData.getNoRentArrearsGroundsOptions();
        if (options == null) {
            return YesOrNo.NO;
        }
        Set<AssuredMandatoryGround> mandatoryGrounds = options.getMandatoryGrounds();
        Set<AssuredDiscretionaryGround> discretionaryGrounds = options.getDiscretionaryGrounds();

        if (mandatoryGrounds == null && discretionaryGrounds == null) {
            return YesOrNo.NO;
        }

        boolean hasRentRelatedGrounds =
            (mandatoryGrounds != null && mandatoryGrounds.contains(SERIOUS_RENT_ARREARS_GROUND8))
            || (discretionaryGrounds != null && (
                discretionaryGrounds.contains(AssuredDiscretionaryGround.RENT_ARREARS_GROUND10)
                || discretionaryGrounds.contains(AssuredDiscretionaryGround.PERSISTENT_DELAY_GROUND11)
            ));

        return YesOrNo.from(hasRentRelatedGrounds);
    }

    private static boolean hasPrivateLandlordRentArrearsGround(PrivateLandlordGroundsForPossession grounds) {
        if (grounds == null) {
            return false;
        }
        return Stream.<PrivateLandlordAssuredGroundOption>concat(
                Optional.ofNullable(grounds.getNoArrearsMandatoryGrounds()).stream().flatMap(Set::stream),
                Optional.ofNullable(grounds.getNoArrearsDiscretionaryGrounds()).stream().flatMap(Set::stream))
            .map(PrivateLandlordAssuredGroundOption::getGround)
            .anyMatch(PrivateLandlordAssuredGround::isRentArrears);
    }

    @Override
    public boolean supports(CombinedLicenceType tenancyType) {
        return ASSURED_TENANCY == tenancyType;
    }
}

