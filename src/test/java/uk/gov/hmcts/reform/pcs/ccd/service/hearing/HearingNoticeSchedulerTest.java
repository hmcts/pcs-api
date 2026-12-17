package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.SchedulableInstance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingChange;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.model.HearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings({"unchecked", "rawtypes"})
class HearingNoticeSchedulerTest {

    private static final long CASE_REFERENCE = 1234567812345678L;
    private static final Integer HEARING_ID = 7;
    private static final HearingEntity HEARING = HearingEntity.builder().id(HEARING_ID).noticeNumber(1).build();

    @Mock
    private SchedulerClient schedulerClient;

    @Mock
    private FeatureToggleService featureToggleService;

    private HearingNoticeScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new HearingNoticeScheduler(schedulerClient, featureToggleService);
        lenient().when(featureToggleService.isEnabled(FeatureFlag.CASE_MANAGEMENT_R2)).thenReturn(true);
    }

    @Test
    void usesHearingIdAsTaskId() {
        when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

        scheduler.scheduleHearingNoticeGeneration(CASE_REFERENCE, HEARING, true);

        ArgumentCaptor<SchedulableInstance> captor = ArgumentCaptor.forClass(SchedulableInstance.class);
        verify(schedulerClient).scheduleIfNotExists(captor.capture());

        assertThat(captor.getValue().getId()).isEqualTo(HEARING_ID.toString());
    }

    @Test
    void recordsTheNoticeNumberTheTaskIsFor() {
        when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

        scheduler.scheduleHearingNoticeGeneration(CASE_REFERENCE, HEARING, true);

        ArgumentCaptor<SchedulableInstance> captor = ArgumentCaptor.forClass(SchedulableInstance.class);
        verify(schedulerClient).scheduleIfNotExists(captor.capture());
        assertThat(((HearingNoticeTaskData) captor.getValue().getTaskInstance().getData()).getNoticeNumber())
            .isEqualTo(1);
    }

    @Test
    void withChangeNoticesOffSchedulesTheJobAsBefore() {
        when(schedulerClient.scheduleIfNotExists(any())).thenReturn(false);

        scheduler.scheduleHearingNoticeGeneration(CASE_REFERENCE, HEARING, false);

        ArgumentCaptor<SchedulableInstance> captor = ArgumentCaptor.forClass(SchedulableInstance.class);
        verify(schedulerClient).scheduleIfNotExists(captor.capture());
        verifyNoMoreInteractions(schedulerClient);
        assertThat(captor.getValue().getId()).isEqualTo(HEARING_ID.toString());
        assertThat(((HearingNoticeTaskData) captor.getValue().getTaskInstance().getData()).getNoticeNumber())
            .isNull();
    }

    @Test
    void schedulesAChangeNoticeUnderItsOwnTask() {
        when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);
        HearingChangeNotice notice = new HearingChangeNotice(HEARING_ID, HearingChange.ADJOURNED, 2,
            LocalDateTime.of(2030, 1, 2, 10, 0), List.of());

        scheduler.scheduleHearingChangeNotice(CASE_REFERENCE, notice);

        ArgumentCaptor<SchedulableInstance> captor = ArgumentCaptor.forClass(SchedulableInstance.class);
        verify(schedulerClient).scheduleIfNotExists(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo("change-7-2");
        assertThat((HearingNoticeTaskData) captor.getValue().getTaskInstance().getData())
            .extracting(HearingNoticeTaskData::getChange, HearingNoticeTaskData::getNoticeNumber,
                HearingNoticeTaskData::getOriginalHearingDate)
            .containsExactly(HearingChange.ADJOURNED, 2, LocalDateTime.of(2030, 1, 2, 10, 0));
    }

    @Test
    void schedulesWhenChosenStaffHaveHearingNoticesEnabled() {
        when(featureToggleService.isEnabled(FeatureFlag.CASE_MANAGEMENT_R2)).thenReturn(false);
        when(featureToggleService.isEnabled(FeatureFlag.HEARING_NOTICES)).thenReturn(true);
        when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

        scheduler.scheduleHearingNoticeGeneration(CASE_REFERENCE, HEARING, true);
        scheduler.scheduleHearingNoticeGeneration(CASE_REFERENCE, HEARING, false);
        scheduler.scheduleNoticeOfHearingFor(CASE_REFERENCE, HEARING, List.of());
        scheduler.scheduleHearingChangeNotice(CASE_REFERENCE,
            new HearingChangeNotice(HEARING_ID, HearingChange.ADJOURNED, 2,
                LocalDateTime.of(2030, 1, 2, 10, 0), List.of()));

        verify(schedulerClient, times(4)).scheduleIfNotExists(any());
    }

    @Test
    void doesNotScheduleWhenCaseManagementR2AndHearingNoticesDisabled() {
        when(featureToggleService.isEnabled(FeatureFlag.CASE_MANAGEMENT_R2)).thenReturn(false);

        scheduler.scheduleHearingNoticeGeneration(CASE_REFERENCE, HEARING, true);
        scheduler.scheduleHearingNoticeGeneration(CASE_REFERENCE, HEARING, false);
        scheduler.scheduleNoticeOfHearingFor(CASE_REFERENCE, HEARING, List.of());
        scheduler.scheduleHearingChangeNotice(CASE_REFERENCE,
            new HearingChangeNotice(HEARING_ID, HearingChange.ADJOURNED, 2,
                LocalDateTime.of(2030, 1, 2, 10, 0), List.of()));

        verifyNoInteractions(schedulerClient);
    }
}
