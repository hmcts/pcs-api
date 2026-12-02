package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.Builder;
import lombok.Data;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;

@Builder
@Data
public class EnforcementShowConditions {

    @CCD
    private YesOrNo recordWarrantReturn;

    @CCD
    private YesOrNo canViewRiskAssessment;

    private YesOrNo addBailiffNote;
}
