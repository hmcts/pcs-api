package uk.gov.hmcts.reform.pcs;

import uk.gov.hmcts.rse.ccd.lib.api.CFTLibBoot;
import uk.gov.hmcts.rse.ccd.lib.api.CFTLibBootConfigurer;
import uk.gov.hmcts.rse.ccd.lib.api.HearingsService;

/**
 * Declares PCS as a hearings service, so that ExUI shows its Hearings tab and calls the hearings component of pcs-api,
 * and the Service Bus emulator gets the subscription to HMC's updates for PCS's service id.
 */
public class PcsCftlibBoot implements CFTLibBootConfigurer {

    private static final int PCS_API_PORT = 3206;
    private static final String HMCTS_SERVICE_ID = "AAA3";

    @Override
    public void configure(CFTLibBoot boot) {
        if (CftlibFeatures.enabled("hmc")) {
            boot.addHearingsService(HearingsService.of("PCS", PCS_API_PORT, HMCTS_SERVICE_ID)
                .withSubscription("hmc-to-pcs-subscription"));
        }
    }
}
