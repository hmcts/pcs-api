package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;

/**
 * The claimant's answers about paying the claim fee with Help with Fees, named as the general application's are.
 */
@Builder(toBuilder = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CitizenClaimHelpWithFees {

    public static final int HWF_REFERENCE_MAX = 60;

    private VerticalYesNo needHwf;

    private VerticalYesNo appliedForHwf;

    private String hwfReference;

    /**
     * Whether the claimant needs help with the fee, has applied for it and has given the reference, so no
     * payment is taken when the claim is submitted.
     */
    @JsonIgnore
    public boolean isReferenceProvided() {
        return needHwf == VerticalYesNo.YES
            && appliedForHwf == VerticalYesNo.YES
            && hwfReference != null
            && !hwfReference.isBlank();
    }

}
