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
import java.util.Optional;

/**
 * One-time full SDP export. When {@code sdp.export.full-run-at} is set to a future instant,
 * schedules a single execution at that time. After it has run (or if the time is already past),
 * startups do not book it again, so the env var can stay set without re-firing.
 * Failures (including disabled export / feature flag off) are retried a limited number of times.
 */
@Slf4j
@Component
public class SdpFullExportScheduledTask implements ApplicationRunner {

    static final String TASK_NAME = "sdp-claim-snapshot-full-export";
    static final TaskDescriptor<Void> TASK_DESCRIPTOR = TaskDescriptor.of(TASK_NAME, Void.class);
    private static final int MAX_RETRIES = 3;
    private static final Duration RETRY_DELAY = Duration.ofMinutes(5);

    private final ExportService exportService;
    private final FeatureToggleService featureToggleService;
    private final SchedulerClient schedulerClient;
    private final Clock utcClock;
    private final boolean enabled;
    private final String fullRunAt;

    public SdpFullExportScheduledTask(ExportService exportService,
                                      FeatureToggleService featureToggleService,
                                      SchedulerClient schedulerClient,
                                      @Qualifier("utcClock") Clock utcClock,
                                      @Value("${sdp.export.enabled}") boolean enabled,
                                      @Value("${sdp.export.full-run-at}") String fullRunAt) {
        this.exportService = exportService;
        this.featureToggleService = featureToggleService;
        this.schedulerClient = schedulerClient;
        this.utcClock = utcClock;
        this.enabled = enabled;
        this.fullRunAt = fullRunAt;
    }

    @Bean
    public Task<Void> sdpFullExportTask() {
        return Tasks.oneTime(TASK_DESCRIPTOR)
            .onFailure(FailureHandler.<Void>maxRetries(MAX_RETRIES)
                .withBackoff(RETRY_DELAY)
                .then((complete, operations) -> {
                    log.error("SDP full export gave up after {} failure(s)",
                        complete.getExecution().consecutiveFailures);
                    operations.stop();
                }))
            .execute((taskInstance, executionContext) -> runFullExport());
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }

        futureRunTime().ifPresent(runAt -> {
            boolean booked = schedulerClient.scheduleIfNotExists(
                TASK_DESCRIPTOR.instance(runAt.toString()).scheduledTo(runAt));
            log.info("SDP full export {}: {}", booked ? "scheduled" : "already scheduled", runAt);
        });
    }

    private Optional<Instant> futureRunTime() {
        if (fullRunAt == null || fullRunAt.isBlank()) {
            return Optional.empty();
        }
        try {
            Instant runAt = Instant.parse(fullRunAt.trim());
            if (runAt.isAfter(Instant.now(utcClock))) {
                return Optional.of(runAt);
            }
            log.info("SDP full export time {} has passed; not scheduling", runAt);
        } catch (DateTimeParseException e) {
            log.error("Ignoring invalid sdp.export.full-run-at '{}'", fullRunAt, e);
        }
        return Optional.empty();
    }

    void runFullExport() {
        if (!enabled || !featureToggleService.isEnabled(FeatureFlag.SDP_EXPORT)) {
            throw new IllegalStateException(
                "SDP full export not run: sdp.export.enabled is false or feature flag is off");
        }
        exportService.exportAllClaims();
    }
}
