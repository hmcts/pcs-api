package uk.gov.hmcts.reform.pcs.ccd.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDetails;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingUpdate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Payload for the HMC hearing notice db-scheduler task: the notification-relevant details of a hearing that List
 * Assist has listed. The case, hearing, start and venue come from HMC's subscription message; the versions and the
 * hearing's type, channels, priority and duration come from HMC's GET /hearing/{id} reply. The planned hearing
 * version is HMC's response version. Times are UTC, as HMC sends them.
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

    public static HmcHearingNoticeTaskData from(HmcHearingResponse message, GetHearingResponse hearing) {
        HmcHearingUpdate update = Optional.ofNullable(message.getHearingUpdate()).orElseGet(HmcHearingUpdate::new);
        HearingDetails details = Optional.ofNullable(hearing.getHearingDetails()).orElseGet(HearingDetails::new);

        return HmcHearingNoticeTaskData.builder()
            .caseReference(Long.parseLong(message.getCaseRef()))
            .hmcHearingId(message.getHearingID())
            .requestVersion(hearing.getRequestDetails() == null
                                ? null : hearing.getRequestDetails().getVersionNumber())
            .plannedHearingVersion(responseVersion(hearing))
            .hearingStartDateTime(update.getNextHearingDate())
            .durationMinutes(details.getDuration())
            .venueId(update.getHearingVenueId())
            .hearingTypeKey(details.getHearingType())
            .hearingChannelKeys(details.getHearingChannels() == null ? List.of() : details.getHearingChannels())
            .hearingPriority(details.getHearingPriorityType())
            .build();
    }

    public static Integer responseVersion(GetHearingResponse hearing) {
        return hearing.getHearingResponse() == null ? null : hearing.getHearingResponse().getResponseVersion();
    }
}
