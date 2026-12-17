package uk.gov.hmcts.reform.pcs.ccd.task;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.github.kagkarlsson.scheduler.task.CompletionHandler;
import com.github.kagkarlsson.scheduler.task.Execution;
import com.github.kagkarlsson.scheduler.task.ExecutionComplete;
import com.github.kagkarlsson.scheduler.task.ExecutionContext;
import com.github.kagkarlsson.scheduler.task.ExecutionOperations;
import com.github.kagkarlsson.scheduler.task.TaskInstance;
import com.github.kagkarlsson.scheduler.task.helper.CustomTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.GenerationDetails;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HmcHearingNoticePackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimActivityLogService;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HmcHearingNoticeService;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.MissingHearingDataException;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.task.HmcHearingNoticeTaskComponent.HMC_HEARING_NOTICE_TASK_DESCRIPTOR;

@ExtendWith(MockitoExtension.class)
class HmcHearingNoticeTaskComponentTest {

    private static final long CASE_REFERENCE = 1234567890123456L;
    private static final String HMC_HEARING_ID = "2000000123";
    private static final int MAX_RETRIES = 24;
    private static final String TASK_ID = HMC_HEARING_ID + "-p2";

    @Mock
    private HmcHearingNoticeService hmcHearingNoticeService;
    @Mock
    private ClaimActivityLogService claimActivityLogService;
    @Mock
    private HmcHearingNoticePackSender hmcHearingNoticePackSender;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private TaskInstance<HmcHearingNoticeTaskData> taskInstance;
    @Mock
    private ExecutionContext executionContext;

