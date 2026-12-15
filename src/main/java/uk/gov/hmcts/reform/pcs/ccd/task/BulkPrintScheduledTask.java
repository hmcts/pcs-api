package uk.gov.hmcts.reform.pcs.ccd.task;

import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.Schedules;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityType;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.ClaimPackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.DefencePackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.GenAppPackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HearingNoticePackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.OrderPackSender;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * Recurring db-scheduler task that posts ready claim packs. Reads {@code claim_activity_log} for cases with
 * generated documents and sends any pack not yet sent. Gated by the {@code BULK_PRINT} feature flag; cadence is
 * environment-configurable via {@code BULK_PRINT_SCHEDULE} (daily at 15:00 UK time by default, faster on PR/AAT).
 *
 * <p>Building packs fetches and converts every document in them, so the sweep runs only on instances with
 * {@code BULK_PRINT_WORKER_ENABLED} on (the default). Where a separate worker release runs, the API release turns it
 * off: the task is then not registered there, and db-scheduler leaves its executions to the worker, so request
 * threads do not share heap and CPU with it.
 */
@Slf4j
@Component
public class BulkPrintScheduledTask {

    public static final String BULK_PRINT_TASK_NAME = "bulk-print-task";
    private static final String MDC_TASK_NAME = "taskName";

    private final FeatureToggleService featureToggleService;
    private final ClaimActivityLogRepository claimActivityLogRepository;
    private final ClaimPackSender claimPackSender;
    private final DefencePackSender defencePackSender;
    private final GenAppPackSender genAppPackSender;
    private final HearingNoticePackSender hearingNoticePackSender;
    private final OrderPackSender orderPackSender;
    private final String schedule;
    private final Integer lookbackHours;

    public BulkPrintScheduledTask(FeatureToggleService featureToggleService,
                                        ClaimActivityLogRepository claimActivityLogRepository,
                                        ClaimPackSender claimPackSender,
                                        DefencePackSender defencePackSender,
                                        GenAppPackSender genAppPackSender,
                                        HearingNoticePackSender hearingNoticePackSender,
                                        OrderPackSender orderPackSender,
                                        @Value("${bulk-print.schedule}") String schedule,
                                        @Value("${bulk-print.lookback-hours:#{null}}") Integer lookbackHours) {
        this.featureToggleService = featureToggleService;
        this.claimActivityLogRepository = claimActivityLogRepository;
        this.claimPackSender = claimPackSender;
        this.defencePackSender = defencePackSender;
        this.genAppPackSender = genAppPackSender;
        this.hearingNoticePackSender = hearingNoticePackSender;
        this.orderPackSender = orderPackSender;
        this.schedule = schedule;
        this.lookbackHours = lookbackHours;
    }

    @Bean
    @ConditionalOnProperty(name = "bulk-print.worker.enabled", havingValue = "true", matchIfMissing = true)
    public RecurringTask<Void> bulkPrintTask() {
        return Tasks.recurring(BULK_PRINT_TASK_NAME, Schedules.parseSchedule(schedule))
            .execute((taskInstance, executionContext) -> runSweep());
    }

    private void runSweep() {
        if (!featureToggleService.isEnabled(FeatureFlag.BULK_PRINT)) {
            return;
        }
        MDC.put(MDC_TASK_NAME, BULK_PRINT_TASK_NAME);
        try {
            List<UUID> caseIds = discoverCandidateCases();
            log.info("Bulk print sweep starting for {} candidate cases (lookbackHours={})",
                caseIds.size(), lookbackHours);
            caseIds.forEach(this::sendPacksForCase);
        } finally {
            MDC.remove(MDC_TASK_NAME);
        }
    }

    // Each pack type is independent; isolate each so one failing never stops the others or the sweep.
    private void sendPacksForCase(UUID caseId) {
        sendPhase(caseId, "claim pack", () -> claimPackSender.sendClaimPacks(caseId));
        sendPhase(caseId, "defence pack", () -> defencePackSender.sendDefencePacks(caseId));
        if (featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_3)) {
            sendPhase(caseId, "gen app pack", () -> genAppPackSender.sendGenAppPacks(caseId));
        }
        if (featureToggleService.isEnabled(FeatureFlag.CASE_MANAGEMENT_R2)) {
            sendPhase(caseId, "hearing notice pack",
                () -> hearingNoticePackSender.sendHearingNoticePacks(caseId));
        }
        // Issued orders are posted whatever the make order flag says: only users it is on for can issue one, and the
        // sweep has no user, so the flag would be checked for pcs-api, not for them.
        sendPhase(caseId, "order pack", () -> orderPackSender.sendOrderPacks(caseId));
    }

    private void sendPhase(UUID caseId, String phase, PackSendPhase send) {
        try {
            send.send();
        } catch (Exception e) {
            log.error("Bulk print {} send failed for case {}; continuing", phase, caseId, e);
        }
    }

    @FunctionalInterface
    private interface PackSendPhase {
        void send();
    }

    private List<UUID> discoverCandidateCases() {
        if (lookbackHours == null) {
            return claimActivityLogRepository.findCaseIdsByActivityTypeAndStatus(
                ClaimActivityType.DOCUMENTS_CREATED, ClaimActivityStatus.SUCCESS);
        }
        // UTC to match the DB's timestamp storage; using the JVM's local zone (e.g. BST) would shift the
        // cutoff by the offset and drop or include the wrong cases.
        LocalDateTime cutoff = LocalDateTime.now(ZoneOffset.UTC).minusHours(lookbackHours);
        return claimActivityLogRepository.findCaseIdsByActivityTypeAndStatusCreatedAfter(
            ClaimActivityType.DOCUMENTS_CREATED, ClaimActivityStatus.SUCCESS, cutoff);
    }
}
