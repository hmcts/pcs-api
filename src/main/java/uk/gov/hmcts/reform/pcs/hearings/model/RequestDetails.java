package uk.gov.hmcts.reform.pcs.hearings.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class RequestDetails {

    private Integer versionNumber;

    /** The hearing's current HMC status, in HMC's GET hearing reply. Not sent when we create or update a hearing. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String status;
}
