package uk.gov.hmcts.reform.pcs.ccd.type;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.ComplexType;

/**
 * Reference to CCD's platform-defined StaffUser base type. Only the selected ID is stored by the selector.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ComplexType(name = "StaffUser", generate = false)
public class StaffUser {

    private String idamId;
}
