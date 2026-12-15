package uk.gov.hmcts.reform.pcs.ccd.common;

import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.FieldCollection.FieldCollectionBuilder;
import uk.gov.hmcts.ccd.sdk.api.callback.MidEvent;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskListSection;

public class PageBuilder {

    private final EventBuilder<PCSCase, UserRole, State> eventBuilder;

    public PageBuilder(EventBuilder<PCSCase, UserRole, State> eventBuilder) {
        this.eventBuilder = eventBuilder;
    }

    public FieldCollectionBuilder<PCSCase, State, EventBuilder<PCSCase, UserRole, State>> page(String id) {
        return eventBuilder.fields().page(id);
    }

    public FieldCollectionBuilder<PCSCase, State, EventBuilder<PCSCase, UserRole, State>> page(
        String id, MidEvent<PCSCase, State> midEventCallback) {
        return eventBuilder.fields().page(id, midEventCallback);
    }

    /**
     * Starts a task list section: the pages added next belong to it. Builders that do not track a task list
     * ignore the call.
     */
    public PageBuilder section(TaskListSection<PCSCase> section) {
        return this;
    }

    public PageBuilder add(CcdPageConfiguration pageConfiguration) {
        pageConfiguration.addTo(this);
        return this;
    }
}
