package uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GroundReasonTabDetails {

    @CCD(label = "Ground")
    private String ground;

    @CCD(label = "Reasons for claiming possession")
    private String reason;
}
