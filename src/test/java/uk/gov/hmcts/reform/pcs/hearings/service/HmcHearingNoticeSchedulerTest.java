package uk.gov.hmcts.reform.pcs.hearings.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.ScheduledExecution;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.exceptions.TaskInstanceCurrentlyExecutingException;
import com.github.kagkarlsson.scheduler.serializer.JacksonSerializer;
import com.github.kagkarlsson.scheduler.task.SchedulableInstance;
import com.github.kagkarlsson.scheduler.task.TaskInstanceId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings({"unchecked", "rawtypes"})
class HmcHearingNoticeSchedulerTest {

    private static final long CASE_REFERENCE = 1234567890123456L;
    private static final String HMC_HEARING_ID = "2000000123";
    private static final String STANDARD_SEND_TIME = "15:00";
    private static final ObjectMapper OBJECT_MAPPER = new JacksonConfiguration().getMapper();
    private static final LocalDateTime FIRST_LISTING = LocalDateTime.of(2027, 1, 10, 9, 0);
    private static final LocalDateTime RELISTING = LocalDateTime.of(2027, 1, 10, 11, 30);

    @Mock
    private SchedulerClient schedulerClient;
    @Mock
    private FeatureToggleService featureToggleService;

    private Logger schedulerLogger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        schedulerLogger = (Logger) LoggerFactory.getLogger(HmcHearingNoticeScheduler.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        schedulerLogger.addAppender(logAppender);
    }

    @AfterEach
    void tearDown() {
        schedulerLogger.detachAppender(logAppender);
    }

