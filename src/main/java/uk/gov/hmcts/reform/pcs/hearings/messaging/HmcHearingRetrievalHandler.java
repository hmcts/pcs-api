package uk.gov.hmcts.reform.pcs.hearings.messaging;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingUpdate;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingNoticeScheduler;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingService;

@Slf4j
@Component
@Conditional(HmcServiceBusConfiguration.Configured.class)
public class HmcHearingRetrievalHandler implements HmcHearingMessageHandler {

    static final String LISTED_HMC_STATUS = "LISTED";
    static final String FIXED_LISTING_STATUS = "FIXED";

    private final HmcHearingService hmcHearingService;
    private final HmcHearingNoticeScheduler hmcHearingNoticeScheduler;

    public HmcHearingRetrievalHandler(HmcHearingService hmcHearingService,
                                      HmcHearingNoticeScheduler hmcHearingNoticeScheduler) {
        this.hmcHearingService = hmcHearingService;
        this.hmcHearingNoticeScheduler = hmcHearingNoticeScheduler;
    }

    @Override
    public void handle(HmcHearingResponse message) {
        GetHearingResponse hearing = hmcHearingService.getHearing(message.getCaseRef(), message.getHearingID());
        log.info("Retrieved hearing {} for case {} from HMC", message.getHearingID(),
                 message.getCaseRef());

        if (isListedAndFixed(message) && hasResponseVersion(message, hearing)) {
            // A repeated LISTED message carries the same response version, so while the first one's task is waiting
            // the scheduler does not schedule another.
            hmcHearingNoticeScheduler.schedule(HmcHearingNoticeTaskData.from(message, hearing));
        }
    }

    private static boolean isListedAndFixed(HmcHearingResponse message) {
        HmcHearingUpdate update = message.getHearingUpdate();
        String hmcStatus = update == null ? null : update.getHmcStatus();
        String listingStatus = update == null ? null : update.getHearingListingStatus();
        if (LISTED_HMC_STATUS.equals(hmcStatus) && FIXED_LISTING_STATUS.equals(listingStatus)) {
            return true;
        }
        log.info("No hearing notice for hearing {} on case {}: HMC status is {} and listing status is {}",
                 message.getHearingID(), message.getCaseRef(), hmcStatus, listingStatus);
        return false;
    }

    private static boolean hasResponseVersion(HmcHearingResponse message, GetHearingResponse hearing) {
        if (HmcHearingNoticeTaskData.responseVersion(hearing) != null) {
            return true;
        }
        log.warn("No hearing notice for listed hearing {} on case {}: HMC's reply has no response version",
                 message.getHearingID(), message.getCaseRef());
        return false;
    }
}
