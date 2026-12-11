package uk.gov.hmcts.reform.pcs.ccd.task;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.github.kagkarlsson.scheduler.task.CompletionHandler;
import com.github.kagkarlsson.scheduler.task.ExecutionContext;
import com.github.kagkarlsson.scheduler.task.TaskInstance;
import com.github.kagkarlsson.scheduler.task.helper.CustomTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.task.HmcHearingNoticeTaskComponent.HMC_HEARING_NOTICE_TASK_DESCRIPTOR;

@ExtendWith(MockitoExtension.class)
class HmcHearingNoticeTaskComponentTest {

    private static final long CASE_REFERENCE = 1234567890123456L;
    private static final String HMC_HEARING_ID = "2000000123";
    private static final String TASK_ID = HMC_HEARING_ID + "-p2";

    @Mock
    private TaskInstance<HmcHearingNoticeTaskData> taskInstance;
    @Mock
    private ExecutionContext executionContext;

    private HmcHearingNoticeTaskComponent component;
    private Logger componentLogger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        component = new HmcHearingNoticeTaskComponent(24, Duration.ofHours(1));
        componentLogger = (Logger) LoggerFactory.getLogger(HmcHearingNoticeTaskComponent.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        componentLogger.addAppender(logAppender);
    }

    @AfterEach
    void tearDown() {
        componentLogger.detachAppender(logAppender);
    }

    @Test
    void shouldDescribeTheTaskTheSchedulerSchedules() {
        assertThat(HMC_HEARING_NOTICE_TASK_DESCRIPTOR.getTaskName()).isEqualTo("hmc-hearing-notice-task");
        assertThat(HMC_HEARING_NOTICE_TASK_DESCRIPTOR.getDataClass()).isEqualTo(HmcHearingNoticeTaskData.class);
    }

    @Test
    void shouldRegisterTheTaskUnderItsName() {
        // when
        CustomTask<HmcHearingNoticeTaskData> task = component.hmcHearingNoticeTask();

        // then
        assertThat(task.getName()).isEqualTo("hmc-hearing-notice-task");
    }

    @Test
    void shouldLogThatNoticeDataIsReadyAndRemoveTheTask() {
        // given
        when(taskInstance.getData()).thenReturn(taskData());
        when(taskInstance.getId()).thenReturn(TASK_ID);

        // when
        CompletionHandler<HmcHearingNoticeTaskData> result =
            component.hmcHearingNoticeTask().execute(taskInstance, executionContext);

        // then
        assertThat(result).isInstanceOf(CompletionHandler.OnCompleteRemove.class);
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .startsWith("Hearing notice task " + TASK_ID + " ran")
            .contains(HMC_HEARING_ID, "version 2", String.valueOf(CASE_REFERENCE)));
    }

    @Test
    void shouldTagTheLogWithTheCaseAndHearingAndClearTheTagsAfterwards() {
        // given
        when(taskInstance.getData()).thenReturn(taskData());

        // when
        component.hmcHearingNoticeTask().execute(taskInstance, executionContext);

        // then
        assertThat(logAppender.list.getFirst().getMDCPropertyMap())
            .containsEntry("caseReference", String.valueOf(CASE_REFERENCE))
            .containsEntry("hmcHearingId", HMC_HEARING_ID)
            .containsEntry("taskName", "hmc-hearing-notice-task");
        assertThat(MDC.get("caseReference")).isNull();
        assertThat(MDC.get("hmcHearingId")).isNull();
        assertThat(MDC.get("taskName")).isNull();
    }

    private List<String> logMessages() {
        return logAppender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private static HmcHearingNoticeTaskData taskData() {
        return HmcHearingNoticeTaskData.builder()
            .caseReference(CASE_REFERENCE)
            .hmcHearingId(HMC_HEARING_ID)
            .requestVersion(2)
            .plannedHearingVersion(2)
            .hearingPriority("Standard")
            .hearingChannelKeys(List.of())
            .build();
    }
}
