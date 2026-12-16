package uk.gov.hmcts.reform.pcs.ccd.task;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterStatusSyncService;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class LetterStatusSyncScheduledTaskTest {

    @Mock
    private LetterStatusSyncService letterStatusSyncService;

    @Test
    void parsesTheDefaultAndTestEnvironmentSchedules() {
        assertThatCode(() -> task("FIXED_DELAY|3600s").letterStatusSyncTask()).doesNotThrowAnyException();
        assertThatCode(() -> task("FIXED_DELAY|900s").letterStatusSyncTask()).doesNotThrowAnyException();
    }

    @Test
    void syncsLetters() {
        task("FIXED_DELAY|900s").runSync();

        verify(letterStatusSyncService).syncLetters();
    }

    private LetterStatusSyncScheduledTask task(String schedule) {
        return new LetterStatusSyncScheduledTask(letterStatusSyncService, schedule);
    }
}
