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
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.GenerationDetails;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData.HearingDay;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HearingNoticePackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimActivityLogService;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingNoticeService;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.MissingHearingDataException;
import uk.gov.hmcts.reform.pcs.ccd.task.HmcHearingNoticeTaskComponent.MissingHearingNoticeDataException;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDaySchedule;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDetails;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingListingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.RequestDetails;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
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
    private static final String CASE_REF = String.valueOf(CASE_REFERENCE);
    private static final String HMC_HEARING_ID = "2000000123";
    private static final String TASK_ID = HMC_HEARING_ID;
    private static final int MAX_RETRIES = 24;
    private static final LocalDateTime START = LocalDateTime.of(2027, 1, 11, 10, 0);

    @Mock
    private HmcHearingService hmcHearingService;
    @Mock
    private HearingNoticeService hearingNoticeService;
    @Mock
    private ClaimActivityLogService claimActivityLogService;
    @Mock
    private HearingNoticePackSender hearingNoticePackSender;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private ExecutionContext executionContext;
    @Mock
    private ExecutionOperations<HmcHearingNoticeTaskData> executionOperations;

    private HmcHearingNoticeTaskComponent component;
    private Logger componentLogger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        component = new HmcHearingNoticeTaskComponent(hmcHearingService, hearingNoticeService, hearingNoticePackSender,
                                                      claimActivityLogService, featureToggleService, MAX_RETRIES,
                                                      Duration.ofHours(1));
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
    void shouldUseTheStoredDataOnTheFirstRunWithoutCallingHmc() {
        // given
        TaskInstance<HmcHearingNoticeTaskData> instance = instance(completeTaskData());
        givenRun(instance, 0);

        // when
        CompletionHandler<HmcHearingNoticeTaskData> result = execute(instance);

        // then
        assertThat(result).isInstanceOf(CompletionHandler.OnCompleteRemove.class);
        verifyNoInteractions(hmcHearingService);
        verify(hearingNoticeService).generateAndAttach(instance.getData());
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .startsWith("Hearing notice task " + TASK_ID + " running")
            .contains(HMC_HEARING_ID, "request version 2", CASE_REF));
    }

    @Test
    void shouldFailOnTheFirstRunWhenTheStoredDataIsMissingMandatoryFields() {
        // given
        TaskInstance<HmcHearingNoticeTaskData> instance = instance(taskDataWithoutPriorityOrDays());
        givenRun(instance, 0);

        // when
        // then
        assertThatThrownBy(() -> execute(instance))
            .isInstanceOf(MissingHearingNoticeDataException.class)
            .hasMessage("Hearing " + HMC_HEARING_ID + " on case " + CASE_REF
                            + " is missing hearingDays, hearingPriority");
        verifyNoInteractions(hmcHearingService);
    }

    @Test
    void shouldGetTheHearingFromHmcOnARetryAndCompleteWhenTheDataHasArrived() {
        // given
        TaskInstance<HmcHearingNoticeTaskData> instance = instance(taskDataWithoutPriorityOrDays());
        givenRun(instance, 1);
        when(hmcHearingService.getHearing(CASE_REF, HMC_HEARING_ID))
            .thenReturn(hearing("LISTED", "FIXED", 2, "Standard"));

        // when
        CompletionHandler<HmcHearingNoticeTaskData> result = execute(instance);

        // then
        assertThat(result).isInstanceOf(CompletionHandler.OnCompleteRemove.class);
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .startsWith("Hearing notice task " + TASK_ID + " running"));
        verify(hearingNoticeService).generateAndAttach(any(HmcHearingNoticeTaskData.class));
    }

    @Test
    void shouldFailAgainOnARetryWhenHmcStillHasMandatoryDataMissing() {
        // given
        TaskInstance<HmcHearingNoticeTaskData> instance = instance(taskDataWithoutPriorityOrDays());
        givenRun(instance, 3);
        when(hmcHearingService.getHearing(CASE_REF, HMC_HEARING_ID))
            .thenReturn(hearing("LISTED", "FIXED", 2, null));

        // when
        // then
        assertThatThrownBy(() -> execute(instance))
            .isInstanceOf(MissingHearingNoticeDataException.class)
            .hasMessage("Hearing " + HMC_HEARING_ID + " on case " + CASE_REF + " is missing hearingPriority");
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
        "CANCELLED, FIXED",
        "UPDATE_SUBMITTED, FIXED",
        "LISTED, DRAFT",
        "LISTED, PROVISIONAL",
        "null, null"
    })
    void shouldRemoveTheTaskOnARetryWithoutANoticeWhenTheHearingIsNoLongerListedAndFixed(String status,
                                                                                          String listing) {
        // given
        TaskInstance<HmcHearingNoticeTaskData> instance = instance(completeTaskData());
        givenRun(instance, 1);
        when(hmcHearingService.getHearing(CASE_REF, HMC_HEARING_ID))
            .thenReturn(hearing(status, listing, 2, "Standard"));

        // when
        CompletionHandler<HmcHearingNoticeTaskData> result = execute(instance);

        // then
        assertThat(result).isInstanceOf(CompletionHandler.OnCompleteRemove.class);
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .startsWith("Hearing notice task " + TASK_ID + " removed without a notice")
            .contains(HMC_HEARING_ID, CASE_REF, String.valueOf(status), String.valueOf(listing)));
        verifyNoInteractions(hearingNoticeService);
    }

    @Test
    void shouldTakeTheNewerRequestVersionOnARetryAsTheFirstNotice() {
        // given
        TaskInstance<HmcHearingNoticeTaskData> instance = instance(completeTaskData());
        givenRun(instance, 1);
        when(hmcHearingService.getHearing(CASE_REF, HMC_HEARING_ID))
            .thenReturn(hearing("LISTED", "FIXED", 3, "Standard"));

        // when
        CompletionHandler<HmcHearingNoticeTaskData> result = execute(instance);

        // then
        assertThat(result).isInstanceOf(CompletionHandler.OnCompleteRemove.class);
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .startsWith("Hearing notice task " + TASK_ID + " running")
            .contains("request version 3"));
        verify(hearingNoticeService).generateAndAttach(
            argThat((HmcHearingNoticeTaskData data) -> data.getRequestVersion() == 3));
        assertThat(logMessages()).noneMatch(message -> message.contains("removed without a notice"));
    }

    @Test
    void shouldFailAgainOnARetryWhenHmcCannotBeReached() {
        // given
        TaskInstance<HmcHearingNoticeTaskData> instance = instance(completeTaskData());
        givenRun(instance, 1);
        when(hmcHearingService.getHearing(CASE_REF, HMC_HEARING_ID))
            .thenThrow(new IllegalStateException("HMC unavailable"));

        // when
        // then
        assertThatThrownBy(() -> execute(instance)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @Disabled("TEMP: the task does not post while the bulk print sweep is tested on preview")
    void shouldPostTheNoticesOnceTheyAreAttached() {
        // given
        TaskInstance<HmcHearingNoticeTaskData> instance = instance(completeTaskData());
        givenRun(instance, 0);

        // when
        execute(instance);

        // then
        InOrder order = inOrder(hearingNoticeService, hearingNoticePackSender);
        order.verify(hearingNoticeService).generateAndAttach(instance.getData());
        order.verify(hearingNoticePackSender).sendHmcHearingNoticePacks(CASE_REFERENCE);
    }

    @Test
    @Disabled("TEMP: the task does not post while the bulk print sweep is tested on preview")
    void shouldStillRemoveTheTaskWhenPostingFails() {
        // given
        TaskInstance<HmcHearingNoticeTaskData> instance = instance(completeTaskData());
        givenRun(instance, 0);
        doThrow(new IllegalStateException("send letter down")).when(hearingNoticePackSender)
            .sendHmcHearingNoticePacks(CASE_REFERENCE);

        // when
        CompletionHandler<HmcHearingNoticeTaskData> result = execute(instance);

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
        TaskInstance<HmcHearingNoticeTaskData> instance = instance(completeTaskData());
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(false);
        Instant done = Instant.parse("2026-12-07T10:00:00Z");
        ExecutionComplete complete = mock(ExecutionComplete.class);
        when(complete.getTimeDone()).thenReturn(done);
        ExecutionOperations<HmcHearingNoticeTaskData> operations = mock(ExecutionOperations.class);

        // when
        CompletionHandler<HmcHearingNoticeTaskData> result = execute(instance);
        result.complete(complete, operations);

        // then
        verifyNoInteractions(hmcHearingService, hearingNoticeService, claimActivityLogService);
        verify(operations).reschedule(complete, done.plus(Duration.ofHours(1)));
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .startsWith("HMC integration is off: hearing notice task " + TASK_ID)
            .contains(HMC_HEARING_ID, CASE_REF));
    }

    @Test
    void shouldRecordTheFirstFailureAsRetrying() {
        // given
        TaskInstance<HmcHearingNoticeTaskData> instance = instance(completeTaskData());
        givenRun(instance, 0);
        doThrow(missingVenue()).when(hearingNoticeService).generateAndAttach(instance.getData());

        // when
        // then
        assertThatThrownBy(() -> execute(instance)).isInstanceOf(MissingHearingDataException.class);
        ArgumentCaptor<GenerationDetails> details = ArgumentCaptor.forClass(GenerationDetails.class);
        verify(claimActivityLogService).logGenerationFailure(eq(CASE_REFERENCE), isNull(), details.capture());
        assertThat(details.getValue().documentType()).isEqualTo(DocumentType.NOTICE_OF_HEARING);
        assertThat(details.getValue().terminal()).isFalse();
        assertThat(details.getValue().errorDetail()).contains(HMC_HEARING_ID, "hearing venue");
    }

    @Test
    void shouldRethrowALaterFailureWithoutRecordingIt() {
        // given
        TaskInstance<HmcHearingNoticeTaskData> instance = instance(completeTaskData());
        givenRun(instance, 1);
        when(hmcHearingService.getHearing(CASE_REF, HMC_HEARING_ID))
            .thenReturn(hearing("LISTED", "FIXED", 2, "Standard"));
        doThrow(missingVenue()).when(hearingNoticeService).generateAndAttach(any(HmcHearingNoticeTaskData.class));

        // when
        // then
        assertThatThrownBy(() -> execute(instance)).isInstanceOf(MissingHearingDataException.class);
        verify(hearingNoticePackSender, never()).sendHmcHearingNoticePacks(CASE_REFERENCE);
        assertThat(logAppender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
        assertThat(logMessages()).anySatisfy(message -> assertThat(message)
            .startsWith("Hearing notice attempt 2 failed").contains("hearing venue"));
        verifyNoInteractions(claimActivityLogService);
    }

    @Test
    void shouldLogATechnicalErrorAndRecordItWhenTheTaskGivesUp() {
        // given
        TaskInstance<HmcHearingNoticeTaskData> instance = instance(completeTaskData());
        givenRun(instance, MAX_RETRIES);
        when(hmcHearingService.getHearing(CASE_REF, HMC_HEARING_ID))
            .thenReturn(hearing("LISTED", "FIXED", 2, "Standard"));
        doThrow(missingVenue()).when(hearingNoticeService).generateAndAttach(any(HmcHearingNoticeTaskData.class));

        // when
        // then
        assertThatThrownBy(() -> execute(instance)).isInstanceOf(MissingHearingDataException.class);
        ILoggingEvent error = logAppender.list.stream()
            .filter(event -> event.getLevel() == Level.ERROR).findFirst().orElseThrow();
        assertThat(error.getFormattedMessage())
            .startsWith("Technical error")
            .contains("permanently failed", HMC_HEARING_ID, CASE_REF);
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
        TaskInstance<HmcHearingNoticeTaskData> instance = instance(completeTaskData());
        givenRun(instance, 0);
        doThrow(missingVenue()).when(hearingNoticeService).generateAndAttach(instance.getData());
        doThrow(new IllegalStateException("db down")).when(claimActivityLogService)
            .logGenerationFailure(eq(CASE_REFERENCE), isNull(), any());

        // when
        // then
        assertThatThrownBy(() -> execute(instance)).isInstanceOf(MissingHearingDataException.class);
    }

    @Test
    void shouldRetryAFailedTaskAfterTheFixedDelay() {
        // given
        Execution execution = execution(instance(completeTaskData()), 5);
        Instant failedAt = Instant.parse("2027-01-11T10:00:00Z");
        ExecutionComplete failure = ExecutionComplete.failure(execution, failedAt, failedAt,
                                                              new IllegalStateException("missing"));

        // when
        component.hmcHearingNoticeTask().getFailureHandler().onFailure(failure, executionOperations);

        // then
        verify(executionOperations).reschedule(failure, failedAt.plus(Duration.ofHours(1)));
    }

    @Test
    void shouldRemoveTheTaskAndLogAnErrorWhenRetriesRunOut() {
        // given
        Execution execution = execution(instance(completeTaskData()), 24);
        Instant failedAt = Instant.parse("2027-01-12T10:00:00Z");
        ExecutionComplete failure = ExecutionComplete.failure(
            execution, failedAt, failedAt, new MissingHearingNoticeDataException("missing hearingPriority"));

        // when
        component.hmcHearingNoticeTask().getFailureHandler().onFailure(failure, executionOperations);

        // then
        verify(executionOperations).remove();
        assertThat(logAppender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.ERROR);
            assertThat(event.getFormattedMessage())
                .startsWith("Hearing notice task " + TASK_ID + " gave up after 25 failures")
                .contains(HMC_HEARING_ID, CASE_REF, "missing hearingPriority");
        });
    }

    @Test
    void shouldTagTheLogWithTheCaseAndHearingAndClearTheTagsAfterwards() {
        // given
        TaskInstance<HmcHearingNoticeTaskData> instance = instance(completeTaskData());
        givenRun(instance, 0);

        // when
        execute(instance);

        // then
        assertThat(logAppender.list.getFirst().getMDCPropertyMap())
            .containsEntry("caseReference", CASE_REF)
            .containsEntry("hmcHearingId", HMC_HEARING_ID)
            .containsEntry("taskName", "hmc-hearing-notice-task");
        assertThat(MDC.get("caseReference")).isNull();
        assertThat(MDC.get("hmcHearingId")).isNull();
        assertThat(MDC.get("taskName")).isNull();
    }

    private CompletionHandler<HmcHearingNoticeTaskData> execute(TaskInstance<HmcHearingNoticeTaskData> instance) {
        return component.hmcHearingNoticeTask().execute(instance, executionContext);
    }

    private static MissingHearingDataException missingVenue() {
        return new MissingHearingDataException(HMC_HEARING_ID, CASE_REFERENCE, List.of("hearing venue"));
    }

    private void givenRun(TaskInstance<HmcHearingNoticeTaskData> instance, int consecutiveFailures) {
        when(executionContext.getExecution()).thenReturn(execution(instance, consecutiveFailures));
    }

    private static Execution execution(TaskInstance<HmcHearingNoticeTaskData> instance, int consecutiveFailures) {
        Execution execution = new Execution(Instant.now(), instance);
        execution.consecutiveFailures = consecutiveFailures;
        return execution;
    }

    private static TaskInstance<HmcHearingNoticeTaskData> instance(HmcHearingNoticeTaskData data) {
        return new TaskInstance<>("hmc-hearing-notice-task", TASK_ID, data);
    }

    private List<String> logMessages() {
        return logAppender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private static HmcHearingNoticeTaskData completeTaskData() {
        return HmcHearingNoticeTaskData.builder()
            .caseReference(CASE_REFERENCE)
            .hmcHearingId(HMC_HEARING_ID)
            .requestVersion(2)
            .hearingDays(List.of(new HearingDay(START, 60, "231596")))
            .hearingTypeKey("AAA3-FPH")
            .hearingChannelKeys(List.of("INTER"))
            .hearingPriority("Standard")
            .build();
    }

    private static HmcHearingNoticeTaskData taskDataWithoutPriorityOrDays() {
        return HmcHearingNoticeTaskData.builder()
            .caseReference(CASE_REFERENCE)
            .hmcHearingId(HMC_HEARING_ID)
            .requestVersion(2)
            .hearingDays(List.of())
            .hearingTypeKey("AAA3-FPH")
            .hearingChannelKeys(List.of("INTER"))
            .build();
    }

    private static GetHearingResponse hearing(String status, String listingStatus, Integer version, String priority) {
        RequestDetails requestDetails = new RequestDetails();
        requestDetails.setVersionNumber(version);
        requestDetails.setStatus(status);
        HearingDetails details = new HearingDetails();
        details.setHearingType("AAA3-FPH");
        details.setHearingChannels(List.of("INTER"));
        details.setHearingPriorityType(priority);
        HearingDaySchedule day = new HearingDaySchedule();
        day.setHearingStartDateTime(START);
        day.setHearingEndDateTime(START.plusHours(1));
        day.setHearingVenueId("231596");
        HearingListingResponse listing = new HearingListingResponse();
        listing.setListingStatus(listingStatus);
        listing.setRequestVersion(version);
        listing.setHearingDaySchedule(List.of(day));
        GetHearingResponse hearing = new GetHearingResponse();
        hearing.setRequestDetails(requestDetails);
        hearing.setHearingDetails(details);
        hearing.setHearingResponse(listing);
        return hearing;
    }
}
