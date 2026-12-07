package uk.gov.hmcts.reform.pcs.sdp;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.FailureHandler;
import com.github.kagkarlsson.scheduler.task.Task;
import com.github.kagkarlsson.scheduler.task.TaskDescriptor;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;

/**
 * One-time full SDP export. When {@code sdp.export.full-run-at} is set to a future instant,
 * schedules a single execution at that time. After it has run (or if the time is already past),
 * startups do not book it again, so the env var can stay set without re-firing.
 * Failures (including disabled export / feature flag off) retry with backoff up to a configured
 * limit, then stop with an error log.
 */
@Slf4j
@Component
public class SdpFullExportScheduledTask implements ApplicationRunner {

    static final String TASK_NAME = "sdp-claim-snapshot-full-export";
    static final TaskDescriptor<Void> TASK_DESCRIPTOR = TaskDescriptor.of(TASK_NAME, Void.class);

    private final ExportService exportService;
    private final FeatureToggleService featureToggleService;
    private final SchedulerClient schedulerClient;
    private final Clock utcClock;
    private final boolean enabled;
    private final String fullRunAt;
    private final int maxRetries;
    private final Duration backoffDelay;

    public SdpFullExportScheduledTask(ExportService exportService,
                                      FeatureToggleService featureToggleService,
                                      SchedulerClient schedulerClient,
                                      @Qualifier("utcClock") Clock utcClock,
                                      @Value("${sdp.export.enabled}") boolean enabled,
                                      @Value("${sdp.export.full-run-at}") String fullRunAt,
                                      @Value("${sdp.export.full-max-retries}") int maxRetries,
                                      @Value("${sdp.export.full-backoff-delay}") Duration backoffDelay) {
        this.exportService = exportService;
        this.featureToggleService = featureToggleService;
        this.schedulerClient = schedulerClient;
        this.utcClock = utcClock;
        this.enabled = enabled;
        this.fullRunAt = fullRunAt;
        this.maxRetries = maxRetries;
        this.backoffDelay = backoffDelay;
    }

    @Bean
    public Task<Void> sdpFullExportTask() {
        return Tasks.oneTime(TASK_DESCRIPTOR)
            .onFailure(FailureHandler.<Void>maxRetries(maxRetries)
                .withBackoff(backoffDelay)
                .then((executionComplete, executionOperations) -> {
                    log.error(
                        "SDP full export gave up after {} consecutive failure(s) for instance {}",
                        executionComplete.getExecution().consecutiveFailures,
                        executionComplete.getExecution().taskInstance.getId()
                    );
                    executionOperations.stop();
                }))
            .execute((taskInstance, executionContext) -> runFullExport());
    }

    @Override
    public void run(ApplicationArguments args) {
        if (fullRunAt == null || fullRunAt.isBlank()) {
            return;
        }
        if (!enabled) {
            log.info("SDP export is disabled; not scheduling full export for {}", fullRunAt);
            return;
        }
        Instant scheduledTo;
        try {
            scheduledTo = Instant.parse(fullRunAt.trim());
        } catch (DateTimeParseException e) {
            log.error("Ignoring invalid sdp.export.full-run-at '{}'", fullRunAt, e);
            return;
        }
        if (!scheduledTo.isAfter(Instant.now(utcClock))) {
            log.info("SDP full export time {} has passed; not scheduling", scheduledTo);
            return;
        }
        // Canonical id so Z and +00:00 collapse to one booking
        String instanceId = scheduledTo.toString();
        boolean scheduled = schedulerClient.scheduleIfNotExists(
            TASK_DESCRIPTOR.instance(instanceId).scheduledTo(scheduledTo)
        );
        log.info("SDP full export one-time task {}: {}",
            scheduled ? "scheduled" : "already present", scheduledTo);
    }

    void runFullExport() {
        if (!enabled || !featureToggleService.isEnabled(FeatureFlag.SDP_EXPORT)) {
            // Throw so db-scheduler retries instead of treating a skip as success (which would
            // delete the one-time row and permanently miss the full export).
            throw new IllegalStateException(
                "SDP full export not run: sdp.export.enabled is false or feature flag is off");
        }
        exportService.exportAllClaims();
    }
}
