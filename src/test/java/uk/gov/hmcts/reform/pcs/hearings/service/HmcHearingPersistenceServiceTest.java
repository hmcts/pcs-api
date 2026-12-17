package uk.gov.hmcts.reform.pcs.hearings.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.SystemEventAction;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutionResult;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingRequirementsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.PlannedHearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.PlannedHearingScheduleEntity;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingRequirementsRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PlannedHearingRepository;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDaySchedule;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDetails;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingListingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingWindow;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingUpdate;
import uk.gov.hmcts.reform.pcs.hearings.model.RequestDetails;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HmcHearingPersistenceServiceTest {

    private static final long CASE_REFERENCE = 1234567890123456L;
    private static final String HEARING_ID = "2000001234";
    private static final UUID IDEMPOTENCY_KEY = UUID.fromString("6f4a7b7e-1111-2222-3333-444455556666");

    @Mock
    private SystemEventExecutor systemEventExecutor;
    @Mock
    private PcsCaseRepository pcsCaseRepository;
    @Mock
    private HearingRepository hearingRepository;
    @Mock
    private HearingRequirementsRepository hearingRequirementsRepository;
    @Mock
    private PlannedHearingRepository plannedHearingRepository;
    @Mock
    private HmcHearingNoticeScheduler hmcHearingNoticeScheduler;

    @InjectMocks
    private HmcHearingPersistenceService underTest;

    private final PcsCaseEntity pcsCase = PcsCaseEntity.builder().caseReference(CASE_REFERENCE).build();

    @BeforeEach
    void setUp() {
        // Lenient: some tests fail before the event runs, or replace it to replay the event.
        lenient().when(systemEventExecutor.execute(anyLong(), any(UUID.class), any()))
            .thenReturn(new SystemEventExecutionResult(7L, SystemEventExecutionResult.Outcome.EXECUTED));
    }

    @Test
    void shouldSaveANewHearingAsASystemEventOnItsCase() {
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.empty());
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCase));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(any()))
            .thenReturn(Optional.empty());

        underTest.save(notification(CASE_REFERENCE), reply(), IDEMPOTENCY_KEY);
        SystemEventResult result = runTheEvent();

        assertThat(result.eventId()).isEqualTo("hmcHearingUpdated");
        assertThat(result.state()).isEmpty();

        ArgumentCaptor<HearingEntity> hearing = ArgumentCaptor.forClass(HearingEntity.class);
        verify(hearingRepository).save(hearing.capture());
        assertThat(hearing.getValue().getPcsCase()).isSameAs(pcsCase);
        assertThat(hearing.getValue().getHmcHearingId()).isEqualTo(HEARING_ID);
        assertThat(hearing.getValue().getHmcHearingStatus()).isEqualTo("LISTED");

        ArgumentCaptor<HearingRequirementsEntity> requirements =
            ArgumentCaptor.forClass(HearingRequirementsEntity.class);
        verify(hearingRequirementsRepository).save(requirements.capture());
        HearingRequirementsEntity saved = requirements.getValue();
        assertThat(saved.getHmcHearingRequestVersion()).isEqualTo(1);
        assertThat(saved.getHearingTypeKey()).isEqualTo("AAA3-DIS");
        assertThat(saved.getHearingPriorityKey()).isEqualTo("Standard");
        assertThat(saved.getHearingChannelKeys()).containsExactly("INTER");
        assertThat(saved.getIsAutoListFlag()).isTrue();
        assertThat(saved.getIsHearingInWelshFlag()).isFalse();
        assertThat(saved.getHearingWindowStartDate()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(saved.getHearingWindowEndDate()).isEqualTo(LocalDate.of(2026, 12, 11));
        assertThat(saved.getHearingWindowFirstDatetime()).isNull();
        assertThat(saved.getDurationMinutes()).isEqualTo(90);
        assertThat(saved.getListingComments()).isEqualTo("Needs a hearing loop");
        assertThat(saved.getNumberOfPhysicalAttendees()).isEqualTo(2);
        assertThat(saved.getIsPrivateHearingRequiredFlag()).isFalse();
        assertThat(saved.getIsLinkedHearing()).isFalse();

        ArgumentCaptor<PlannedHearingEntity> planned = ArgumentCaptor.forClass(PlannedHearingEntity.class);
        verify(plannedHearingRepository).save(planned.capture());
        assertThat(planned.getValue().getPcsPlannedHearingVersion()).isEqualTo(1);
        assertThat(planned.getValue().getListingStatusKey()).isEqualTo("FIXED");
        assertThat(planned.getValue().getListingCaseStatusKey()).isEqualTo("LISTED");
        assertThat(planned.getValue().getPlannedHearingCancellationReasonKey()).isNull();
        assertThat(planned.getValue().getSchedule()).singleElement()
            .satisfies(day -> {
                assertThat(day.getPlannedDurationMinutes()).isEqualTo(90);
                assertThat(day.getPlannedHearingVenueKey()).isEqualTo("231596");
                assertThat(day.getPlannedHearingRoomKey()).isEqualTo("Court 1");
            });
    }

    @Test
    void shouldKeepTheSavedHmcStatusWhenANotificationHasNone() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID)
            .hmcHearingStatus("LISTED").build();
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(existing))
            .thenReturn(Optional.empty());
        HmcHearingResponse noUpdate = notification(CASE_REFERENCE);
        noUpdate.setHearingUpdate(null);

        underTest.save(noUpdate, reply(), IDEMPOTENCY_KEY);
        runTheEvent();

        assertThat(existing.getHmcHearingStatus()).isEqualTo("LISTED");
    }

    @Test
    void shouldSaveTheCancellationReasonAsANewVersion() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID).build();
        PlannedHearingEntity latest = plannedHearing(existing, 1, "FIXED",
                                                     LocalDateTime.of(2026, 12, 1, 10, 0), "231596");
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(existing))
            .thenReturn(Optional.of(latest));
        GetHearingResponse cancelled = reply();
        cancelled.getHearingResponse().setListingStatus("CNCL");
        cancelled.getHearingResponse().setHearingCancellationReason("withdraw");

        underTest.save(notification(CASE_REFERENCE), cancelled, IDEMPOTENCY_KEY);
        runTheEvent();

        ArgumentCaptor<PlannedHearingEntity> planned = ArgumentCaptor.forClass(PlannedHearingEntity.class);
        verify(plannedHearingRepository).save(planned.capture());
        assertThat(planned.getValue().getPcsPlannedHearingVersion()).isEqualTo(2);
        assertThat(planned.getValue().getListingStatusKey()).isEqualTo("CNCL");
        assertThat(planned.getValue().getPlannedHearingCancellationReasonKey()).isEqualTo("withdraw");
    }

    @Test
    void shouldTakeTheStatusFromHmcsReplyRatherThanTheMessage() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID).build();
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(existing))
            .thenReturn(Optional.empty());
        HmcHearingResponse olderMessage = notification(CASE_REFERENCE);
        olderMessage.getHearingUpdate().setHmcStatus("UPDATE_SUBMITTED");
        GetHearingResponse reply = reply();
        reply.getRequestDetails().setStatus("LISTED");

        underTest.save(olderMessage, reply, IDEMPOTENCY_KEY);
        runTheEvent();

        assertThat(existing.getHmcHearingStatus()).isEqualTo("LISTED");
    }

    @Test
    void shouldSaveACancellationThatHasNoListingStatusOrDays() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID).build();
        PlannedHearingEntity latest = plannedHearing(existing, 1, "FIXED",
                                                     LocalDateTime.of(2026, 12, 1, 10, 0), "231596");
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(existing))
            .thenReturn(Optional.of(latest));
        HearingListingResponse cancelledOnly = new HearingListingResponse();
        cancelledOnly.setHearingCancellationReason("withdraw");
        GetHearingResponse reply = reply();
        reply.setHearingResponse(cancelledOnly);

        underTest.save(notification(CASE_REFERENCE), reply, IDEMPOTENCY_KEY);
        runTheEvent();

        ArgumentCaptor<PlannedHearingEntity> planned = ArgumentCaptor.forClass(PlannedHearingEntity.class);
        verify(plannedHearingRepository).save(planned.capture());
        assertThat(planned.getValue().getPcsPlannedHearingVersion()).isEqualTo(2);
        assertThat(planned.getValue().getPlannedHearingCancellationReasonKey()).isEqualTo("withdraw");
        assertThat(planned.getValue().getSchedule()).isEmpty();
    }

    @Test
    void shouldAddANewVersionWhenOnlyTheRoomChanges() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID).build();
        PlannedHearingEntity latest = plannedHearing(existing, 1, "FIXED",
                                                     LocalDateTime.of(2026, 12, 1, 10, 0), "231596");
        latest.getSchedule().getFirst().setPlannedHearingRoomKey("Court 2");
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(existing))
            .thenReturn(Optional.of(latest));

        underTest.save(notification(CASE_REFERENCE), reply(), IDEMPOTENCY_KEY);
        runTheEvent();

        ArgumentCaptor<PlannedHearingEntity> planned = ArgumentCaptor.forClass(PlannedHearingEntity.class);
        verify(plannedHearingRepository).save(planned.capture());
        assertThat(planned.getValue().getPcsPlannedHearingVersion()).isEqualTo(2);
        assertThat(planned.getValue().getSchedule()).singleElement()
            .satisfies(day -> assertThat(day.getPlannedHearingRoomKey()).isEqualTo("Court 1"));
    }

    @Test
    void shouldNotAddAVersionWhenTheSameDaysArriveInADifferentOrder() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID).build();
        PlannedHearingEntity latest = plannedHearing(existing, 1, "FIXED",
                                                     LocalDateTime.of(2026, 12, 1, 10, 0), "231596");
        latest.getSchedule().clear();
        latest.addDays(List.of(savedDay("827534"), savedDay("231596")));
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(existing))
            .thenReturn(Optional.of(latest));
        GetHearingResponse reply = reply();
        reply.getHearingResponse().setHearingDaySchedule(List.of(undatedDay("231596"), undatedDay("827534")));

        underTest.save(notification(CASE_REFERENCE), reply, IDEMPOTENCY_KEY);
        runTheEvent();

        verify(plannedHearingRepository, never()).save(any());
    }

    private static PlannedHearingScheduleEntity savedDay(String venueKey) {
        return PlannedHearingScheduleEntity.builder().plannedHearingVenueKey(venueKey).build();
    }

    private static HearingDaySchedule undatedDay(String venueKey) {
        HearingDaySchedule day = new HearingDaySchedule();
        day.setHearingVenueId(venueKey);
        return day;
    }

    @Test
    void shouldNotSaveARequestVersionTwice() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID).build();
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(hearingRequirementsRepository.existsByHearingAndHmcHearingRequestVersion(existing, 1)).thenReturn(true);
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(existing))
            .thenReturn(Optional.empty());

        underTest.save(notification(CASE_REFERENCE), reply(), IDEMPOTENCY_KEY);
        runTheEvent();

        verify(hearingRequirementsRepository, never()).save(any());
    }

    @Test
    void shouldRunTheEventOnTheCaseWithTheKey() {
        underTest.save(notification(CASE_REFERENCE), reply(), IDEMPOTENCY_KEY);

        verify(systemEventExecutor).execute(eq(CASE_REFERENCE), eq(IDEMPOTENCY_KEY), any());
    }

    @Test
    void shouldScheduleTheNoticeInsideTheEventForANewFixedListing() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID).build();
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(existing))
            .thenReturn(Optional.of(plannedHearing(existing, 1, "PROV", LocalDateTime.of(2026, 11, 20, 9, 0),
                                                   "827534")));

        underTest.save(notification(CASE_REFERENCE), reply(), IDEMPOTENCY_KEY);
        verify(hmcHearingNoticeScheduler, never()).schedule(any());
        runTheEvent();

        ArgumentCaptor<HmcHearingNoticeTaskData> taskData = ArgumentCaptor.forClass(HmcHearingNoticeTaskData.class);
        verify(hmcHearingNoticeScheduler).schedule(taskData.capture());
        assertThat(taskData.getValue().getCaseReference()).isEqualTo(CASE_REFERENCE);
        assertThat(taskData.getValue().getHmcHearingId()).isEqualTo(HEARING_ID);
        assertThat(taskData.getValue().getRequestVersion()).isEqualTo(1);
        assertThat(taskData.getValue().getPlannedHearingVersion()).isEqualTo(2);
        assertThat(taskData.getValue().getHearingPriority()).isEqualTo("Standard");
    }

    @Test
    void shouldNotScheduleTheNoticeWhenTheListingHasNotChanged() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID).build();
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(existing))
            .thenReturn(Optional.of(plannedHearing(existing, 3, "FIXED", LocalDateTime.of(2026, 12, 1, 10, 0),
                                                   "231596")));

        underTest.save(notification(CASE_REFERENCE), reply(), IDEMPOTENCY_KEY);
        runTheEvent();

        verify(hmcHearingNoticeScheduler, never()).schedule(any());
    }

    // The status in HMC's reply is current, so it decides, not the message, which may be out of date.
    @ParameterizedTest
    @ValueSource(strings = {"HEARING_REQUESTED", "AWAITING_LISTING", "UPDATE_SUBMITTED", "CANCELLED", "EXCEPTION"})
    void shouldNotScheduleTheNoticeUnlessHmcsReplySaysListed(String hmcStatus) {
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.empty());
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCase));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(any()))
            .thenReturn(Optional.empty());
        GetHearingResponse reply = reply();
        reply.getRequestDetails().setStatus(hmcStatus);

        underTest.save(notification(CASE_REFERENCE), reply, IDEMPOTENCY_KEY);
        runTheEvent();

        verify(plannedHearingRepository).save(any());
        verify(hmcHearingNoticeScheduler, never()).schedule(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "PROV", "CNCL"})
    void shouldNotScheduleTheNoticeUnlessTheListingIsFixed(String listingStatus) {
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.empty());
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCase));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(any()))
            .thenReturn(Optional.empty());
        GetHearingResponse reply = reply();
        reply.getHearingResponse().setListingStatus(listingStatus);

        underTest.save(notification(CASE_REFERENCE), reply, IDEMPOTENCY_KEY);
        runTheEvent();

        verify(plannedHearingRepository).save(any());
        verify(hmcHearingNoticeScheduler, never()).schedule(any());
    }

    @Test
    void shouldNotScheduleTheNoticeWhenTheHearingIsNotListedYet() {
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.empty());
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCase));
        GetHearingResponse notListed = reply();
        notListed.setHearingResponse(new HearingListingResponse());

        underTest.save(notification(CASE_REFERENCE), notListed, IDEMPOTENCY_KEY);
        runTheEvent();

        verify(hmcHearingNoticeScheduler, never()).schedule(any());
    }

    @Test
    void shouldNotScheduleTheNoticeWhenTheMessageIsARepeat() {
        // A replayed event does not run the action, so nothing is saved or scheduled.
        when(systemEventExecutor.execute(anyLong(), any(UUID.class), any()))
            .thenReturn(new SystemEventExecutionResult(7L, SystemEventExecutionResult.Outcome.REPLAYED));

        SystemEventExecutionResult result =
            underTest.save(notification(CASE_REFERENCE), reply(), IDEMPOTENCY_KEY);

        assertThat(result.outcome()).isEqualTo(SystemEventExecutionResult.Outcome.REPLAYED);
        verify(plannedHearingRepository, never()).save(any());
        verify(hmcHearingNoticeScheduler, never()).schedule(any());
    }

    @Test
    void shouldAddANewPlannedHearingVersionWhenRelisted() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID).build();
        PlannedHearingEntity previous = plannedHearing(existing, 1, "PROV",
                                                       LocalDateTime.of(2026, 11, 20, 9, 0), "827534");
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(existing))
            .thenReturn(Optional.of(previous));

        underTest.save(notification(CASE_REFERENCE), reply(), IDEMPOTENCY_KEY);
        runTheEvent();

        ArgumentCaptor<PlannedHearingEntity> planned = ArgumentCaptor.forClass(PlannedHearingEntity.class);
        verify(plannedHearingRepository).save(planned.capture());
        assertThat(planned.getValue()).isNotSameAs(previous);
        assertThat(planned.getValue().getPcsPlannedHearingVersion()).isEqualTo(2);
        assertThat(planned.getValue().getListingStatusKey()).isEqualTo("FIXED");
        assertThat(planned.getValue().getSchedule()).singleElement()
            .satisfies(day -> {
                assertThat(day.getPlannedStartDatetime()).isEqualTo(LocalDateTime.of(2026, 12, 1, 10, 0));
                assertThat(day.getPlannedHearingVenueKey()).isEqualTo("231596");
            });
        assertThat(previous.getListingStatusKey()).isEqualTo("PROV");
        assertThat(previous.getSchedule()).singleElement()
            .satisfies(day -> assertThat(day.getPlannedHearingVenueKey()).isEqualTo("827534"));
    }

    @Test
    void shouldNotAddAPlannedHearingVersionWhenTheListingHasNotChanged() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID).build();
        PlannedHearingEntity latest = plannedHearing(existing, 3, "FIXED",
                                                     LocalDateTime.of(2026, 12, 1, 10, 0), "231596");
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(existing))
            .thenReturn(Optional.of(latest));

        underTest.save(notification(CASE_REFERENCE), reply(), IDEMPOTENCY_KEY);
        runTheEvent();

        verify(plannedHearingRepository, never()).save(any());
    }

    private static PlannedHearingEntity plannedHearing(HearingEntity hearing, int version, String listingStatus,
                                                       LocalDateTime start, String venueKey) {
        PlannedHearingEntity plannedHearing = PlannedHearingEntity.builder()
            .hearing(hearing)
            .pcsPlannedHearingVersion(version)
            .listingStatusKey(listingStatus)
            .listingCaseStatusKey("LISTED")
            .build();
        plannedHearing.addDays(List.of(PlannedHearingScheduleEntity.builder()
            .plannedStartDatetime(start)
            .plannedEndDatetime(start.plusMinutes(90))
            .plannedDurationMinutes(90)
            .plannedHearingVenueKey(venueKey)
            .plannedHearingRoomKey("Court 1")
            .build()));
        return plannedHearing;
    }

    @Test
    void shouldSaveADayWithNoTimesOrVenue() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID).build();
        PlannedHearingEntity previous = plannedHearing(existing, 1, "FIXED",
                                                       LocalDateTime.of(2026, 11, 20, 9, 0), "827534");
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(existing))
            .thenReturn(Optional.of(previous));
        GetHearingResponse reply = reply();
        HearingDaySchedule day = reply.getHearingResponse().getHearingDaySchedule().getFirst();
        day.setHearingStartDateTime(null);
        day.setHearingEndDateTime(null);
        day.setHearingVenueId(null);

        underTest.save(notification(CASE_REFERENCE), reply, IDEMPOTENCY_KEY);
        runTheEvent();

        ArgumentCaptor<PlannedHearingEntity> planned = ArgumentCaptor.forClass(PlannedHearingEntity.class);
        verify(plannedHearingRepository).save(planned.capture());
        assertThat(planned.getValue().getPcsPlannedHearingVersion()).isEqualTo(2);
        assertThat(planned.getValue().getSchedule()).singleElement()
            .satisfies(saved -> {
                assertThat(saved.getPlannedStartDatetime()).isNull();
                assertThat(saved.getPlannedDurationMinutes()).isNull();
                assertThat(saved.getPlannedHearingVenueKey()).isNull();
            });
    }

    @Test
    void shouldNotSaveAPlannedHearingForAHearingThatIsNotListedYet() {
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.empty());
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCase));
        // HMC sends an empty hearingResponse until List Assist lists the hearing.
        GetHearingResponse notListed = reply();
        notListed.setHearingResponse(new HearingListingResponse());

        underTest.save(notification(CASE_REFERENCE), notListed, IDEMPOTENCY_KEY);
        runTheEvent();

        verify(hearingRequirementsRepository).save(any());
        verify(plannedHearingRepository, never()).findFirstByHearingOrderByPcsPlannedHearingVersionDesc(any());
        verify(plannedHearingRepository, never()).save(any());
    }

    @Test
    void shouldSaveNoChannelsWhenNoneWereRequested() {
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.empty());
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCase));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(any()))
            .thenReturn(Optional.empty());
        GetHearingResponse noChannels = reply();
        noChannels.getHearingDetails().setHearingChannels(null);

        underTest.save(notification(CASE_REFERENCE), noChannels, IDEMPOTENCY_KEY);
        runTheEvent();

        ArgumentCaptor<HearingRequirementsEntity> requirements =
            ArgumentCaptor.forClass(HearingRequirementsEntity.class);
        verify(hearingRequirementsRepository).save(requirements.capture());
        assertThat(requirements.getValue().getHearingChannelKeys()).isEmpty();
    }

    @Test
    void shouldFailWhenTheCaseDoesNotExist() {
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.empty());
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.empty());

        underTest.save(notification(CASE_REFERENCE), reply(), IDEMPOTENCY_KEY);

        assertThatThrownBy(this::runTheEvent)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("No case " + CASE_REFERENCE);
    }

    @Test
    void shouldRejectAHearingThatBelongsToAnotherCase() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID).build();
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));

        underTest.save(notification(9999999999999999L), reply(), IDEMPOTENCY_KEY);

        assertThatThrownBy(this::runTheEvent)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("belongs to case " + CASE_REFERENCE);
    }

    @Test
    void shouldSaveTheRestOfTheHearingWhenHmcLeftOutTheHearingType() {
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.empty());
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCase));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(any()))
            .thenReturn(Optional.empty());
        GetHearingResponse noType = reply();
        noType.getHearingDetails().setHearingType(null);

        underTest.save(notification(CASE_REFERENCE), noType, IDEMPOTENCY_KEY);
        runTheEvent();

        verify(hearingRepository).save(any(HearingEntity.class));
        verify(hearingRequirementsRepository, never()).save(any());
        verify(plannedHearingRepository).save(any());
    }

    @Test
    void shouldSaveNoRequestWhenHmcLeftOutThePriority() {
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.empty());
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCase));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(any()))
            .thenReturn(Optional.empty());
        GetHearingResponse noPriority = reply();
        noPriority.getHearingDetails().setHearingPriorityType(null);

        underTest.save(notification(CASE_REFERENCE), noPriority, IDEMPOTENCY_KEY);
        runTheEvent();

        verify(hearingRequirementsRepository, never()).save(any());
    }

    @Test
    void shouldSaveNoRequestWhenHmcLeftOutTheRequestDetails() {
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.empty());
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCase));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(any()))
            .thenReturn(Optional.empty());
        GetHearingResponse noRequestDetails = reply();
        noRequestDetails.setRequestDetails(null);

        underTest.refresh(CASE_REFERENCE, HEARING_ID, noRequestDetails, IDEMPOTENCY_KEY);
        runTheEvent();

        verify(hearingRequirementsRepository, never()).existsByHearingAndHmcHearingRequestVersion(any(), any());
        verify(hearingRequirementsRepository, never()).save(any());
    }

    @Test
    void shouldRefreshAHearingKeepingTheSavedStatusWhenTheReplyHasNone() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID)
            .hmcHearingStatus("LISTED").build();
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(existing))
            .thenReturn(Optional.empty());

        underTest.refresh(CASE_REFERENCE, HEARING_ID, reply(), IDEMPOTENCY_KEY);
        SystemEventResult result = runTheEvent();

        assertThat(result.eventId()).isEqualTo("hmcHearingUpdated");
        assertThat(existing.getHmcHearingStatus()).isEqualTo("LISTED");
        verify(hearingRequirementsRepository).save(any());
        verify(plannedHearingRepository).save(any());
    }

    @Test
    void shouldRefreshAHearingTakingTheStatusFromTheReply() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID)
            .hmcHearingStatus("AWAITING_LISTING").build();
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(existing))
            .thenReturn(Optional.empty());
        GetHearingResponse listed = reply();
        listed.getRequestDetails().setStatus("LISTED");

        underTest.refresh(CASE_REFERENCE, HEARING_ID, listed, IDEMPOTENCY_KEY);
        runTheEvent();

        assertThat(existing.getHmcHearingStatus()).isEqualTo("LISTED");
    }

    @Test
    void shouldRejectAReplyWithNoRequestDetails() {
        GetHearingResponse reply = reply();
        reply.setRequestDetails(null);

        assertThatThrownBy(() -> underTest.save(notification(CASE_REFERENCE), reply, IDEMPOTENCY_KEY))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("no request or hearing details");
        verify(systemEventExecutor, never()).execute(anyLong(), any(UUID.class), any());
    }

    @Test
    void shouldRejectAReplyWithNoHearingDetails() {
        GetHearingResponse reply = reply();
        reply.setHearingDetails(null);

        assertThatThrownBy(() -> underTest.save(notification(CASE_REFERENCE), reply, IDEMPOTENCY_KEY))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("no request or hearing details");
        verify(systemEventExecutor, never()).execute(anyLong(), any(UUID.class), any());
    }

    private SystemEventResult runTheEvent() {
        ArgumentCaptor<SystemEventAction> action = ArgumentCaptor.forClass(SystemEventAction.class);
        verify(systemEventExecutor).execute(anyLong(), eq(IDEMPOTENCY_KEY), action.capture());
        return action.getValue().execute(null);
    }

    private static HmcHearingResponse notification(long caseReference) {
        HmcHearingUpdate update = new HmcHearingUpdate();
        update.setHmcStatus("LISTED");
        HmcHearingResponse notification = new HmcHearingResponse();
        notification.setCaseRef(String.valueOf(caseReference));
        notification.setHearingID(HEARING_ID);
        notification.setHearingUpdate(update);
        return notification;
    }

    private static GetHearingResponse reply() {
        RequestDetails requestDetails = new RequestDetails();
        requestDetails.setVersionNumber(1);
        HearingDetails details = new HearingDetails();
        details.setHearingType("AAA3-DIS");
        details.setHearingPriorityType("Standard");
        details.setHearingChannels(List.of("INTER"));
        details.setAutoListFlag(true);
        details.setHearingInWelshFlag(false);
        HearingWindow window = new HearingWindow();
        window.setDateRangeStart(LocalDate.of(2026, 11, 30));
        window.setDateRangeEnd(LocalDate.of(2026, 12, 11));
        details.setHearingWindow(window);
        details.setDuration(90);
        details.setListingComments("Needs a hearing loop");
        details.setNumberOfPhysicalAttendees(2);
        details.setPrivateHearingRequiredFlag(false);
        details.setHearingIsLinkedFlag(false);
        HearingDaySchedule day = new HearingDaySchedule();
        day.setHearingStartDateTime(LocalDateTime.of(2026, 12, 1, 10, 0));
        day.setHearingEndDateTime(LocalDateTime.of(2026, 12, 1, 11, 30));
        day.setHearingVenueId("231596");
        day.setHearingRoomId("Court 1");
        HearingListingResponse listing = new HearingListingResponse();
        listing.setListingStatus("FIXED");
        listing.setLaCaseStatus("LISTED");
        listing.setHearingDaySchedule(List.of(day));

        GetHearingResponse reply = new GetHearingResponse();
        reply.setRequestDetails(requestDetails);
        reply.setHearingDetails(details);
        reply.setHearingResponse(listing);
        return reply;
    }
}
