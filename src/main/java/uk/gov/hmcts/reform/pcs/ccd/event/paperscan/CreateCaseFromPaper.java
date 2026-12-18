package uk.gov.hmcts.reform.pcs.ccd.event.paperscan;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.page.paperscan.UploadPaperScan;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.task.ScanExtractionTaskComponent;
import uk.gov.hmcts.reform.pcs.paperscan.task.ScanExtractionTaskData;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.createCaseFromPaper;

/**
 * A caseworker creates a case from a scanned paper claim. The case is created without a property address, because
 * that comes from the scan, and a task reads the scan. The caseworker who creates the case reviews what was read
 * from the case's 'Review paper claim' next step.
 */
@Slf4j
@Component
public class CreateCaseFromPaper implements CCDConfig<PCSCase, State, UserRole> {

    private final PaperScanService paperScanService;
    private final SchedulerClient schedulerClient;
    private final Clock utcClock;
    private final Duration initialDelay;

    public CreateCaseFromPaper(PaperScanService paperScanService,
                               SchedulerClient schedulerClient,
                               Clock utcClock,
                               @Value("${document-intelligence.extraction.initial-delay}") Duration initialDelay) {
        this.paperScanService = paperScanService;
        this.schedulerClient = schedulerClient;
        this.utcClock = utcClock;
        this.initialDelay = initialDelay;
    }

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        EventBuilder<PCSCase, UserRole, State> eventBuilder = configBuilder
            .decentralisedEvent(createCaseFromPaper.name(), this::submit)
            .initialState(State.AWAITING_SUBMISSION_TO_HMCTS)
            .name("Create case from paper")
            .description("Create a case from a scanned paper claim")
            .showSummary()
            .endButtonLabel("Upload scan")
            .grant(Permission.CRU, CASEWORKER_ROLES)
            .grantHistoryOnly(JUDICIAL_HISTORY_ROLES);

        new PageBuilder(eventBuilder)
            .add(new UploadPaperScan());
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        long caseReference = eventPayload.caseReference();

        paperScanService.createCaseWithScan(caseReference, eventPayload.caseData().getPaperScanDocument());
        scheduleExtraction(caseReference);

        return SubmitResponse.<State>builder()
            .confirmationBody("""
                ---
                <h3>What happens next</h3>

                The scan is being read. When it has been read, review the claim details from the case's
                'Review paper claim' next step.
                """)
            .build();
    }

    private void scheduleExtraction(long caseReference) {
        String reference = String.valueOf(caseReference);
        schedulerClient.scheduleIfNotExists(
            ScanExtractionTaskComponent.SCAN_EXTRACTION_TASK_DESCRIPTOR
                .instance(reference)
                .data(ScanExtractionTaskData.builder().caseReference(reference).build())
                .scheduledTo(Instant.now(utcClock).plus(initialDelay))
        );
    }
}
