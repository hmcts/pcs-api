package uk.gov.hmcts.reform.pcs.ccd.event.paperscan;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.TaskInstanceId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.casedeletion.DeleteThisCase;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.task.ScanExtractionTaskComponent;

import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.deletePaperCase;

/**
 * The caseworker who created a paper case deletes it, when it was created from the wrong scan, until it is reviewed.
 * The case is deleted as {@link DeleteThisCase} deletes a draft claim, and its scan record and any pending
 * extraction task are removed.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DeletePaperCase implements CCDConfig<PCSCase, State, UserRole> {

    private final PaperScanService paperScanService;
    private final SchedulerClient schedulerClient;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        new PageBuilder(configBuilder
                .decentralisedEvent(deletePaperCase.name(), this::submit)
                .forStates(State.AWAITING_SUBMISSION_TO_HMCTS)
                .name("Delete paper case")
                .description("Delete a case created from the wrong scan")
                .ttlIncrement(0)
                .showCondition(ShowConditions.PAPER_CLAIM)
                .grant(Permission.CRUD, UserRole.CREATOR)
                .endButtonLabel("Continue"))
            .page("deletePaperCase")
            .pageLabel("Delete this case")
            .label("deletePaperCase-separator", "---")
            .readonly(PCSCase::getFeatureFlags, ShowConditions.NEVER_SHOW)
            .readonly(PCSCase::getCaseTitleMarkdown, ShowConditions.NEVER_SHOW)
            .mandatory(PCSCase::getDeleteDraftClaim);
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        if (eventPayload.caseData().getDeleteDraftClaim() == YesOrNo.YES) {
            long caseReference = eventPayload.caseReference();
            cancelExtraction(caseReference);
            paperScanService.deleteScan(caseReference);
        }
        return DeleteThisCase.confirmDeletion(eventPayload);
    }

    // One already running finds the case gone and stops by itself.
    private void cancelExtraction(long caseReference) {
        TaskInstanceId pending = TaskInstanceId.of(
            ScanExtractionTaskComponent.SCAN_EXTRACTION_TASK_DESCRIPTOR.getTaskName(), String.valueOf(caseReference));
        try {
            if (schedulerClient.getScheduledExecution(pending).filter(execution -> !execution.isPicked()).isPresent()) {
                schedulerClient.cancel(pending);
            }
        } catch (RuntimeException e) {
            log.warn("Could not cancel the pending scan extraction for case {}", caseReference, e);
        }
    }
}
