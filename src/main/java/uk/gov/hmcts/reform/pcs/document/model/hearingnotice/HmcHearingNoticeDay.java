package uk.gov.hmcts.reform.pcs.document.model.hearingnotice;

import lombok.Builder;
import lombok.Data;

/**
 * One day of a hearing listed through HMC, as shown on the new hearing notice. The date and time are UK time;
 * the duration is that day's only; the court address includes its postcode.
 */
@Data
@Builder
public class HmcHearingNoticeDay {

    private String hearingDate;
    private String hearingTime;
    private String hearingDuration;
    private String courtName;
    private String courtAddress;
}
