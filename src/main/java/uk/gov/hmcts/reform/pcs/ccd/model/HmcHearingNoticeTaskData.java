package uk.gov.hmcts.reform.pcs.ccd.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDaySchedule;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDetails;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingListingResponse;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Payload for the HMC hearing notice db-scheduler task: the notification-relevant details of a hearing that List
 * Assist has listed, taken from HMC's GET /hearing/{id} reply. Date, time, duration and venue are those of the
 * earliest hearing day. Times are UTC, as HMC sends them.
 *
 * <p>Any field HMC left out is null here; the task checks for missing mandatory data when it runs.
 */
@Data
@Builder
@AllArgsConstructor
public class HmcHearingNoticeTaskData {

    private final long caseReference;
    private final String hmcHearingId;
    private final Integer requestVersion;
    private final Integer plannedHearingVersion;
    private final LocalDateTime hearingStartDateTime;
    private final Integer durationMinutes;
    private final String venueId;
    private final String hearingTypeKey;
    private final List<String> hearingChannelKeys;
    private final String hearingPriority;

    public static HmcHearingNoticeTaskData from(long caseReference, String hmcHearingId, int plannedHearingVersion,
                                                GetHearingResponse hearing) {
        HearingDetails details = Optional.ofNullable(hearing.getHearingDetails()).orElseGet(HearingDetails::new);
        Optional<HearingDaySchedule> firstDay = earliestDay(hearing.getHearingResponse());

        return HmcHearingNoticeTaskData.builder()
            .caseReference(caseReference)
            .hmcHearingId(hmcHearingId)
            .requestVersion(hearing.getRequestDetails() == null
                                ? null : hearing.getRequestDetails().getVersionNumber())
            .plannedHearingVersion(plannedHearingVersion)
            .hearingStartDateTime(firstDay.map(HearingDaySchedule::getHearingStartDateTime).orElse(null))
            .durationMinutes(firstDay.map(HmcHearingNoticeTaskData::durationMinutes).orElse(null))
            .venueId(firstDay.map(HearingDaySchedule::getHearingVenueId).orElse(null))
            .hearingTypeKey(details.getHearingType())
            .hearingChannelKeys(details.getHearingChannels() == null ? List.of() : details.getHearingChannels())
            .hearingPriority(details.getHearingPriorityType())
            .build();
    }

    private static Optional<HearingDaySchedule> earliestDay(HearingListingResponse listing) {
        if (listing == null || listing.getHearingDaySchedule() == null) {
            return Optional.empty();
        }
        return listing.getHearingDaySchedule().stream()
            .filter(Objects::nonNull)
            .filter(day -> day.getHearingStartDateTime() != null)
            .min(Comparator.comparing(HearingDaySchedule::getHearingStartDateTime));
    }

    private static Integer durationMinutes(HearingDaySchedule day) {
        if (day.getHearingEndDateTime() == null) {
            return null;
        }
        return (int) Duration.between(day.getHearingStartDateTime(), day.getHearingEndDateTime()).toMinutes();
    }
}
