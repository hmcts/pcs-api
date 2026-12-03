package uk.gov.hmcts.reform.pcs.sdp;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.Task;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SdpFullExportScheduledTaskTest {

    private static final String FULL_RUN_AT = "2026-12-05T03:00:00Z";

    @Mock
    private ExportService exportService;

    @Mock
    private FeatureToggleService featureToggleService;

    @Mock
    private SchedulerClient schedulerClient;

    @Test
    void shouldBuildOneTimeTask() {
        assertThat(component(true, FULL_RUN_AT).sdpFullExportTask()).isInstanceOf(Task.class);
    }

    @Test
    void shouldScheduleWhenFullRunAtIsSet() {
        when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

        component(true, FULL_RUN_AT).run(new DefaultApplicationArguments());

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(schedulerClient).scheduleIfNotExists(captor.capture());
        assertThat(captor.getValue().toString()).contains(FULL_RUN_AT);
        assertThat(Instant.parse(FULL_RUN_AT)).isEqualTo(Instant.parse("2026-12-05T03:00:00Z"));
    }

    @Test
    void shouldNotScheduleWhenFullRunAtIsBlank() {
        component(true, "").run(new DefaultApplicationArguments());
        component(true, "  ").run(new DefaultApplicationArguments());

        verify(schedulerClient, never()).scheduleIfNotExists(any());
    }

    @Test
    void shouldRunFullExportWhenEnabledAndFeatureFlagOn() {
        when(featureToggleService.isEnabled(FeatureFlag.SDP_EXPORT)).thenReturn(true);

        component(true, FULL_RUN_AT).runFullExport();

        verify(exportService).exportAllClaims();
    }

    @Test
    void shouldNotRunFullExportWhenDisabled() {
        component(false, FULL_RUN_AT).runFullExport();

        verifyNoInteractions(exportService);
    }

    @Test
    void shouldNotRunFullExportWhenFeatureFlagOff() {
        when(featureToggleService.isEnabled(FeatureFlag.SDP_EXPORT)).thenReturn(false);

        component(true, FULL_RUN_AT).runFullExport();

        verifyNoInteractions(exportService);
    }

    private SdpFullExportScheduledTask component(boolean enabled, String fullRunAt) {
        return new SdpFullExportScheduledTask(
            exportService, featureToggleService, schedulerClient, enabled, fullRunAt);
    }
}
