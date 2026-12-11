package uk.gov.hmcts.reform.pcs.hearings.messaging;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingNoticeScheduler;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingPersistenceService;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingService;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Component
@Conditional(HmcServiceBusConfiguration.Configured.class)
public class HmcHearingRetrievalHandler implements HmcHearingNotificationHandler {

    static final String LISTED_HMC_STATUS = "LISTED";
    static final String FIXED_LISTING_STATUS = "FIXED";

    private final HmcHearingService hmcHearingService;
    private final HmcHearingPersistenceService hmcHearingPersistenceService;
    private final HmcHearingNoticeScheduler hmcHearingNoticeScheduler;

    public HmcHearingRetrievalHandler(HmcHearingService hmcHearingService,
                                      HmcHearingPersistenceService hmcHearingPersistenceService,
                                      HmcHearingNoticeScheduler hmcHearingNoticeScheduler) {
        this.hmcHearingService = hmcHearingService;
        this.hmcHearingPersistenceService = hmcHearingPersistenceService;
        this.hmcHearingNoticeScheduler = hmcHearingNoticeScheduler;
    }

    /**
     * Gets the hearing from HMC and saves it. The idempotency key comes from the Service Bus message ID, so a
     * redelivered message has the same key and is not saved twice. Every hearing update is saved, but a notice task
     * is scheduled only when HMC has listed the hearing, List Assist has fixed it, and the save added a new planned
     * hearing version. Scheduling happens after the save has committed, so a save that fails schedules nothing.
     */
    @Override
    public void handle(String messageId, HmcHearingResponse notification) {
        GetHearingResponse hearing = hmcHearingService.getHearing(notification.getCaseRef(),
                                                                  notification.getHearingID());
        log.info("Retrieved hearing {} for case {} from HMC", notification.getHearingID(),
                 notification.getCaseRef());
        Optional<Integer> newPlannedHearingVersion =
            hmcHearingPersistenceService.save(notification, hearing, idempotencyKey(messageId));

        String hmcStatus = hmcStatus(notification);
        String listingStatus = listingStatus(hearing);
        if (!LISTED_HMC_STATUS.equals(hmcStatus) || !FIXED_LISTING_STATUS.equals(listingStatus)) {
            log.info("No hearing notice for hearing {} on case {}: HMC status is {} and listing status is {}",
                     notification.getHearingID(), notification.getCaseRef(), hmcStatus, listingStatus);
            return;
        }
        if (newPlannedHearingVersion.isEmpty()) {
            log.info("No hearing notice for hearing {} on case {}: listing unchanged since the last planned version",
                     notification.getHearingID(), notification.getCaseRef());
            return;
        }

        hmcHearingNoticeScheduler.schedule(HmcHearingNoticeTaskData.from(
            Long.parseLong(notification.getCaseRef()), notification.getHearingID(), newPlannedHearingVersion.get(),
            hearing));
    }

    static UUID idempotencyKey(String messageId) {
        return UUID.nameUUIDFromBytes(("hmc-hearing-message:" + messageId).getBytes(StandardCharsets.UTF_8));
    }

    private static String hmcStatus(HmcHearingResponse notification) {
        return notification.getHearingUpdate() == null ? null : notification.getHearingUpdate().getHmcStatus();
    }

    private static String listingStatus(GetHearingResponse hearing) {
        return hearing == null || hearing.getHearingResponse() == null
            ? null : hearing.getHearingResponse().getListingStatus();
    }
}