    private HmcHearingNoticeTaskComponent component;
    private Logger componentLogger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        component = new HmcHearingNoticeTaskComponent(
            hmcHearingNoticeService, claimActivityLogService, hmcHearingNoticePackSender, featureToggleService,
            MAX_RETRIES, Duration.ofHours(1));
        lenient().when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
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
    void shouldGenerateTheNoticesAndRemoveTheTask() {
        // given
        HmcHearingNoticeTaskData data = taskData();
        when(taskInstance.getData()).thenReturn(data);
        when(taskInstance.getId()).thenReturn(TASK_ID);

        // when
        CompletionHandler<HmcHearingNoticeTaskData> result =
            component.hmcHearingNoticeTask().execute(taskInstance, executionContext);

        // then
        assertThat(result).isInstanceOf(CompletionHandler.OnCompleteRemove.class);
        verify(hmcHearingNoticeService).generateAndAttach(data);
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .startsWith("Hearing notice task " + TASK_ID + " running")
            .contains(HMC_HEARING_ID, "version 2", String.valueOf(CASE_REFERENCE)));
    }

    @Test
    void shouldPostTheNoticesOnceTheyAreAttached() {
        // given
        HmcHearingNoticeTaskData data = taskData();
        when(taskInstance.getData()).thenReturn(data);

        // when
        component.hmcHearingNoticeTask().execute(taskInstance, executionContext);

        // then
        InOrder order = inOrder(hmcHearingNoticeService, hmcHearingNoticePackSender);
        order.verify(hmcHearingNoticeService).generateAndAttach(data);
        order.verify(hmcHearingNoticePackSender).sendHmcHearingNoticePacks(CASE_REFERENCE);
    }

    @Test
    void shouldStillRemoveTheTaskWhenPostingFails() {
        // given
        HmcHearingNoticeTaskData data = taskData();
        when(taskInstance.getData()).thenReturn(data);
        doThrow(new IllegalStateException("send letter down")).when(hmcHearingNoticePackSender)
            .sendHmcHearingNoticePacks(CASE_REFERENCE);

        // when
        CompletionHandler<HmcHearingNoticeTaskData> result =
            component.hmcHearingNoticeTask().execute(taskInstance, executionContext);

        // then
        assertThat(result).isInstanceOf(CompletionHandler.OnCompleteRemove.class);
        verifyNoInteractions(claimActivityLogService);
        ILoggingEvent error = logAppender.list.stream()
            .filter(event -> event.getLevel() == Level.ERROR).findFirst().orElseThrow();
        assertThat(error.getFormattedMessage())
            .startsWith("Posting hearing notices for hearing " + HMC_HEARING_ID)
            .contains(String.valueOf(CASE_REFERENCE), "failed");
        assertThat(error.getThrowableProxy().getClassName()).isEqualTo(IllegalStateException.class.getName());
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldNotRunButTryAgainLaterWhenHmcIntegrationIsOff() {
        // given
        HmcHearingNoticeTaskData data = taskData();
        when(taskInstance.getData()).thenReturn(data);
        when(taskInstance.getId()).thenReturn(TASK_ID);
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(false);
        Instant done = Instant.parse("2026-12-07T10:00:00Z");
        ExecutionComplete complete = mock(ExecutionComplete.class);
        when(complete.getTimeDone()).thenReturn(done);
        ExecutionOperations<HmcHearingNoticeTaskData> operations = mock(ExecutionOperations.class);

        // when
        CompletionHandler<HmcHearingNoticeTaskData> result =
            component.hmcHearingNoticeTask().execute(taskInstance, executionContext);
        result.complete(complete, operations);

        // then
        verifyNoInteractions(hmcHearingNoticeService, claimActivityLogService, hmcHearingNoticePackSender);
        verify(operations).reschedule(complete, done.plus(Duration.ofHours(1)));
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .startsWith("HMC integration is off: hearing notice task " + TASK_ID)
            .contains(HMC_HEARING_ID, String.valueOf(CASE_REFERENCE)));
    }

    @Test
    void shouldRethrowAFailureSoTheTaskIsRetried() {
        // given
        HmcHearingNoticeTaskData data = taskData();
        when(taskInstance.getData()).thenReturn(data);
        when(executionContext.getExecution()).thenReturn(execution(1));
        doThrow(missing()).when(hmcHearingNoticeService).generateAndAttach(data);

        // when / then
        assertThatThrownBy(() -> component.hmcHearingNoticeTask().execute(taskInstance, executionContext))
            .isInstanceOf(MissingHearingDataException.class);
        verify(hmcHearingNoticePackSender, never()).sendHmcHearingNoticePacks(CASE_REFERENCE);
        assertThat(logAppender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .startsWith("Hearing notice attempt 2 failed").contains("hearing type"));
        verifyNoInteractions(claimActivityLogService);
    }

    @Test
    void shouldRecordTheFirstFailureAsRetrying() {
        // given
        HmcHearingNoticeTaskData data = taskData();
        when(taskInstance.getData()).thenReturn(data);
        when(executionContext.getExecution()).thenReturn(execution(0));
        doThrow(missing()).when(hmcHearingNoticeService).generateAndAttach(data);

        // when / then
        assertThatThrownBy(() -> component.hmcHearingNoticeTask().execute(taskInstance, executionContext))
            .isInstanceOf(MissingHearingDataException.class);
        ArgumentCaptor<GenerationDetails> details = ArgumentCaptor.forClass(GenerationDetails.class);
        verify(claimActivityLogService).logGenerationFailure(eq(CASE_REFERENCE), isNull(), details.capture());
        assertThat(details.getValue().documentType()).isEqualTo(DocumentType.NOTICE_OF_HEARING);
        assertThat(details.getValue().terminal()).isFalse();
        assertThat(details.getValue().errorDetail()).contains(HMC_HEARING_ID, "hearing type");
    }

    @Test
    void shouldLogATechnicalErrorAndRecordItWhenTheTaskGivesUp() {
        // given
        HmcHearingNoticeTaskData data = taskData();
        when(taskInstance.getData()).thenReturn(data);
        when(executionContext.getExecution()).thenReturn(execution(MAX_RETRIES));
        doThrow(missing()).when(hmcHearingNoticeService).generateAndAttach(data);

        // when / then
        assertThatThrownBy(() -> component.hmcHearingNoticeTask().execute(taskInstance, executionContext))
            .isInstanceOf(MissingHearingDataException.class);
        ILoggingEvent error = logAppender.list.stream()
            .filter(event -> event.getLevel() == Level.ERROR).findFirst().orElseThrow();
        assertThat(error.getFormattedMessage())
            .startsWith("Technical error")
            .contains("permanently failed", HMC_HEARING_ID, String.valueOf(CASE_REFERENCE));
        assertThat(error.getThrowableProxy().getClassName()).isEqualTo(MissingHearingDataException.class.getName());
        assertThat(error.getMDCPropertyMap())
            .containsEntry("terminalFailure", "true")
            .containsEntry("failureReason", "MissingHearingDataException");
        assertThat(MDC.get("terminalFailure")).isNull();
        ArgumentCaptor<GenerationDetails> details = ArgumentCaptor.forClass(GenerationDetails.class);
        verify(claimActivityLogService).logGenerationFailure(eq(CASE_REFERENCE), isNull(), details.capture());
        assertThat(details.getValue().terminal()).isTrue();
    }

    @Test
    void shouldStillRethrowWhenTheFailureCannotBeRecorded() {
        // given
        HmcHearingNoticeTaskData data = taskData();
        when(taskInstance.getData()).thenReturn(data);
        when(executionContext.getExecution()).thenReturn(execution(0));
        doThrow(missing()).when(hmcHearingNoticeService).generateAndAttach(data);
        doThrow(new IllegalStateException("db down")).when(claimActivityLogService)
            .logGenerationFailure(eq(CASE_REFERENCE), isNull(), any());

        // when / then
        assertThatThrownBy(() -> component.hmcHearingNoticeTask().execute(taskInstance, executionContext))
            .isInstanceOf(MissingHearingDataException.class);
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

    private static MissingHearingDataException missing() {
        return new MissingHearingDataException(HMC_HEARING_ID, CASE_REFERENCE, List.of("hearing type"));
    }

    private static Execution execution(int consecutiveFailures) {
        Execution execution = mock(Execution.class);
        execution.consecutiveFailures = consecutiveFailures;
        return execution;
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
