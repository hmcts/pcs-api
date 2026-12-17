package uk.gov.hmcts.reform.pcs.hearings.messaging;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingService;

@Slf4j
@Component
@Conditional(HmcServiceBusConfiguration.Configured.class)
public class HmcHearingRetrievalHandler implements HmcHearingMessageHandler {

    private final HmcHearingService hmcHearingService;

    public HmcHearingRetrievalHandler(HmcHearingService hmcHearingService) {
        this.hmcHearingService = hmcHearingService;
    }

    @Override
    public void handle(HmcHearingResponse message) {
        hmcHearingService.getHearing(message.getCaseRef(), message.getHearingID());
        log.info("Retrieved hearing {} for case {} from HMC", message.getHearingID(),
                 message.getCaseRef());
    }
}
