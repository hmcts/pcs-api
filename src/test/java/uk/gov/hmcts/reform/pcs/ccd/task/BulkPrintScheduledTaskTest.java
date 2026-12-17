package uk.gov.hmcts.reform.pcs.ccd.task;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.schedule.Schedule;
import com.github.kagkarlsson.scheduler.task.schedule.Schedules;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityType;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.ClaimPackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.DefencePackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.GenAppPackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HearingNoticePackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HmcHearingNoticePackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.OrderPackSender;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BulkPrintScheduledTaskTest {

    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private ClaimActivityLogRepository claimActivityLogRepository;
    @Mock
    private ClaimPackSender claimPackSender;
    @Mock
    private DefencePackSender defencePackSender;
    @Mock
    private GenAppPackSender genAppPackSender;

    @Mock
    private HearingNoticePackSender hearingNoticePackSender;
    @Mock
    private HmcHearingNoticePackSender hmcHearingNoticePackSender;
    @Mock
    private OrderPackSender orderPackSender;

    private Logger taskLogger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        taskLogger = (Logger) LoggerFactory.getLogger(BulkPrintScheduledTask.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        taskLogger.addAppender(logAppender);
    }

    @AfterEach
    void tearDown() {
        taskLogger.detachAppender(logAppender);
    }

    private static final String DEFAULT_SCHEDULE = "DAILY|15:00|Europe/London";

    @Test
    @DisplayName("Builds the task with the daily default schedule")
    void shouldBuildTaskWithDailyDefaultSchedule() {
        assertThat(component(DEFAULT_SCHEDULE, null).bulkPrintTask()).isNotNull();
    }

    @Test
    @DisplayName("Default schedule runs at 3pm UK time in both GMT and BST")
    void shouldRunDefaultScheduleAtThreePmUkTimeAcrossClockChanges() {
        Schedule schedule = Schedules.parseSchedule(DEFAULT_SCHEDULE);

        assertThat(schedule.getInitialExecutionTime(Instant.parse("2026-01-15T09:00:00Z")))
            .isEqualTo(Instant.parse("2026-01-15T15:00:00Z"));
        assertThat(schedule.getInitialExecutionTime(Instant.parse("2026-07-15T09:00:00Z")))
            .isEqualTo(Instant.parse("2026-07-15T14:00:00Z"));
    }

    @Test
    @DisplayName("Parses fixed-delay environment schedules")
    void shouldParseFixedDelayEnvironmentSchedules() {
        assertThatCode(() -> component("FIXED_DELAY|60s", null).bulkPrintTask()).doesNotThrowAnyException();
        assertThatCode(() -> component("FIXED_DELAY|600s", null).bulkPrintTask()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Dispatches both senders per case from the full backlog when no lookback")
    void shouldDispatchBothSendersPerCaseWhenNoLookback() {
        UUID caseA = UUID.randomUUID();
        UUID caseB = UUID.randomUUID();
        when(claimActivityLogRepository.findCaseIdsByActivityTypeAndStatus(
            ClaimActivityType.DOCUMENTS_CREATED, ClaimActivityStatus.SUCCESS)).thenReturn(List.of(caseA, caseB));

        runSweep(null);

        verify(claimActivityLogRepository, never())
            .findCaseIdsByActivityTypeAndStatusCreatedAfter(any(), any(), any());
        verify(claimPackSender).sendClaimPacks(caseA);
        verify(defencePackSender).sendDefencePacks(caseA);
        verify(genAppPackSender).sendGenAppPacks(caseA);
        verify(claimPackSender).sendClaimPacks(caseB);
        verify(defencePackSender).sendDefencePacks(caseB);
        verify(genAppPackSender).sendGenAppPacks(caseB);
    }

    @Test
    @DisplayName("Applies the lookback cutoff when configured")
    void shouldApplyLookbackCutoffWhenConfigured() {
        UUID caseId = UUID.randomUUID();
        when(claimActivityLogRepository.findCaseIdsByActivityTypeAndStatusCreatedAfter(
            eq(ClaimActivityType.DOCUMENTS_CREATED), eq(ClaimActivityStatus.SUCCESS), any(LocalDateTime.class)))
            .thenReturn(List.of(caseId));

        runSweep(24);

        verify(claimActivityLogRepository).findCaseIdsByActivityTypeAndStatusCreatedAfter(
            eq(ClaimActivityType.DOCUMENTS_CREATED), eq(ClaimActivityStatus.SUCCESS), any(LocalDateTime.class));
        verify(claimActivityLogRepository, never()).findCaseIdsByActivityTypeAndStatus(any(), any());
        verify(claimPackSender).sendClaimPacks(caseId);
        verify(defencePackSender).sendDefencePacks(caseId);
        verify(genAppPackSender).sendGenAppPacks(caseId);
    }

    @Test
    @DisplayName("A claim-pack failure isolates to that phase; defence and other cases still run")
    void shouldIsolateFailingPhaseAndContinue() {
        UUID failingCase = UUID.randomUUID();
        UUID healthyCase = UUID.randomUUID();
        when(claimActivityLogRepository.findCaseIdsByActivityTypeAndStatus(
            ClaimActivityType.DOCUMENTS_CREATED, ClaimActivityStatus.SUCCESS))
            .thenReturn(List.of(failingCase, healthyCase));
        doThrow(new RuntimeException("boom")).when(claimPackSender).sendClaimPacks(failingCase);

        assertThatCode(() -> runSweep(null)).doesNotThrowAnyException();

        verify(defencePackSender).sendDefencePacks(failingCase);
        verify(genAppPackSender).sendGenAppPacks(failingCase);
        verify(claimPackSender).sendClaimPacks(healthyCase);
        verify(defencePackSender).sendDefencePacks(healthyCase);
        verify(genAppPackSender).sendGenAppPacks(healthyCase);
    }

    @Test
    @DisplayName("A gen-app pack failure isolates to that phase; claim and defence still run")
    void shouldIsolateFailingGenAppPhaseAndContinue() {
        UUID failingCase = UUID.randomUUID();
        when(claimActivityLogRepository.findCaseIdsByActivityTypeAndStatus(
            ClaimActivityType.DOCUMENTS_CREATED, ClaimActivityStatus.SUCCESS)).thenReturn(List.of(failingCase));
        doThrow(new RuntimeException("boom")).when(genAppPackSender).sendGenAppPacks(failingCase);

        assertThatCode(() -> runSweep(null)).doesNotThrowAnyException();

        verify(claimPackSender).sendClaimPacks(failingCase);
        verify(defencePackSender).sendDefencePacks(failingCase);
        verify(genAppPackSender).sendGenAppPacks(failingCase);
    }

    @Test
    void shouldPostHearingNotices() {
        UUID caseId = UUID.randomUUID();
        when(claimActivityLogRepository.findCaseIdsByActivityTypeAndStatus(
            ClaimActivityType.DOCUMENTS_CREATED, ClaimActivityStatus.SUCCESS)).thenReturn(List.of(caseId));

        runSweep(null);

        verify(hearingNoticePackSender).sendHearingNoticePacks(caseId);
    }

    @Test
    void shouldPostHmcHearingNoticesOnlyWhenHmcIntegrationIsEnabled() {
        UUID caseId = UUID.randomUUID();
        when(claimActivityLogRepository.findCaseIdsByActivityTypeAndStatus(
            ClaimActivityType.DOCUMENTS_CREATED, ClaimActivityStatus.SUCCESS)).thenReturn(List.of(caseId));

        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(false);
        runSweep(null);
        verify(hmcHearingNoticePackSender, never()).sendHmcHearingNoticePacks(any(UUID.class));

        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        runSweep(null);
        verify(hmcHearingNoticePackSender).sendHmcHearingNoticePacks(caseId);
    }

    @Test
    void shouldLogOncePerSweepThatHmcHearingNoticesAreNotSentWhenHmcIntegrationIsOff() {
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(false);
        when(claimActivityLogRepository.findCaseIdsByActivityTypeAndStatus(
            ClaimActivityType.DOCUMENTS_CREATED, ClaimActivityStatus.SUCCESS))
            .thenReturn(List.of(UUID.randomUUID(), UUID.randomUUID()));

        runSweep(null);

        assertThat(logMessages())
            .filteredOn(message -> message.equals("HMC hearing notice packs not sent: HMC integration is off"))
            .hasSize(1);
    }

    @Test
    void shouldNotLogThatHmcHearingNoticesAreNotSentWhenHmcIntegrationIsOn() {
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(claimActivityLogRepository.findCaseIdsByActivityTypeAndStatus(
            ClaimActivityType.DOCUMENTS_CREATED, ClaimActivityStatus.SUCCESS)).thenReturn(List.of(UUID.randomUUID()));

        runSweep(null);

        assertThat(logMessages()).noneMatch(message -> message.startsWith("HMC hearing notice packs not sent"));
    }

    @Test
    void shouldIsolateFailingHmcHearingNoticePhaseAndContinue() {
        UUID failingCase = UUID.randomUUID();
        UUID healthyCase = UUID.randomUUID();
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(claimActivityLogRepository.findCaseIdsByActivityTypeAndStatus(
            ClaimActivityType.DOCUMENTS_CREATED, ClaimActivityStatus.SUCCESS))
            .thenReturn(List.of(failingCase, healthyCase));
        doThrow(new RuntimeException("boom")).when(hmcHearingNoticePackSender).sendHmcHearingNoticePacks(failingCase);

        assertThatCode(() -> runSweep(null)).doesNotThrowAnyException();

        verify(orderPackSender).sendOrderPacks(failingCase);
        verify(hmcHearingNoticePackSender).sendHmcHearingNoticePacks(healthyCase);
    }

    @Test
    void shouldPostIssuedOrders() {
        UUID caseId = UUID.randomUUID();
        when(claimActivityLogRepository.findCaseIdsByActivityTypeAndStatus(
            ClaimActivityType.DOCUMENTS_CREATED, ClaimActivityStatus.SUCCESS)).thenReturn(List.of(caseId));

        runSweep(null);

        verify(orderPackSender).sendOrderPacks(caseId);
    }

    @Test
    void shouldIsolateFailingHearingNoticePhaseAndContinue() {
        UUID failingCase = UUID.randomUUID();
        UUID healthyCase = UUID.randomUUID();
        when(claimActivityLogRepository.findCaseIdsByActivityTypeAndStatus(
            ClaimActivityType.DOCUMENTS_CREATED, ClaimActivityStatus.SUCCESS))
            .thenReturn(List.of(failingCase, healthyCase));
        doThrow(new RuntimeException("boom")).when(hearingNoticePackSender).sendHearingNoticePacks(failingCase);

        assertThatCode(() -> runSweep(null)).doesNotThrowAnyException();

        verify(hearingNoticePackSender).sendHearingNoticePacks(healthyCase);
        verify(claimPackSender).sendClaimPacks(healthyCase);
    }

    private List<String> logMessages() {
        return logAppender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private void runSweep(Integer lookbackHours) {
        RecurringTask<Void> task = component("DAILY|02:00", lookbackHours).bulkPrintTask();
        task.execute(null, null);
    }

    private BulkPrintScheduledTask component(String schedule, Integer lookbackHours) {
        return new BulkPrintScheduledTask(
            featureToggleService, claimActivityLogRepository, claimPackSender, defencePackSender, genAppPackSender,
            hearingNoticePackSender, hmcHearingNoticePackSender, orderPackSender, schedule, lookbackHours);
    }
}
