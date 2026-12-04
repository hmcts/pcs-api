package uk.gov.hmcts.reform.pcs.ccd.page.builder;

import uk.gov.hmcts.reform.pcs.ccd.event.EventId;

/**
 * Called after a {@link SavingPageBuilder} page has saved the draft for {@link #eventId()}.
 * Spring beans implementing this are picked up by {@link SavingPageBuilderFactory}.
 */
public interface DraftSavedListener {

    EventId eventId();

    void onDraftSaved(long caseReference);
}
