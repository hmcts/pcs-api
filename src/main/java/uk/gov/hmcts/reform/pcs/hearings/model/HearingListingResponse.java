package uk.gov.hmcts.reform.pcs.hearings.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The hearingResponse part of HMC's GET /hearing/{id} reply: how the hearing has been listed.
 * It differs from {@link HearingResponse}, which is what HMC returns after a create, update or delete.
 */
@Data
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class HearingListingResponse {

    @JsonProperty("listAssistTransactionID")
    private String listAssistTransactionId;

    private String laCaseStatus;

    private String listingStatus;

    private LocalDateTime receivedDateTime;

    private String hearingCancellationReason;

    private Integer requestVersion;

    private List<HearingDaySchedule> hearingDaySchedule;

}
