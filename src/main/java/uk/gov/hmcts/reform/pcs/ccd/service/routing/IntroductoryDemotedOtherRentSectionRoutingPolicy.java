package uk.gov.hmcts.reform.pcs.ccd.service.routing;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;

import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds.RENT_ARREARS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType.DEMOTED_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType.EXCLUDED_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType.INTRODUCTORY_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType.OTHER;

/**
 * Routing policy for Introductory, Demoted, Excluded and Other Tenancy types.
 * Shows Rent Details page when grounds for possession are selected (YES)
 * AND RENT_ARREARS ground is selected.
 */
@Component
public class IntroductoryDemotedOtherRentSectionRoutingPolicy implements RentSectionRoutingPolicy {

    @Override
    public YesOrNo shouldShowRentSection(PCSCase caseData) {
        if (caseData.getIntroductoryDemotedOrOtherGroundsForPossession() == null
            || caseData.getIntroductoryDemotedOrOtherGroundsForPossession()
            .getHasIntroductoryDemotedOtherGroundsForPossession() != VerticalYesNo.YES) {
            return YesOrNo.NO;
        }

        Set<IntroductoryDemotedOrOtherGrounds> grounds = caseData.getIntroductoryDemotedOrOtherGroundsForPossession()
            .getIntroductoryDemotedOrOtherGrounds();
        if (grounds == null || grounds.isEmpty()) {
            return YesOrNo.NO;
        }

        boolean hasRentArrears = grounds.contains(RENT_ARREARS);
        return YesOrNo.from(hasRentArrears);
    }

    @Override
    public boolean supports(CombinedLicenceType tenancyType) {
        return INTRODUCTORY_TENANCY == tenancyType
            || DEMOTED_TENANCY == tenancyType
            || EXCLUDED_TENANCY == tenancyType
            || OTHER == tenancyType;
    }
}

