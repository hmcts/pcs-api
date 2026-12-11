package uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StatementOfTruthTabDetails {

    @CCD(label = "Full name")
    private String fullName;

    @CCD(label = "Position or office held")
    private String positionHeld;

    @CCD(label = "Date signed")
    private String dateSigned;
}
