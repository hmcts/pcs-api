package uk.gov.hmcts.reform.pcs.ccd.domain.caseworker;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.api.ComplexType;
import uk.gov.hmcts.reform.pcs.ccd.type.StaffUser;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ComplexType(name = "BailiffDetails", generate = false)
public class BailiffDetails {

    @CCD(label = "Name", searchable = false)
    private StaffUser name;

    @CCD(label = "Email", searchable = false)
    private String email;
}
