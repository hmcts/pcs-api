package uk.gov.hmcts.reform.pcs.hearings.notice;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.SchedulableInstance;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NewHearingNoticeEmailSchedulerTest {

    @Mock
    private SchedulerClient schedulerClient;
    @Mock
    private FeatureToggleService featureToggleService;
    @InjectMocks
    private NewHearingNoticeEmailScheduler scheduler;

    private final NewHearingNoticeEmailTaskData data = NewHearingNoticeEmailTaskData.builder()
        .caseReference(1234L).hmcHearingId("2000000001").plannedHearingVersion(3).build();

    @Test
    @SuppressWarnings("unchecked")
    void shouldScheduleOneTaskPerHearingVersion() {
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);

        scheduler.schedule(data);

        ArgumentCaptor<SchedulableInstance<NewHearingNoticeEmailTaskData>> captor =
            ArgumentCaptor.forClass(SchedulableInstance.class);
        verify(schedulerClient).scheduleIfNotExists(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo("2000000001-p3");
        assertThat(captor.getValue().getTaskName()).isEqualTo(NewHearingNoticeEmailTaskComponent.TASK_NAME);
        assertThat(captor.getValue().getTaskInstance().getData()).isEqualTo(data);
    }

    @Test
    void shouldScheduleNothingWhenHmcIntegrationIsOff() {
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(false);

        scheduler.schedule(data);

        verifyNoInteractions(schedulerClient);
    }
}
