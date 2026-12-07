package uk.gov.hmcts.reform.pcs.sdp;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.SchedulableInstance;
import com.github.kagkarlsson.scheduler.task.Task;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SdpFullExportScheduledTaskTest {

    private static final String FULL_RUN_AT = "2026-12-05T03:00:00Z";
    private static final Instant NOW_BEFORE_RUN = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant NOW_AFTER_RUN = Instant.parse("2026-12-06T00:00:00Z");
    private static final int MAX_RETRIES = 3;
    private static final Duration BACKOFF = Duration.ofMinutes(5);

    @Mock
    private ExportService exportService;

    @Mock
    private FeatureToggleService featureToggleService;

    @Mock
    private SchedulerClient schedulerClient;

    @Test
    void shouldBuildOneTimeTask() {
        assertThat(component(true, FULL_RUN_AT, NOW_BEFORE_RUN).sdpFullExportTask()).isInstanceOf(Task.class);
    }

    @Test
    void shouldScheduleWhenFullRunAtIsInTheFuture() {
        when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

        component(true, FULL_RUN_AT, NOW_BEFORE_RUN).run(new DefaultApplicationArguments());

        ArgumentCaptor<SchedulableInstance<?>> captor = ArgumentCaptor.forClass(SchedulableInstance.class);
        verify(schedulerClient).scheduleIfNotExists(captor.capture());
        assertThat(captor.getValue().getTaskInstance().getId()).isEqualTo(FULL_RUN_AT);
        assertThat(captor.getValue().getNextExecutionTime(NOW_BEFORE_RUN))
            .isEqualTo(Instant.parse(FULL_RUN_AT));
    }

    @Test
    void shouldUseCanonicalInstanceIdForEquivalentTimestamps() {
        when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

        component(true, "2026-12-05T03:00:00+00:00", NOW_BEFORE_RUN).run(new DefaultApplicationArguments());

        ArgumentCaptor<SchedulableInstance<?>> captor = ArgumentCaptor.forClass(SchedulableInstance.class);
        verify(schedulerClient).scheduleIfNotExists(captor.capture());
        assertThat(captor.getValue().getTaskInstance().getId()).isEqualTo("2026-12-05T03:00:00Z");
    }

    @Test
    void shouldNotScheduleWhenFullRunAtIsBlank() {
        component(true, "", NOW_BEFORE_RUN).run(new DefaultApplicationArguments());
        component(true, "  ", NOW_BEFORE_RUN).run(new DefaultApplicationArguments());

        verify(schedulerClient, never()).scheduleIfNotExists(any());
    }

    @Test
    void shouldNotScheduleWhenExportIsDisabled() {
        component(false, FULL_RUN_AT, NOW_BEFORE_RUN).run(new DefaultApplicationArguments());

        verify(schedulerClient, never()).scheduleIfNotExists(any());
    }

    @Test
    void shouldNotScheduleWhenFullRunAtHasPassed() {
        component(true, FULL_RUN_AT, NOW_AFTER_RUN).run(new DefaultApplicationArguments());

        verify(schedulerClient, never()).scheduleIfNotExists(any());
    }

    @Test
    void shouldNotScheduleWhenFullRunAtIsInvalid() {
        component(true, "not-an-instant", NOW_BEFORE_RUN).run(new DefaultApplicationArguments());

        verify(schedulerClient, never()).scheduleIfNotExists(any());
    }

    @Test
    void shouldRunFullExportWhenEnabledAndFeatureFlagOn() {
        when(featureToggleService.isEnabled(FeatureFlag.SDP_EXPORT)).thenReturn(true);

        component(true, FULL_RUN_AT, NOW_BEFORE_RUN).runFullExport();

        verify(exportService).exportAllClaims();
    }

    @Test
    void shouldFailWhenDisabledSoSchedulerRetries() {
        assertThatThrownBy(() -> component(false, FULL_RUN_AT, NOW_BEFORE_RUN).runFullExport())
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("not run");

        verifyNoInteractions(exportService);
    }

    @Test
    void shouldFailWhenFeatureFlagOffSoSchedulerRetries() {
        when(featureToggleService.isEnabled(FeatureFlag.SDP_EXPORT)).thenReturn(false);

        assertThatThrownBy(() -> component(true, FULL_RUN_AT, NOW_BEFORE_RUN).runFullExport())
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("not run");

        verifyNoInteractions(exportService);
    }

    private SdpFullExportScheduledTask component(boolean enabled, String fullRunAt, Instant now) {
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        return new SdpFullExportScheduledTask(
            exportService, featureToggleService, schedulerClient, clock, enabled, fullRunAt,
            MAX_RETRIES, BACKOFF);
    }
}
