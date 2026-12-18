package uk.gov.hmcts.reform.pcs.hearings.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.ScheduledExecution;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.serializer.JacksonSerializer;
import com.github.kagkarlsson.scheduler.task.CompletionHandler;
import com.github.kagkarlsson.scheduler.task.Execution;
import com.github.kagkarlsson.scheduler.task.ExecutionContext;
import com.github.kagkarlsson.scheduler.task.TaskInstance;
import com.github.kagkarlsson.scheduler.task.helper.CustomTask;
import com.launchdarkly.sdk.server.integrations.TestData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingNoticeService;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static uk.gov.hmcts.reform.pcs.ccd.task.HmcHearingNoticeTaskComponent.HMC_HEARING_NOTICE_TASK_DESCRIPTOR;
import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

/**
 * A hearing that HMC has listed gets a notice task in db-scheduler's table, with the hearing's notice data, at the
 * time its priority calls for. The integration tests run no scheduler, so a test runs the task itself.
 */
@PcsCcdEventTest
@DisplayName("HMC hearing notice task")
class HmcHearingNoticeSchedulerIT extends AbstractPostgresContainerIT {

    private static final String TASK_NAME = HMC_HEARING_NOTICE_TASK_DESCRIPTOR.getTaskName();
    private static final LocalTime STANDARD_SEND_TIME = LocalTime.of(15, 0);
    private static final LocalDateTime FIRST_LISTING = LocalDateTime.of(2026, 12, 18, 9, 0);

    @Autowired
    private HmcHearingNoticeScheduler scheduler;
    @Autowired
    private SchedulerClient schedulerClient;
    @Autowired
    private CustomTask<HmcHearingNoticeTaskData> hmcHearingNoticeTask;
    @Autowired
    private TestData flags;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper objectMapper;
    // The notice itself is covered by its own tests: here the task only has to call it
    @MockitoBean
    private HearingNoticeService hearingNoticeService;

    @BeforeEach
    void setUp() {
        deleteTasks();
        setHmcIntegration(true);
    }

    @AfterEach
    void tearDown() {
        setHmcIntegration(false);
        deleteTasks();
    }

    @Test
    @DisplayName("a standard hearing's task runs at the next 15:00 UK time")
    void standardHearingRunsAtTheNextSendTime() {
        Instant before = Instant.now();

        scheduler.schedule(hearing("2000000001", 1, "Standard"));

        Instant runsAt = onlyTask().getExecutionTime();
        assertThat(runsAt.atZone(UK_ZONE_ID).toLocalTime()).isEqualTo(STANDARD_SEND_TIME);
        assertThat(runsAt).isAfterOrEqualTo(before.minusSeconds(1));
        // A day is 25 hours long when the clocks go back
        assertThat(runsAt).isBefore(before.plus(Duration.ofHours(25)));
    }

    @Test
    @DisplayName("an urgent hearing's task runs straight away")
    void urgentHearingRunsNow() {
        Instant before = Instant.now();

        scheduler.schedule(hearing("2000000002", 1, "Urgent"));

        assertThat(onlyTask().getExecutionTime()).isBetween(before.minusSeconds(1), Instant.now().plusSeconds(1));
    }

    @Test
    @DisplayName("the task keeps the hearing's notice data")
    void taskKeepsTheNoticeData() {
        HmcHearingNoticeTaskData hearing = hearing("2000000003", 2, "Standard");

        scheduler.schedule(hearing);

        ScheduledExecution<HmcHearingNoticeTaskData> task = onlyTask();
        assertThat(task.getTaskInstance().getId()).isEqualTo("2000000003");
        assertThat(dataOf(task)).isEqualTo(hearing);
    }

    @Test
    @DisplayName("a hearing gets one task, however often it is scheduled")
    void sameHearingIsScheduledOnce() {
        scheduler.schedule(hearing("2000000004", 1, "Standard"));
        scheduler.schedule(hearing("2000000004", 1, "Standard"));

        assertThat(tasks()).extracting(task -> task.getTaskInstance().getId()).containsExactly("2000000004");
    }

    @Test
    @DisplayName("a repeated message about the same listing leaves the waiting task as it is")
    void sameListingLeavesTheWaitingTask() {
        scheduler.schedule(hearing("2000000008", 1, "Standard"));
        Instant runsAt = onlyTask().getExecutionTime();

        scheduler.schedule(hearing("2000000008", 1, "Urgent"));

        ScheduledExecution<HmcHearingNoticeTaskData> task = onlyTask();
        assertThat(task.getExecutionTime()).isEqualTo(runsAt);
        assertThat(dataOf(task).getHearingPriority()).isEqualTo("Standard");
    }