    @Test
    void shouldScheduleUrgentHearingStraightAway() {
        // given
        Instant now = Instant.parse("2027-01-11T16:30:00Z");

        // when
        SchedulableInstance scheduled = schedule(now, STANDARD_SEND_TIME, "Urgent");

        // then
        assertThat(scheduled.getNextExecutionTime(now)).isEqualTo(now);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "before 3pm in winter runs at 3pm today,                 2027-01-11T14:59:00Z, 2027-01-11T15:00:00Z",
        "at exactly 3pm runs at 3pm today,                       2027-01-11T15:00:00Z, 2027-01-11T15:00:00Z",
        "after 3pm in winter runs at 3pm tomorrow,               2027-01-11T15:01:00Z, 2027-01-12T15:00:00Z",
        "after 3pm UK time in summer runs at 3pm UK tomorrow,    2027-07-12T14:30:00Z, 2027-07-13T14:00:00Z",
        "clocks going forward overnight keeps 3pm UK time,       2027-03-27T16:00:00Z, 2027-03-28T14:00:00Z"
    })
    void shouldScheduleStandardHearingForTheNextThreePmUkTime(String scenario, Instant now, Instant expected) {
        // when
        SchedulableInstance scheduled = schedule(now, STANDARD_SEND_TIME, "Standard");

        // then
        assertThat(scheduled.getNextExecutionTime(now)).isEqualTo(expected);
    }

    @Test
    void shouldUseConfiguredStandardSendTime() {
        // given
        Instant now = Instant.parse("2027-01-11T08:00:00Z");

        // when
        SchedulableInstance scheduled = schedule(now, "09:30", "Standard");

        // then
        assertThat(scheduled.getNextExecutionTime(now)).isEqualTo(Instant.parse("2027-01-11T09:30:00Z"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "urgent", "Unknown"})
    void shouldScheduleStraightAwayAndWarnWhenPriorityIsNotUrgentOrStandard(String priority) {
        // given
        Instant now = Instant.parse("2027-01-11T10:00:00Z");

        // when
        SchedulableInstance scheduled = schedule(now, STANDARD_SEND_TIME, priority);

        // then
        assertThat(scheduled.getNextExecutionTime(now)).isEqualTo(now);
        assertThat(logAppender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains(HMC_HEARING_ID, String.valueOf(CASE_REFERENCE));
        });
    }

    @Test
    void shouldScheduleOneTaskPerRequestVersionCarryingTheTaskData() {
        // given
        Instant now = Instant.parse("2027-01-11T10:00:00Z");
        HmcHearingNoticeTaskData data = taskData("Urgent");

        // when
        SchedulableInstance scheduled = schedule(now, STANDARD_SEND_TIME, data);

        // then
        assertThat(scheduled.getTaskName()).isEqualTo("hmc-hearing-notice-task");
        assertThat(scheduled.getId()).isEqualTo(HMC_HEARING_ID);
        assertThat(scheduled.getTaskInstance().getData()).isEqualTo(data);
    }

    @Test
    void shouldLogTaskCreationWithTheRelevantInfo() {
        // given
        Instant now = Instant.parse("2027-01-11T10:00:00Z");

        // when
        schedule(now, STANDARD_SEND_TIME, "Standard");

        // then
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .startsWith("Created hearing notice task " + HMC_HEARING_ID)
            .contains(HMC_HEARING_ID, "request version 2", String.valueOf(CASE_REFERENCE), "Standard",
                      "2027-01-11T15:00:00Z"));
    }

    @Test
    void shouldGiveAWaitingTaskForTheSameRequestVersionTheLatestListing() {
        // given
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(schedulerClient.scheduleIfNotExists(any(SchedulableInstance.class))).thenReturn(false);
        givenWaitingTask(taskData("Standard", FIRST_LISTING));
        HmcHearingNoticeTaskData relisted = taskData("Standard", RELISTING);

        // when
        scheduler(Instant.parse("2027-01-11T10:00:00Z"), STANDARD_SEND_TIME).schedule(relisted);

        // then
        ArgumentCaptor<SchedulableInstance> captor = ArgumentCaptor.forClass(SchedulableInstance.class);
        verify(schedulerClient).reschedule(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(HMC_HEARING_ID);
        assertThat(captor.getValue().getTaskInstance().getData()).isEqualTo(relisted);
        assertThat(captor.getValue().getNextExecutionTime(Instant.parse("2027-01-11T10:00:00Z")))
            .isEqualTo(Instant.parse("2027-01-11T15:00:00Z"));
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .startsWith("Updated hearing notice task " + HMC_HEARING_ID)
            .contains("request version 2", String.valueOf(CASE_REFERENCE), "latest listing", "Standard",
                      "2027-01-11T15:00:00Z"));
        assertThat(logMessages()).noneMatch(message -> message.startsWith("Created hearing notice task"));
    }

    @Test
    void shouldLeaveAWaitingTaskAloneForARepeatedMessageAboutTheSameListing() {
        // given
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(schedulerClient.scheduleIfNotExists(any(SchedulableInstance.class))).thenReturn(false);
        givenWaitingTask(taskData("Standard", FIRST_LISTING));

        // when
        scheduler(Instant.parse("2027-01-11T10:00:00Z"), STANDARD_SEND_TIME)
            .schedule(taskData("Standard", FIRST_LISTING));

        // then
        verify(schedulerClient, never()).reschedule(any(SchedulableInstance.class));
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .startsWith("Hearing notice task " + HMC_HEARING_ID)
            .contains(String.valueOf(CASE_REFERENCE), "already has this or a later listing"));
    }

    @Test
    void shouldGiveAWaitingTaskAnAmendedRequestAsTheFirstNotice() {
        // given
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(schedulerClient.scheduleIfNotExists(any(SchedulableInstance.class))).thenReturn(false);
        givenWaitingTask(taskData("Standard", FIRST_LISTING));
        HmcHearingNoticeTaskData amended = taskData("Urgent", FIRST_LISTING.minusDays(1), 3);

        // when
        scheduler(Instant.parse("2027-01-11T10:00:00Z"), STANDARD_SEND_TIME).schedule(amended);

        // then
        ArgumentCaptor<SchedulableInstance> captor = ArgumentCaptor.forClass(SchedulableInstance.class);
        verify(schedulerClient).reschedule(captor.capture());
        assertThat(captor.getValue().getTaskInstance().getData()).isEqualTo(amended);
        assertThat(captor.getValue().getNextExecutionTime(Instant.parse("2027-01-11T10:00:00Z")))
            .isEqualTo(Instant.parse("2027-01-11T10:00:00Z"));
    }

    @Test
    void shouldLeaveAWaitingTaskAloneForAMessageOlderThanItsListing() {
        // given
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(schedulerClient.scheduleIfNotExists(any(SchedulableInstance.class))).thenReturn(false);
        givenWaitingTask(taskData("Standard", RELISTING));
        HmcHearingNoticeScheduler underTest = scheduler(Instant.parse("2027-01-11T10:00:00Z"), STANDARD_SEND_TIME);

        // when
        underTest.schedule(taskData("Urgent", FIRST_LISTING));
        underTest.schedule(taskData("Urgent", RELISTING.plusDays(1), 1));

        // then
        verify(schedulerClient, never()).reschedule(any(SchedulableInstance.class));
    }

    @Test
    void shouldUpdateAWaitingTaskScheduledBeforeTheListingTimeWasStored() {
        // given
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(schedulerClient.scheduleIfNotExists(any(SchedulableInstance.class))).thenReturn(false);
        givenWaitingTask(taskData("Standard", null));

        // when
        scheduler(Instant.parse("2027-01-11T10:00:00Z"), STANDARD_SEND_TIME)
            .schedule(taskData("Standard", FIRST_LISTING));

        // then
        verify(schedulerClient).reschedule(any(SchedulableInstance.class));
    }

    @Test
    void shouldNotUpdateANewlyCreatedTask() {
        // when
        schedule(Instant.parse("2027-01-11T10:00:00Z"), STANDARD_SEND_TIME, "Urgent");

        // then
        verify(schedulerClient, never()).reschedule(any(SchedulableInstance.class));
    }

    @Test
    void shouldLetTheMessageBeDeliveredAgainWhenTheWaitingTaskIsRunning() {
        // given
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(schedulerClient.scheduleIfNotExists(any(SchedulableInstance.class))).thenReturn(false);
        when(schedulerClient.reschedule(any(SchedulableInstance.class)))
            .thenThrow(new TaskInstanceCurrentlyExecutingException("hmc-hearing-notice-task", HMC_HEARING_ID));
        givenWaitingTask(taskData("Urgent", FIRST_LISTING));
        HmcHearingNoticeScheduler underTest = scheduler(Instant.parse("2027-01-11T10:00:00Z"), STANDARD_SEND_TIME);
        HmcHearingNoticeTaskData relisted = taskData("Urgent", RELISTING);

        // when / then
        assertThatThrownBy(() -> underTest.schedule(relisted))
            .isInstanceOf(TaskInstanceCurrentlyExecutingException.class);
    }

    @Test
    void shouldNotScheduleWhenHmcIntegrationIsOff() {
        // given
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(false);

        // when
        scheduler(Instant.parse("2027-01-11T10:00:00Z"), STANDARD_SEND_TIME).schedule(taskData("Urgent"));

        // then
        verifyNoInteractions(schedulerClient);
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .startsWith("HMC integration is off")
            .contains(HMC_HEARING_ID, String.valueOf(CASE_REFERENCE)));
    }

    private SchedulableInstance schedule(Instant now, String standardSendTime, String priority) {
        return schedule(now, standardSendTime, taskData(priority));
    }

    private SchedulableInstance schedule(Instant now, String standardSendTime, HmcHearingNoticeTaskData data) {
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(schedulerClient.scheduleIfNotExists(any(SchedulableInstance.class))).thenReturn(true);

        scheduler(now, standardSendTime).schedule(data);

        ArgumentCaptor<SchedulableInstance> captor = ArgumentCaptor.forClass(SchedulableInstance.class);
        verify(schedulerClient).scheduleIfNotExists(captor.capture());
        return captor.getValue();
    }

    private HmcHearingNoticeScheduler scheduler(Instant now, String standardSendTime) {
        return new HmcHearingNoticeScheduler(schedulerClient, OBJECT_MAPPER, featureToggleService,
                                             Clock.fixed(now, UK_ZONE_ID), standardSendTime);
    }

    // The scheduler client knows no tasks, so it hands back the waiting task's data still serialized.
    private void givenWaitingTask(HmcHearingNoticeTaskData waiting) {
        ScheduledExecution<Object> execution = mock(ScheduledExecution.class);
        when(execution.getRawData()).thenReturn(new JacksonSerializer(OBJECT_MAPPER).serialize(waiting));
        TaskInstanceId id = TaskInstanceId.of("hmc-hearing-notice-task", HMC_HEARING_ID);
        when(schedulerClient.getScheduledExecution(id)).thenReturn(Optional.of(execution));
    }

    private List<String> logMessages() {
        return logAppender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private static HmcHearingNoticeTaskData taskData(String priority) {
        return taskData(priority, FIRST_LISTING);
    }

    private static HmcHearingNoticeTaskData taskData(String priority, LocalDateTime receivedDateTime) {
        return taskData(priority, receivedDateTime, 2);
    }

    private static HmcHearingNoticeTaskData taskData(String priority, LocalDateTime receivedDateTime,
                                                     int requestVersion) {
        return HmcHearingNoticeTaskData.builder()
            .caseReference(CASE_REFERENCE)
            .hmcHearingId(HMC_HEARING_ID)
            .requestVersion(requestVersion)
            .receivedDateTime(receivedDateTime)
            .hearingPriority(priority)
            .hearingChannelKeys(List.of())
            .build();
    }
}
