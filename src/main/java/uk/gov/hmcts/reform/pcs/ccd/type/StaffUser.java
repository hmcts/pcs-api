package uk.gov.hmcts.reform.pcs.ccd.type;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.ComplexType;

/**
 * Maps CCD's built-in StaffUser type. The picker only stores the IDAM ID.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ComplexType(name = "StaffUser", generate = false)
public class StaffUser {

    private String idamId;
}
