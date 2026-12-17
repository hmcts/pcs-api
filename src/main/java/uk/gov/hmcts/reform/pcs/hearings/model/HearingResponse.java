package uk.gov.hmcts.reform.pcs.hearings.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class HearingResponse {

    @JsonProperty("hearingRequestID")
    private Long hearingRequestId;

    @JsonProperty("status")
    private String status;

    @JsonProperty("timeStamp")
    private LocalDateTime timeStamp;

    @JsonProperty("versionNumber")
    private Integer versionNumber;

    @JsonProperty("responseVersion")
    private Integer responseVersion;

    @JsonProperty("requestVersion")
    private Integer requestVersion;

    @JsonProperty("partiesNotified")
    private LocalDateTime partiesNotifiedDateTime;

    @JsonProperty("serviceData")
    private Map<String, Object> serviceData;

    /** FIXED, DRAFT or PROVISIONAL once List Assist has listed the hearing, in HMC's GET hearing reply. */
    @JsonProperty("listingStatus")
    private String listingStatus;

    /** The days List Assist has listed the hearing for, in HMC's GET hearing reply. Empty until it is listed. */
    @JsonProperty("hearingDaySchedule")
    private List<HearingDaySchedule> hearingDaySchedule;

}