    @Test
    @DisplayName("a hearing relisted on the same request version updates its waiting task")
    void sameVersionRelistedUpdatesTheWaitingTask() {
        scheduler.schedule(hearing("2000000007", 1, "Standard"));
        HmcHearingNoticeTaskData relisted = HmcHearingNoticeTaskData.builder()
            .caseReference(1234567890123456L)
            .hmcHearingId("2000000007")
            .requestVersion(1)
            .receivedDateTime(FIRST_LISTING.plusHours(2))
            .hearingDays(List.of(
                new HmcHearingNoticeTaskData.HearingDay(LocalDateTime.of(2027, 2, 1, 14, 0), 90, "231596")))
            .hearingTypeKey("AAA3-FPH")
            .hearingChannelKeys(List.of("INTER"))
            .hearingPriority("Urgent")
            .build();

        Instant before = Instant.now();
        scheduler.schedule(relisted);

        ScheduledExecution<HmcHearingNoticeTaskData> task = onlyTask();
        assertThat(task.getExecutionTime()).isBetween(before.minusSeconds(1), Instant.now().plusSeconds(1));
        assertThat(task.getTaskInstance().getId()).isEqualTo("2000000007");
        assertThat(dataOf(task)).isEqualTo(relisted);
    }

    @Test
    @DisplayName("an amended request updates the hearing's waiting task, and an older one does not")
    void newVersionUpdatesTheWaitingTask() {
        scheduler.schedule(hearing("2000000005", 1, "Standard"));
        scheduler.schedule(hearing("2000000005", 2, "Standard"));
        scheduler.schedule(hearing("2000000005", 1, "Urgent"));

        ScheduledExecution<HmcHearingNoticeTaskData> task = onlyTask();
        assertThat(task.getTaskInstance().getId()).isEqualTo("2000000005");
        assertThat(dataOf(task)).isEqualTo(hearing("2000000005", 2, "Standard"));
    }

    @Test
    @DisplayName("no task is scheduled while HMC integration is off")
    void noTaskWhileHmcIntegrationIsOff() {
        setHmcIntegration(false);

        scheduler.schedule(hearing("2000000006", 1, "Urgent"));

        assertThat(tasks()).isEmpty();
    }

    @Test
    @DisplayName("the scheduled task runs and is removed")
    void scheduledTaskRunsAndIsRemoved() {
        scheduler.schedule(hearing("2000000007", 1, "Urgent"));
        ScheduledExecution<HmcHearingNoticeTaskData> task = onlyTask();

        TaskInstance<HmcHearingNoticeTaskData> instance =
            new TaskInstance<>(TASK_NAME, task.getTaskInstance().getId(), dataOf(task));
        ExecutionContext context = mock(ExecutionContext.class);
        when(context.getExecution()).thenReturn(new Execution(Instant.now(), instance));

        CompletionHandler<HmcHearingNoticeTaskData> completion = hmcHearingNoticeTask.execute(instance, context);

        assertThat(completion).isInstanceOf(CompletionHandler.OnCompleteRemove.class);
        verify(hearingNoticeService).generateAndAttach(dataOf(task));
    }

    private static HmcHearingNoticeTaskData hearing(String hmcHearingId, int requestVersion,
                                                    String priority) {
        return HmcHearingNoticeTaskData.builder()
            .caseReference(1234567890123456L)
            .hmcHearingId(hmcHearingId)
            .requestVersion(requestVersion)
            .receivedDateTime(FIRST_LISTING)
            .hearingDays(List.of(
                new HmcHearingNoticeTaskData.HearingDay(LocalDateTime.of(2027, 1, 11, 10, 0), 60, "231596"),
                new HmcHearingNoticeTaskData.HearingDay(LocalDateTime.of(2027, 1, 12, 10, 0), 60, "231596")))
            .hearingTypeKey("AAA3-FPH")
            .hearingChannelKeys(List.of("INTER", "VID"))
            .hearingPriority(priority)
            .build();
    }

    private List<ScheduledExecution<HmcHearingNoticeTaskData>> tasks() {
        return schedulerClient.getScheduledExecutionsForTask(TASK_NAME, HmcHearingNoticeTaskData.class);
    }

    private ScheduledExecution<HmcHearingNoticeTaskData> onlyTask() {
        List<ScheduledExecution<HmcHearingNoticeTaskData>> tasks = tasks();
        assertThat(tasks).hasSize(1);
        return tasks.getFirst();
    }

    // The client knows no tasks, so it hands back the data still serialized
    private HmcHearingNoticeTaskData dataOf(ScheduledExecution<HmcHearingNoticeTaskData> task) {
        return new JacksonSerializer(objectMapper).deserialize(HmcHearingNoticeTaskData.class, task.getRawData());
    }

    private void deleteTasks() {
        jdbc.update("DELETE FROM scheduled_tasks WHERE task_name = ?", TASK_NAME);
    }

    private void setHmcIntegration(boolean on) {
        flags.update(flags.flag(FeatureFlag.HMC_INTEGRATION.key()).variationForAll(on));
    }
}
