package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.page.builder.DraftSavedListener;

/**
 * Each time a page of the enforcement journey saves the draft, records who saved it and restarts the time until
 * the draft is deleted. Both enforcement events (start and resume) save their draft under
 * {@link EventId#enforceTheOrder}.
 */
@Component
@AllArgsConstructor
public class EnforcementDraftSavedListener implements DraftSavedListener {

    private final EnforcementOrderService enforcementOrderService;

    @Override
    public EventId eventId() {
        return EventId.enforceTheOrder;
    }

    @Override
    public void onDraftSaved(long caseReference) {
        enforcementOrderService.recordDraftSaved(caseReference);
    }
}
