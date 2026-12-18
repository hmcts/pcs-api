package uk.gov.hmcts.reform.pcs.ccd.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDaySchedule;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDetails;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * Payload for the HMC hearing notice db-scheduler task: the notification-relevant details of a hearing that List
 * Assist has listed. The case and hearing IDs come from HMC's subscription message; everything else comes from HMC's
 * GET /hearing/{id} reply. The hearing days are every listed day with a start time, earliest first, each with its
 * date, time, duration and venue. The request version goes up each time the hearing request is amended. List
 * Assist can relist a hearing without a new request version, so the time HMC received the listing tells one listing
 * of a request version from another. Times are UTC, as HMC sends them.
 *
 * <p>Any field HMC left out is null or an empty list here; the task checks for missing mandatory data when it runs.
 */
@Data
@Builder
@AllArgsConstructor
public class HmcHearingNoticeTaskData {

    private final long caseReference;
    private final String hmcHearingId;
    private final Integer requestVersion;
    private final LocalDateTime receivedDateTime;
    private final List<HearingDay> hearingDays;
    private final String hearingTypeKey;
    private final List<String> hearingChannelKeys;
    private final String hearingPriority;

    public static HmcHearingNoticeTaskData from(HmcHearingResponse message, GetHearingResponse hearing) {
        return fromHearing(hearing)
            .caseReference(Long.parseLong(message.getCaseRef()))
            .hmcHearingId(message.getHearingID())
            .build();
    }

    /** This task's data with everything but the case and hearing IDs taken again from a newer HMC reply. */
    public HmcHearingNoticeTaskData withHearing(GetHearingResponse hearing) {
        return fromHearing(hearing)
            .caseReference(caseReference)
            .hmcHearingId(hmcHearingId)
            .build();
    }

    private static HmcHearingNoticeTaskDataBuilder fromHearing(GetHearingResponse hearing) {
        HearingDetails details = Optional.ofNullable(hearing.getHearingDetails()).orElseGet(HearingDetails::new);

        return HmcHearingNoticeTaskData.builder()
            .requestVersion(requestVersionNumber(hearing))
            .receivedDateTime(hearing.getHearingResponse() == null
                                  ? null : hearing.getHearingResponse().getReceivedDateTime())
            .hearingDays(hearingDays(hearing))
            .hearingTypeKey(details.getHearingType())
            .hearingChannelKeys(details.getHearingChannels() == null ? List.of() : details.getHearingChannels())
            .hearingPriority(details.getHearingPriorityType());
    }

    /** HMC's request version, which goes up each time the hearing request is amended. */
    public static Integer requestVersionNumber(GetHearingResponse hearing) {
        return hearing.getRequestDetails() == null ? null : hearing.getRequestDetails().getVersionNumber();
    }

    /**
     * The mandatory hearing data a notice needs that is missing: hearing type, hearing method, at least one hearing
     * day, a venue and duration for every day, and hearing priority. Empty when nothing is missing.
     */
    public List<String> missingFields() {
        List<String> missing = new ArrayList<>();
        if (isBlank(hearingTypeKey)) {
            missing.add("hearingType");
        }
        if (hearingChannelKeys == null || hearingChannelKeys.isEmpty()) {
            missing.add("hearingChannels");
        }
        if (hearingDays == null || hearingDays.isEmpty()) {
            missing.add("hearingDays");
        } else {
            if (hearingDays.stream().anyMatch(day -> isBlank(day.getVenueId()))) {
                missing.add("venueId");
            }
            if (hearingDays.stream().anyMatch(day -> day.getDurationMinutes() == null)) {
                missing.add("durationMinutes");
            }
        }
        if (isBlank(hearingPriority)) {
            missing.add("hearingPriority");
        }
        return missing;
    }

    private static List<HearingDay> hearingDays(GetHearingResponse hearing) {
        if (hearing.getHearingResponse() == null || hearing.getHearingResponse().getHearingDaySchedule() == null) {
            return List.of();
        }
        return hearing.getHearingResponse().getHearingDaySchedule().stream()
            .filter(Objects::nonNull)
            .filter(day -> day.getHearingStartDateTime() != null)
            .sorted(Comparator.comparing(HearingDaySchedule::getHearingStartDateTime))
            .map(day -> new HearingDay(day.getHearingStartDateTime(), durationMinutes(day), day.getHearingVenueId()))
            .toList();
    }

    private static Integer durationMinutes(HearingDaySchedule day) {
        if (day.getHearingEndDateTime() == null) {
            return null;
        }
        // HMC sends UTC times
        return (int) Duration.between(day.getHearingStartDateTime().toInstant(ZoneOffset.UTC),
                                      day.getHearingEndDateTime().toInstant(ZoneOffset.UTC)).toMinutes();
    }

    /** One listed day of the hearing. Duration is null when HMC sent no end time. */
    @Data
    @Builder
    @AllArgsConstructor
    public static class HearingDay {
        private final LocalDateTime startDateTime;
        private final Integer durationMinutes;
        private final String venueId;
    }
}
