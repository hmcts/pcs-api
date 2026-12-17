package uk.gov.hmcts.reform.pcs.hearings.notice;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The New Hearing Notice emails for one listing of a hearing: one per party the notice was built for, each with the
 * same content as that party's notice document, in the same language. The emails are sent from this, so they say
 * exactly what the letter says.
 */
@Data
@Builder
@AllArgsConstructor
public class NewHearingNoticeEmailTaskData {

    private final long caseReference;
    private final String hmcHearingId;
    private final Integer plannedHearingVersion;
    private final List<NoticeEmail> notices;

    /**
     * One party's notice.
     *
     * @param partyId the claimant or defendant the notice is for
     * @param welsh whether the notice is the Welsh one
     * @param personalisation the notice's content, as Gov Notify personalisation
     */
    public record NoticeEmail(UUID partyId, boolean welsh, Map<String, Object> personalisation) {
    }
}
