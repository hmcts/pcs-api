package uk.gov.hmcts.reform.pcs.ccd.service.routing;

import uk.gov.hmcts.reform.pcs.ccd.service.routing.wales.SecureWalesRentSectionRoutingPolicy;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.wales.StandardOrOtherWalesRentSectionRoutingPolicy;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.wales.WalesRentSectionRoutingService;

import java.util.List;

/**
 * {@link ClaimRoutingFlags} wired with the real rent section routing policies.
 */
public final class TestClaimRoutingFlags {

    private TestClaimRoutingFlags() {
    }

    public static ClaimRoutingFlags create() {
        return new ClaimRoutingFlags(
            new RentSectionRoutingService(List.of(
                new AssuredTenancyRentSectionRoutingPolicy(),
                new IntroductoryDemotedOtherRentSectionRoutingPolicy(),
                new RegulatedTenancyRentSectionRoutingPolicy(),
                new SecureFlexibleRentSectionRoutingPolicy())),
            new WalesRentSectionRoutingService(List.of(
                new SecureWalesRentSectionRoutingPolicy(),
                new StandardOrOtherWalesRentSectionRoutingPolicy())));
    }
}
