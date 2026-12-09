package uk.gov.hmcts.reform.pcs.hearings.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingRequirementsRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PlannedHearingRepository;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDaySchedule;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDetails;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingListingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingUpdate;
import uk.gov.hmcts.reform.pcs.hearings.model.RequestDetails;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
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

    @InjectMocks
    private HmcHearingPersistenceService underTest;

    private final PcsCaseEntity pcsCase = PcsCaseEntity.builder().caseReference(CASE_REFERENCE).build();

    @BeforeEach
    void setUp() {
        when(systemEventExecutor.execute(anyLong(), any(UUID.class), any()))
            .thenReturn(new SystemEventExecutionResult(7L, SystemEventExecutionResult.Outcome.EXECUTED));
    }

    @Test
    void shouldSaveANewHearingAsASystemEventOnItsCase() {
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.empty());
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCase));
        when(plannedHearingRepository.findByHearing(any())).thenReturn(Optional.empty());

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
        assertThat(requirements.getValue().getVersionNumber()).isEqualTo(1);
        assertThat(requirements.getValue().getHearingChannelKeys()).containsExactly("INTER");

        ArgumentCaptor<PlannedHearingEntity> planned = ArgumentCaptor.forClass(PlannedHearingEntity.class);
        verify(plannedHearingRepository).save(planned.capture());
        assertThat(planned.getValue().getListingStatusKey()).isEqualTo("FIXED");
        assertThat(planned.getValue().getSchedule()).singleElement()
            .satisfies(day -> {
                assertThat(day.getPlannedDurationMinutes()).isEqualTo(90);
                assertThat(day.getPlannedHearingVenueKey()).isEqualTo("231596");
            });
    }

    @Test
    void shouldNotSaveARequestVersionTwice() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID).build();
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(hearingRequirementsRepository.existsByHearingAndVersionNumber(existing, 1)).thenReturn(true);
        when(plannedHearingRepository.findByHearing(existing)).thenReturn(Optional.empty());

        underTest.save(notification(CASE_REFERENCE), reply(), IDEMPOTENCY_KEY);
        runTheEvent();

        verify(hearingRequirementsRepository, never()).save(any());
    }

    @Test
    void shouldReturnTheEventResultForTheCaseAndKey() {
        SystemEventExecutionResult result = underTest.save(notification(CASE_REFERENCE), reply(), IDEMPOTENCY_KEY);

        assertThat(result.eventId()).isEqualTo(7L);
        verify(systemEventExecutor).execute(eq(CASE_REFERENCE), eq(IDEMPOTENCY_KEY), any());
    }

    @Test
    void shouldReplaceTheDaysOfAnExistingPlannedHearingWhenRelisted() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID).build();
        PlannedHearingEntity plannedHearing = PlannedHearingEntity.builder().hearing(existing).listingStatusKey("PROV")
            .build();
        plannedHearing.replaceSchedule(List.of(PlannedHearingScheduleEntity.builder()
            .plannedStartDatetime(LocalDateTime.of(2026, 11, 20, 9, 0))
            .plannedEndDatetime(LocalDateTime.of(2026, 11, 20, 10, 0))
            .plannedDurationMinutes(60)
            .plannedHearingVenueKey("827534")
            .build()));
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findByHearing(existing)).thenReturn(Optional.of(plannedHearing));

        underTest.save(notification(CASE_REFERENCE), reply(), IDEMPOTENCY_KEY);
        runTheEvent();

        verify(plannedHearingRepository).save(plannedHearing);
        assertThat(plannedHearing.getListingStatusKey()).isEqualTo("FIXED");
        assertThat(plannedHearing.getSchedule()).singleElement()
            .satisfies(day -> {
                assertThat(day.getPlannedStartDatetime()).isEqualTo(LocalDateTime.of(2026, 12, 1, 10, 0));
                assertThat(day.getPlannedHearingVenueKey()).isEqualTo("231596");
            });
    }

    @Test
    void shouldNotSaveAPlannedHearingForAHearingThatIsNotListedYet() {
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.empty());
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCase));
        GetHearingResponse notListed = reply();
        notListed.setHearingResponse(null);

        underTest.save(notification(CASE_REFERENCE), notListed, IDEMPOTENCY_KEY);
        runTheEvent();

        verify(hearingRequirementsRepository).save(any());
        verify(plannedHearingRepository, never()).findByHearing(any());
        verify(plannedHearingRepository, never()).save(any());
    }

    @Test
    void shouldSaveNoChannelsWhenNoneWereRequested() {
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.empty());
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCase));
        when(plannedHearingRepository.findByHearing(any())).thenReturn(Optional.empty());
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
        when(plannedHearingRepository.findByHearing(any())).thenReturn(Optional.empty());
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
        when(plannedHearingRepository.findByHearing(any())).thenReturn(Optional.empty());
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
        when(plannedHearingRepository.findByHearing(any())).thenReturn(Optional.empty());
        GetHearingResponse noRequestDetails = reply();
        noRequestDetails.setRequestDetails(null);

        underTest.save(notification(CASE_REFERENCE), noRequestDetails, IDEMPOTENCY_KEY);
        runTheEvent();

        verify(hearingRequirementsRepository, never()).existsByHearingAndVersionNumber(any(), any());
        verify(hearingRequirementsRepository, never()).save(any());
    }

    @Test
    void shouldKeepNoDaysWhenADayHasNoVenue() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID).build();
        PlannedHearingEntity plannedHearing = PlannedHearingEntity.builder().hearing(existing).listingStatusKey("FIXED")
            .build();
        plannedHearing.replaceSchedule(List.of(PlannedHearingScheduleEntity.builder()
            .plannedStartDatetime(LocalDateTime.of(2026, 11, 20, 9, 0))
            .plannedEndDatetime(LocalDateTime.of(2026, 11, 20, 10, 0))
            .plannedDurationMinutes(60)
            .plannedHearingVenueKey("827534")
            .build()));
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findByHearing(existing)).thenReturn(Optional.of(plannedHearing));
        GetHearingResponse noVenue = reply();
        noVenue.getHearingResponse().getHearingDaySchedule().getFirst().setHearingVenueId(null);

        underTest.save(notification(CASE_REFERENCE), noVenue, IDEMPOTENCY_KEY);
        runTheEvent();

        verify(plannedHearingRepository).save(plannedHearing);
        assertThat(plannedHearing.getListingStatusKey()).isEqualTo("FIXED");
        assertThat(plannedHearing.getSchedule()).isEmpty();
    }

    @Test
    void shouldKeepNoDaysWhenADayHasNoEndTime() {
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.empty());
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCase));
        when(plannedHearingRepository.findByHearing(any())).thenReturn(Optional.empty());
        GetHearingResponse noEnd = reply();
        noEnd.getHearingResponse().getHearingDaySchedule().getFirst().setHearingEndDateTime(null);

        underTest.save(notification(CASE_REFERENCE), noEnd, IDEMPOTENCY_KEY);
        runTheEvent();

        ArgumentCaptor<PlannedHearingEntity> planned = ArgumentCaptor.forClass(PlannedHearingEntity.class);
        verify(plannedHearingRepository).save(planned.capture());
        assertThat(planned.getValue().getSchedule()).isEmpty();
    }

    @Test
    void shouldRefreshAHearingKeepingTheStatusItsLastNotificationGave() {
        HearingEntity existing = HearingEntity.builder().pcsCase(pcsCase).hmcHearingId(HEARING_ID)
            .hmcHearingStatus("LISTED").build();
        when(hearingRepository.findByHmcHearingId(HEARING_ID)).thenReturn(Optional.of(existing));
        when(plannedHearingRepository.findByHearing(existing)).thenReturn(Optional.empty());

        underTest.refresh(CASE_REFERENCE, HEARING_ID, reply(), IDEMPOTENCY_KEY);
        SystemEventResult result = runTheEvent();

        assertThat(result.eventId()).isEqualTo("hmcHearingUpdated");
        assertThat(existing.getHmcHearingStatus()).isEqualTo("LISTED");
        verify(hearingRequirementsRepository).save(any());
        verify(plannedHearingRepository).save(any());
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
        HearingDaySchedule day = new HearingDaySchedule();
        day.setHearingStartDateTime(LocalDateTime.of(2026, 12, 1, 10, 0));
        day.setHearingEndDateTime(LocalDateTime.of(2026, 12, 1, 11, 30));
        day.setHearingVenueId("231596");
        HearingListingResponse listing = new HearingListingResponse();
        listing.setListingStatus("FIXED");
        listing.setHearingDaySchedule(List.of(day));

        GetHearingResponse reply = new GetHearingResponse();
        reply.setRequestDetails(requestDetails);
        reply.setHearingDetails(details);
        reply.setHearingResponse(listing);
        return reply;
    }
}
