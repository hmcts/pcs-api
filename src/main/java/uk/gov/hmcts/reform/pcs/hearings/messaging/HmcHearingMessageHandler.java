package uk.gov.hmcts.reform.pcs.hearings.messaging;

import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;

public interface HmcHearingMessageHandler {

    void handle(String messageId, HmcHearingResponse message);
}
