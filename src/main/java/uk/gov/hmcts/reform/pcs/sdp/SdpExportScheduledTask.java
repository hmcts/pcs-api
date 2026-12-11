package uk.gov.hmcts.reform.pcs.sdp;

import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.Schedules;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

@Slf4j
@Component
public class SdpExportScheduledTask {

    private static final String TASK_NAME = "sdp-claim-snapshot-export";

    private final ExportService exportService;
    private final FeatureToggleService featureToggleService;
    private final Clock utcClock;
    private final String schedule;
    private final boolean enabled;
    private final String fullRunAt;

    public SdpExportScheduledTask(ExportService exportService,
                                  FeatureToggleService featureToggleService,
                                  @Qualifier("utcClock") Clock utcClock,
                                  @Value("${sdp.export.schedule}") String schedule,
                                  @Value("${sdp.export.enabled}") boolean enabled,
                                  @Value("${sdp.export.full-run-at}") String fullRunAt) {
        this.exportService = exportService;
        this.featureToggleService = featureToggleService;
        this.utcClock = utcClock;
        this.schedule = schedule;
        this.enabled = enabled;
        this.fullRunAt = fullRunAt;
    }

    @Bean
    public RecurringTask<Void> sdpExportTask() {
        return Tasks.recurring(TASK_NAME, Schedules.parseSchedule(schedule))
            .execute((taskInstance, executionContext) -> runExport());
    }

    private void runExport() {
        if (!enabled || !featureToggleService.isEnabled(FeatureFlag.SDP_EXPORT)) {
            return;
        }
        if (isFullExportDay()) {
            exportService.exportAllClaims();
        } else {
            exportService.exportClaims();
        }
    }

    private boolean isFullExportDay() {
        if (fullRunAt == null || fullRunAt.isBlank()) {
            return false;
        }
        try {
            LocalDate fullDay = Instant.parse(fullRunAt.trim()).atZone(ZoneOffset.UTC).toLocalDate();
            return fullDay.equals(LocalDate.now(utcClock));
        } catch (DateTimeParseException e) {
            log.error("Ignoring invalid sdp.export.full-run-at '{}'", fullRunAt, e);
            return false;
        }
    }
}
