package uk.gov.hmcts.reform.pcs.ccd.page.builder;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.reform.pcs.ccd.CaseType;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.DraftProgressService;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskList;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskListRegistry;

@Component
@AllArgsConstructor
public class SavingPageBuilderFactory {

    private final DraftCaseDataService draftCaseDataService;
    private final DraftProgressService draftProgressService;
    private final TaskListRegistry taskListRegistry;

    public SavingPageBuilder create(EventBuilder<PCSCase, UserRole, State> eventBuilder, EventId eventId) {
        return new SavingPageBuilder(draftCaseDataService, eventBuilder, eventId);
    }

    /**
     * Creates a builder whose sections form a task list for the event, available from the
     * {@link TaskListRegistry} once the pages have been configured.
     */
    public SavingPageBuilder createWithTaskList(EventBuilder<PCSCase, UserRole, State> eventBuilder,
                                                EventId eventId) {
        TaskList<PCSCase> taskList = new TaskList<>(
            CaseType.getJurisdictionId(), CaseType.getCaseType(), eventId.name());
        taskListRegistry.register(eventId, taskList);
        return new SavingPageBuilder(draftCaseDataService, eventBuilder, eventId, draftProgressService, taskList);
    }

}
