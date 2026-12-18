package uk.gov.hmcts.reform.pcs.paperscan.task;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.SchedulableInstance;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.SCAN_ID;

@ExtendWith(MockitoExtension.class)
class ScanExtractionSchedulerTest {

    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");

    @Mock
    private SchedulerClient schedulerClient;

    @Test
    @SuppressWarnings("unchecked")
    void shouldScheduleTheReadingOfTheScanByItsIdAfterTheInitialDelay() {
        // Given
        ScanExtractionScheduler underTest = new ScanExtractionScheduler(
            schedulerClient, Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofSeconds(5));

        // When
        underTest.schedule(SCAN_ID);

        // Then
        ArgumentCaptor<SchedulableInstance<?>> captor = ArgumentCaptor.forClass(SchedulableInstance.class);
        verify(schedulerClient).scheduleIfNotExists(captor.capture());
        SchedulableInstance<?> scheduled = captor.getValue();
        assertThat(scheduled.getTaskInstance().getTaskName())
            .isEqualTo(ScanExtractionTaskComponent.SCAN_EXTRACTION_TASK_DESCRIPTOR.getTaskName());
        assertThat(scheduled.getTaskInstance().getId()).isEqualTo(SCAN_ID.toString());
        assertThat(((ScanExtractionTaskData) scheduled.getTaskInstance().getData()).getScanId())
            .isEqualTo(SCAN_ID.toString());
        assertThat(scheduled.getNextExecutionTime(Instant.now())).isEqualTo(NOW.plusSeconds(5));
    }
}
