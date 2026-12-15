package uk.gov.hmcts.reform.pcs.ccd.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingChange;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Payload for the hearing-notice-generation db-scheduler task. A notice of hearing carries only the case and the
 * hearing, as jobs scheduled before hearing change notices did. A hearing change notice also carries the change,
 * the notice number it was issued under, the listing it changes and, for a without-notice hearing, its recipients.
 * A notice of hearing for the parties an adjournment adds also names its recipients.
 */
@Data
@Builder
@AllArgsConstructor
public class HearingNoticeTaskData {

    private final long caseReference;
    private final Integer hearingId;
    private final HearingChange change;
    private final Integer noticeNumber;
    private final LocalDateTime originalHearingDate;
    private final List<UUID> recipientPartyIds;

    @JsonIgnore
    public boolean isChangeNotice() {
        return change != null;
    }
}
