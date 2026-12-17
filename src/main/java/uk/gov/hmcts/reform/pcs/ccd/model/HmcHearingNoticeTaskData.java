package uk.gov.hmcts.reform.pcs.ccd.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Payload for the HMC hearing notice db-scheduler task: the notification-relevant details of a hearing that List
 * Assist has listed. Times are UTC, as HMC sends them.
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
}
