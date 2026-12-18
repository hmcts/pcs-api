package uk.gov.hmcts.reform.pcs.paperscan.task;

import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PaperScanCleanupScheduledTaskTest {

    @Mock
    private PaperScanService paperScanService;

    @Test
    void shouldDeleteTheScansThatNeverMadeACaseAfterTheConfiguredNumberOfHours() {
        // Given
        PaperScanCleanupScheduledTask underTest = new PaperScanCleanupScheduledTask(
            "DAILY|03:30", 20, 3, Duration.ofSeconds(10), paperScanService);

        // When
        underTest.runSweep();

        // Then
        verify(paperScanService).deleteUnusedOlderThan(Duration.ofHours(20));
    }

    @Test
    void shouldBeARecurringTaskNamedForThePaperScanCleanup() {
        // Given
        PaperScanCleanupScheduledTask underTest = new PaperScanCleanupScheduledTask(
            "DAILY|03:30", 20, 3, Duration.ofSeconds(10), paperScanService);

        // When
        RecurringTask<Void> task = underTest.paperScanCleanupTask();

        // Then
        assertThat(task.getTaskName()).isEqualTo("paper-scan-cleanup-task");
    }
}
