package uk.gov.hmcts.reform.pcs.hearings.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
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

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Saves HMC's view of a hearing (HDPI-10300 AC04): the hearing itself, what was requested and what List Assist
 * scheduled. Each save is a system event on the hearing's case, because the hearing table only accepts changes made
 * inside a CCD case event.
 *
 * <p>Mandatory data HMC left out is not saved rather than failing the save (HDPI-9890 AC07): a request version
 * with no hearing type or priority gets no requirements row, because those columns cannot be empty. Days are saved as
 * HMC sends them, even with no time or venue. The hearing notice task finds the gap, retrieves the hearing from HMC
 * again and retries.
 *
 * <p>Each party's attendance per day (planned_hearing_party) is not saved yet: nothing links HMC's party IDs to
 * hearing_party rows.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HmcHearingPersistenceService {

    static final String EVENT_ID = "hmcHearingUpdated";
    static final String EVENT_NAME = "Hearing updated from HMC";
    static final String LISTED_HMC_STATUS = "LISTED";
    static final String FIXED_LISTING_STATUS = "FIXED";

    // Sorted on every field, so the same days compare equal whatever order they arrive or are loaded in.
    private static final Comparator<DayKey> DAY_ORDER =
        Comparator.comparing(DayKey::start, Comparator.nullsLast(Comparator.<LocalDateTime>naturalOrder()))
            .thenComparing(DayKey::end, Comparator.nullsLast(Comparator.<LocalDateTime>naturalOrder()))
            .thenComparing(DayKey::venueKey, Comparator.nullsLast(Comparator.<String>naturalOrder()))
            .thenComparing(DayKey::roomKey, Comparator.nullsLast(Comparator.<String>naturalOrder()));

    private final SystemEventExecutor systemEventExecutor;
    private final PcsCaseRepository pcsCaseRepository;
    private final HearingRepository hearingRepository;
    private final HearingRequirementsRepository hearingRequirementsRepository;
    private final PlannedHearingRepository plannedHearingRepository;
    private final HmcHearingNoticeScheduler hmcHearingNoticeScheduler;

    /**
     * Saves the hearing HMC returned for a notification. Call it outside a transaction, after the GET hearing call.
     * Pass the same idempotency key on every retry of a notification: a repeat is then skipped, not saved twice.
     *
     * @param notification HMC's message saying the hearing changed: the case, the hearing ID and HMC's status
     * @param hearing HMC's GET /hearing/{id} reply
     */
    public SystemEventExecutionResult save(HmcHearingResponse notification, GetHearingResponse hearing,
                                           UUID idempotencyKey) {
        long caseReference = Long.parseLong(notification.getCaseRef());
        String hmcHearingId = notification.getHearingID();

        // HMC always sends both; checked here so a bad reply fails with a clear message before anything is saved.
        if (hearing.getRequestDetails() == null || hearing.getHearingDetails() == null) {
            throw new IllegalArgumentException("HMC hearing " + hmcHearingId + " has no request or hearing details");
        }
        
        return execute(caseReference, notification.getHearingID(), hearing, idempotencyKey,
                       currentStatus(notification, hearing));
    }

    /**
     * Saves a hearing HMC returned again, outside any notification, taking the HMC status from the reply. A reply
     * without a status keeps the saved one. Call it outside a transaction.
     */
    public SystemEventExecutionResult refresh(long caseReference, String hmcHearingId, GetHearingResponse hearing,
                                              UUID idempotencyKey) {
        String hmcStatus = hearing.getRequestDetails() == null ? null : hearing.getRequestDetails().getStatus();
        return execute(caseReference, hmcHearingId, hearing, idempotencyKey, hmcStatus);
    }

    private SystemEventExecutionResult execute(long caseReference, String hmcHearingId, GetHearingResponse hearing,
                                               UUID idempotencyKey, String hmcStatus) {
        SystemEventExecutionResult result = systemEventExecutor.execute(caseReference, idempotencyKey, context -> {
            apply(caseReference, hmcHearingId, hmcStatus, hearing);
            return SystemEventResult.withoutStateTransition(EVENT_ID, EVENT_NAME);
        });
        log.info("Saved HMC hearing {} on case {}: {} (event {})",
                 hmcHearingId, caseReference, result.outcome(), result.eventId());
        return result;
    }

    // Messages can arrive out of order, so the status in HMC's reply, which is always current, wins over the one
    // in the message.
    private static String currentStatus(HmcHearingResponse notification, GetHearingResponse hearing) {
        if (hearing.getRequestDetails().getStatus() != null) {
            return hearing.getRequestDetails().getStatus();
        }
        return notification.getHearingUpdate() == null ? null : notification.getHearingUpdate().getHmcStatus();
    }

    private void apply(long caseReference, String hmcHearingId, String hmcStatus, GetHearingResponse hearing) {
        HearingEntity hearingEntity = hearingRepository.findByHmcHearingId(hmcHearingId)
            .orElseGet(() -> newHearing(caseReference, hmcHearingId));
        if (!Objects.equals(hearingEntity.getPcsCase().getCaseReference(), caseReference)) {
            throw new IllegalStateException("HMC hearing " + hmcHearingId + " belongs to case "
                + hearingEntity.getPcsCase().getCaseReference() + ", not " + caseReference);
        }
        // No status, from the reply or the message, leaves the one already saved.
        if (hmcStatus != null) {
            hearingEntity.setHmcHearingStatus(hmcStatus);
        }
        hearingRepository.save(hearingEntity);

        saveRequirements(hearingEntity, hearing);
        if (isListed(hearing.getHearingResponse())) {
            savePlannedHearing(hearingEntity, hearing.getHearingResponse())
                .ifPresent(version -> scheduleNotice(caseReference, hmcHearingId, hmcStatus, version, hearing));
        }
    }

    // Scheduled inside the event, as ManageHearing does: the datasource is transaction-aware, so the task commits or
    // rolls back with the planned hearing, and a failed save is retried without losing its notice. Only a new planned
    // version gets a notice, so a repeated LISTED message does not send a second one.
    private void scheduleNotice(long caseReference, String hmcHearingId, String hmcStatus, int plannedHearingVersion,
                                GetHearingResponse hearing) {
        String listingStatus = hearing.getHearingResponse().getListingStatus();
        if (!LISTED_HMC_STATUS.equals(hmcStatus) || !FIXED_LISTING_STATUS.equals(listingStatus)) {
            log.info("No hearing notice for hearing {} on case {}: HMC status is {} and listing status is {}",
                     hmcHearingId, caseReference, hmcStatus, listingStatus);
            return;
        }
        hmcHearingNoticeScheduler.schedule(
            HmcHearingNoticeTaskData.from(caseReference, hmcHearingId, plannedHearingVersion, hearing));
    }

    // HMC always sends a hearingResponse, empty until List Assist has listed or cancelled the hearing.
    private static boolean isListed(HearingListingResponse listing) {
        return listing != null
            && (listing.getListingStatus() != null
                || listing.getHearingCancellationReason() != null
                || listing.getHearingDaySchedule() != null && !listing.getHearingDaySchedule().isEmpty());
    }

    private HearingEntity newHearing(long caseReference, String hmcHearingId) {
        PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(caseReference)
            .orElseThrow(() -> new IllegalStateException("No case " + caseReference + " for HMC hearing "
                + hmcHearingId));
        return HearingEntity.builder()
            .pcsCase(pcsCase)
            .hmcHearingId(hmcHearingId)
            .durationDays(0)
            .build();
    }

    // One row per request version: an amended request gets a new row, and a version already saved is left alone.
    private void saveRequirements(HearingEntity hearingEntity, GetHearingResponse hearing) {
        Integer version = hearing.getRequestDetails() == null ? null : hearing.getRequestDetails().getVersionNumber();
        HearingDetails details = hearing.getHearingDetails();
        if (version == null || details == null || details.getHearingType() == null
            || details.getHearingPriorityType() == null) {
            log.warn("Not saving the request for HMC hearing {}: HMC left out its version, hearing type or priority "
                         + "(version {})", hearingEntity.getHmcHearingId(), version);
            return;
        }
        if (hearingRequirementsRepository.existsByHearingAndHmcHearingRequestVersion(hearingEntity, version)) {
            return;
        }
        HearingWindow window = details.getHearingWindow() == null ? new HearingWindow() : details.getHearingWindow();
        hearingRequirementsRepository.save(HearingRequirementsEntity.builder()
            .hearing(hearingEntity)
            .hmcHearingRequestVersion(version)
            .isAutoListFlag(details.getAutoListFlag())
            .hearingTypeKey(details.getHearingType())
            .hearingPriorityKey(details.getHearingPriorityType())
            .isHearingInWelshFlag(details.getHearingInWelshFlag())
            .hearingWindowStartDate(window.getDateRangeStart())
            .hearingWindowEndDate(window.getDateRangeEnd())
            .hearingWindowFirstDatetime(window.getFirstDateTimeMustBe())
            .durationMinutes(details.getDuration())
            .listingComments(details.getListingComments())
            .numberOfPhysicalAttendees(details.getNumberOfPhysicalAttendees())
            .isPrivateHearingRequiredFlag(details.getPrivateHearingRequiredFlag())
            .isLinkedHearing(details.getHearingIsLinkedFlag())
            .hearingChannelKeys(details.getHearingChannels() == null ? List.of() : details.getHearingChannels())
            .build());
    }

    // Each change to the listing is a new planned hearing version, so earlier versions stay as they were. HMC sends a
    // message for every status change, so a listing that has not changed since the latest version adds nothing.
    private Optional<Integer> savePlannedHearing(HearingEntity hearingEntity, HearingListingResponse listing) {
        List<HearingDaySchedule> hmcDays = listing.getHearingDaySchedule() == null
            ? List.of() : listing.getHearingDaySchedule();
        List<PlannedHearingScheduleEntity> days = hmcDays.stream().map(HmcHearingPersistenceService::toDay).toList();

        Optional<PlannedHearingEntity> latest =
            plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(hearingEntity);
        if (latest.isPresent() && isSameListing(latest.get(), listing, days)) {
            return Optional.empty();
        }

        PlannedHearingEntity plannedHearing = PlannedHearingEntity.builder()
            .hearing(hearingEntity)
            .pcsPlannedHearingVersion(latest.map(previous -> previous.getPcsPlannedHearingVersion() + 1).orElse(1))
            .listingStatusKey(listing.getListingStatus())
            .listingCaseStatusKey(listing.getLaCaseStatus())
            .plannedHearingCancellationReasonKey(listing.getHearingCancellationReason())
            .build();
        plannedHearing.addDays(days);
        plannedHearingRepository.save(plannedHearing);
        return Optional.of(plannedHearing.getPcsPlannedHearingVersion());
    }

    private static boolean isSameListing(PlannedHearingEntity latest, HearingListingResponse listing,
                                         List<PlannedHearingScheduleEntity> days) {
        return Objects.equals(latest.getListingStatusKey(), listing.getListingStatus())
            && Objects.equals(latest.getListingCaseStatusKey(), listing.getLaCaseStatus())
            && Objects.equals(latest.getPlannedHearingCancellationReasonKey(), listing.getHearingCancellationReason())
            && dayKeys(latest.getSchedule()).equals(dayKeys(days));
    }

    private static List<DayKey> dayKeys(List<PlannedHearingScheduleEntity> days) {
        return days.stream()
            .map(day -> new DayKey(day.getPlannedStartDatetime(), day.getPlannedEndDatetime(),
                                   day.getPlannedHearingVenueKey(), day.getPlannedHearingRoomKey()))
            .sorted(DAY_ORDER)
            .toList();
    }

    private record DayKey(LocalDateTime start, LocalDateTime end, String venueKey, String roomKey) {
    }

    private static PlannedHearingScheduleEntity toDay(HearingDaySchedule day) {
        return PlannedHearingScheduleEntity.builder()
            .plannedStartDatetime(day.getHearingStartDateTime())
            .plannedEndDatetime(day.getHearingEndDateTime())
            .plannedDurationMinutes(durationMinutes(day))
            .plannedHearingVenueKey(day.getHearingVenueId())
            .plannedHearingRoomKey(day.getHearingRoomId())
            .build();
    }

    // HMC lets a day have no start or end time, and then there is no length to work out.
    private static Integer durationMinutes(HearingDaySchedule day) {
        if (day.getHearingStartDateTime() == null || day.getHearingEndDateTime() == null) {
            return null;
        }
        return (int) Duration.between(day.getHearingStartDateTime(), day.getHearingEndDateTime()).toMinutes();
    }
}
