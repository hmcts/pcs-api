package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.page.builder.DraftSavedListener;

/**
 * Each time a page of the enforcement journey saves the draft, records who saved it, so the draft reminder goes to
 * them. Both enforcement events (start and resume) save their draft under {@link EventId#enforceTheOrder}.
 *
 * <p>By the time this runs the draft has been saved, and recording the saver is not needed to carry on with the
 * journey, so a failure here is logged rather than stopping the user moving to the next page.
 */
@Slf4j
@Component
@AllArgsConstructor
public class EnforcementDraftSavedListener implements DraftSavedListener {

    private final EnforcementApplicationService enforcementApplicationService;

    @Override
    public EventId eventId() {
        return EventId.enforceTheOrder;
    }

    @Override
    public void onDraftSaved(long caseReference) {
        try {
            enforcementApplicationService.recordDraftSaved(caseReference);
        } catch (RuntimeException e) {
            log.error("Failed to record who saved the enforcement draft for case {}", caseReference, e);
        }
    }
}
