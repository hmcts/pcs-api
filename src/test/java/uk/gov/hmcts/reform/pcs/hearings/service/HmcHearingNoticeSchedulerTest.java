package uk.gov.hmcts.reform.pcs.hearings.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.SchedulableInstance;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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

    @Test
    void shouldScheduleStandardHearingForThreePmTodayWhenItIsEarlier() {
        // given
        Instant now = Instant.parse("2027-01-11T14:59:00Z");

        // when
        SchedulableInstance scheduled = schedule(now, STANDARD_SEND_TIME, "Standard");

        // then
        assertThat(scheduled.getNextExecutionTime(now)).isEqualTo(Instant.parse("2027-01-11T15:00:00Z"));
    }

    @Test
    void shouldScheduleStandardHearingForThreePmTodayWhenItIsExactlyThreePm() {
        // given
        Instant now = Instant.parse("2027-01-11T15:00:00Z");

        // when
        SchedulableInstance scheduled = schedule(now, STANDARD_SEND_TIME, "Standard");

        // then
        assertThat(scheduled.getNextExecutionTime(now)).isEqualTo(now);
    }

    @Test
    void shouldScheduleStandardHearingForThreePmTomorrowWhenThreePmHasPassed() {
        // given
        Instant now = Instant.parse("2027-01-11T15:01:00Z");

        // when
        SchedulableInstance scheduled = schedule(now, STANDARD_SEND_TIME, "Standard");

        // then
        assertThat(scheduled.getNextExecutionTime(now)).isEqualTo(Instant.parse("2027-01-12T15:00:00Z"));
    }

    @Test
    void shouldScheduleStandardHearingForThreePmUkTimeInSummer() {
        // given
        Instant now = Instant.parse("2027-07-12T14:30:00Z");

        // when
        SchedulableInstance scheduled = schedule(now, STANDARD_SEND_TIME, "Standard");

        // then
        assertThat(scheduled.getNextExecutionTime(now)).isEqualTo(Instant.parse("2027-07-13T14:00:00Z"));
    }

    @Test
    void shouldKeepThreePmUkTimeWhenClocksGoForwardOvernight() {
        // given
        Instant now = Instant.parse("2027-03-27T16:00:00Z");

        // when
        SchedulableInstance scheduled = schedule(now, STANDARD_SEND_TIME, "Standard");

        // then
        assertThat(scheduled.getNextExecutionTime(now)).isEqualTo(Instant.parse("2027-03-28T14:00:00Z"));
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
    void shouldScheduleOneTaskPerPlannedHearingVersionCarryingTheTaskData() {
        // given
        Instant now = Instant.parse("2027-01-11T10:00:00Z");
        HmcHearingNoticeTaskData data = taskData("Urgent");

        // when
        SchedulableInstance scheduled = schedule(now, STANDARD_SEND_TIME, data);

        // then
        assertThat(scheduled.getTaskName()).isEqualTo("hmc-hearing-notice-task");
        assertThat(scheduled.getId()).isEqualTo(HMC_HEARING_ID + "-p2");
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
            .startsWith("Created hearing notice task " + HMC_HEARING_ID + "-p2")
            .contains(HMC_HEARING_ID, "planned version 2", String.valueOf(CASE_REFERENCE), "Standard",
                      "2027-01-11T15:00:00Z"));
    }

    @Test
    void shouldLogWhenTaskAlreadyExists() {
        // given
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(schedulerClient.scheduleIfNotExists(any(SchedulableInstance.class))).thenReturn(false);

        // when
        scheduler(Instant.parse("2027-01-11T10:00:00Z"), STANDARD_SEND_TIME).schedule(taskData("Urgent"));

        // then
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .contains(HMC_HEARING_ID + "-p2", "already exists"));
        assertThat(logMessages()).noneMatch(message -> message.startsWith("Created hearing notice task"));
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
        return new HmcHearingNoticeScheduler(schedulerClient, featureToggleService, Clock.fixed(now, UK_ZONE_ID),
                                             standardSendTime);
    }

    private List<String> logMessages() {
        return logAppender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private static HmcHearingNoticeTaskData taskData(String priority) {
        return HmcHearingNoticeTaskData.builder()
            .caseReference(CASE_REFERENCE)
            .hmcHearingId(HMC_HEARING_ID)
            .requestVersion(1)
            .plannedHearingVersion(2)
            .hearingPriority(priority)
            .hearingChannelKeys(List.of())
            .build();
    }
}
