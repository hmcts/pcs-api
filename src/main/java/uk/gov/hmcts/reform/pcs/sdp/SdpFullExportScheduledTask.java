package uk.gov.hmcts.reform.pcs.sdp;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.Task;
import com.github.kagkarlsson.scheduler.task.TaskDescriptor;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Instant;

/**
 * One-time full SDP export. When {@code sdp.export.full-run-at} is set, schedules a single
 * execution at that instant. After success it does not run again.
 */
@Slf4j
@Component
public class SdpFullExportScheduledTask implements ApplicationRunner {

    static final String TASK_NAME = "sdp-claim-snapshot-full-export";
    static final TaskDescriptor<Void> TASK_DESCRIPTOR = TaskDescriptor.of(TASK_NAME, Void.class);

    private final ExportService exportService;
    private final FeatureToggleService featureToggleService;
    private final SchedulerClient schedulerClient;
    private final boolean enabled;
    private final String fullRunAt;

    public SdpFullExportScheduledTask(ExportService exportService,
                                      FeatureToggleService featureToggleService,
                                      SchedulerClient schedulerClient,
                                      @Value("${sdp.export.enabled}") boolean enabled,
                                      @Value("${sdp.export.full-run-at}") String fullRunAt) {
        this.exportService = exportService;
        this.featureToggleService = featureToggleService;
        this.schedulerClient = schedulerClient;
        this.enabled = enabled;
        this.fullRunAt = fullRunAt;
    }

    @Bean
    public Task<Void> sdpFullExportTask() {
        return Tasks.oneTime(TASK_DESCRIPTOR)
            .execute((taskInstance, executionContext) -> runFullExport());
    }

    @Override
    public void run(ApplicationArguments args) {
        if (fullRunAt == null || fullRunAt.isBlank()) {
            return;
        }
        String instanceId = fullRunAt.trim();
        Instant scheduledTo = Instant.parse(instanceId);
        boolean scheduled = schedulerClient.scheduleIfNotExists(
            TASK_DESCRIPTOR.instance(instanceId).scheduledTo(scheduledTo)
        );
        log.info("SDP full export one-time task {}: {}",
            scheduled ? "scheduled" : "already present", scheduledTo);
    }

    void runFullExport() {
        if (!enabled || !featureToggleService.isEnabled(FeatureFlag.SDP_EXPORT)) {
            log.info("SDP full export skipped: disabled or feature flag off");
            return;
        }
        exportService.exportAllClaims();
    }
}
