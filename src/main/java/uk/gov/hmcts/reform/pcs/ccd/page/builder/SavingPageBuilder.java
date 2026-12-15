package uk.gov.hmcts.reform.pcs.ccd.page.builder;

import com.fasterxml.jackson.databind.JsonNode;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.FieldCollection.FieldCollectionBuilder;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.callback.MidEvent;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.DraftProgressService;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.PageFieldIndex;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskList;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskListSection;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class SavingPageBuilder extends PageBuilder {

    private final DraftCaseDataService draftCaseDataService;
    private final EventId eventId;
    private final DraftProgressService draftProgressService;
    private final TaskList<PCSCase> taskList;
    private final EventBuilder<PCSCase, UserRole, State> eventBuilder;
    private TaskListSection<PCSCase> currentSection;
    private Map<String, Set<String>> pageKeys;

    public SavingPageBuilder(DraftCaseDataService draftCaseDataService,
                             EventBuilder<PCSCase, UserRole, State> eventBuilder, EventId eventId) {

        this(draftCaseDataService, eventBuilder, eventId, null, null);
    }

    /**
     * A builder for an event with a task list. Each page saved is recorded in the draft, and the saved draft is
     * merged under the payload of every page, so a page entered from the task list sees the whole claim.
     */
    public SavingPageBuilder(DraftCaseDataService draftCaseDataService,
                             EventBuilder<PCSCase, UserRole, State> eventBuilder,
                             EventId eventId,
                             DraftProgressService draftProgressService,
                             TaskList<PCSCase> taskList) {

        super(eventBuilder);
        this.draftCaseDataService = draftCaseDataService;
        this.eventId = eventId;
        this.draftProgressService = draftProgressService;
        this.taskList = taskList;
        this.eventBuilder = eventBuilder;
    }

    @Override
    public SavingPageBuilder section(TaskListSection<PCSCase> section) {
        if (taskList != null) {
            taskList.addSection(section);
            currentSection = section;
        }
        return this;
    }

    @Override
    public FieldCollectionBuilder<PCSCase, State, EventBuilder<PCSCase, UserRole, State>> page(String id) {
        SavingMidEventDecorator savingMidEventDecorator = new SavingMidEventDecorator(id, null);
        return super.page(id, savingMidEventDecorator::handleMidEvent);
    }

    @Override
    public FieldCollectionBuilder<PCSCase, State, EventBuilder<PCSCase, UserRole, State>> page(
        String id, MidEvent<PCSCase, State> midEventCallback) {

        SavingMidEventDecorator savingMidEventDecorator = new SavingMidEventDecorator(id, midEventCallback);
        return super.page(id, savingMidEventDecorator::handleMidEvent);
    }

    private synchronized Set<String> keysOwnedBy(String pageId) {
        if (pageKeys == null) {
            pageKeys = PageFieldIndex.ownedByPage(eventBuilder.fields().build());
        }
        return pageKeys.getOrDefault(pageId, Set.of());
    }

    private void declarePage(String pageId) {
        if (currentSection != null) {
            currentSection.addPage(pageId);
        }
    }

    private class SavingMidEventDecorator {

        private final String pageId;
        private final MidEvent<PCSCase, State> wrappedMidEvent;

        SavingMidEventDecorator(String pageId, MidEvent<PCSCase, State> midEvent) {
            this.pageId = pageId;
            this.wrappedMidEvent = midEvent;
            declarePage(pageId);
        }

        public AboutToStartOrSubmitResponse<PCSCase, State> handleMidEvent(CaseDetails<PCSCase, State> details,
                                                                           CaseDetails<PCSCase, State> detailsBefore) {

            long caseReference = details.getId();
            PCSCase caseData = details.getData();

            Set<String> pageOwnedKeys = draftProgressService != null ? keysOwnedBy(pageId) : Set.of();
            JsonNode answersBeforeCallback = null;
            if (draftProgressService != null) {
                draftProgressService.mergeSavedAnswers(caseReference, eventId, caseData, pageOwnedKeys);
                answersBeforeCallback = draftProgressService.snapshot(caseData);
            }

            AboutToStartOrSubmitResponse<PCSCase, State> wrappedMidEventResponse = null;
            if (wrappedMidEvent != null) {
                wrappedMidEventResponse = wrappedMidEvent.handle(details, detailsBefore);
            }

            if (draftProgressService != null) {
                boolean pageAccepted = wrappedMidEventResponse == null
                    || wrappedMidEventResponse.getErrors() == null
                    || wrappedMidEventResponse.getErrors().isEmpty();
                draftProgressService.saveAnswers(
                    caseReference, eventId, pageAccepted ? pageId : null, caseData, answersBeforeCallback,
                    pageOwnedKeys);
            } else {
                draftCaseDataService.patchUnsubmittedEventData(caseReference, caseData, eventId);
            }

            return Optional.ofNullable(wrappedMidEventResponse)
                .orElseGet(() -> AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                        .data(details.getData())
                        .build());
        }
    }
}
