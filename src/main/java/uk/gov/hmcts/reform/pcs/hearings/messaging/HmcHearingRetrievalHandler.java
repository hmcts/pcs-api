package uk.gov.hmcts.reform.pcs.hearings.messaging;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingPersistenceService;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingService;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Slf4j
@Component
@Conditional(HmcServiceBusConfiguration.Configured.class)
public class HmcHearingRetrievalHandler implements HmcHearingNotificationHandler {

    private final HmcHearingService hmcHearingService;
    private final HmcHearingPersistenceService hmcHearingPersistenceService;

    public HmcHearingRetrievalHandler(HmcHearingService hmcHearingService,
                                      HmcHearingPersistenceService hmcHearingPersistenceService) {
        this.hmcHearingService = hmcHearingService;
        this.hmcHearingPersistenceService = hmcHearingPersistenceService;
    }

    /**
     * Gets the hearing from HMC and saves it. The idempotency key comes from the Service Bus message ID, so a
     * redelivered message has the same key and is not saved twice.
     *
     * <p>A message with no ID is logged and ignored, as it may be corrupted.
     */
    @Override
    public void handle(String messageId, HmcHearingResponse notification) {
        if (StringUtils.isBlank(messageId)) {
            log.error("Ignoring HMC message with no message ID for hearing {} and case {}", notification.getHearingID(),
                      notification.getCaseRef());
            return;
        }
        GetHearingResponse hearing = hmcHearingService.getHearing(notification.getCaseRef(),
                                                                  notification.getHearingID());
        log.info("Retrieved hearing {} for case {} from HMC", notification.getHearingID(),
                 notification.getCaseRef());
        hmcHearingPersistenceService.save(notification, hearing, idempotencyKey(messageId));
    }

    static UUID idempotencyKey(String messageId) {
        return UUID.nameUUIDFromBytes(("hmc-hearing-message:" + messageId).getBytes(StandardCharsets.UTF_8));
    }
}
