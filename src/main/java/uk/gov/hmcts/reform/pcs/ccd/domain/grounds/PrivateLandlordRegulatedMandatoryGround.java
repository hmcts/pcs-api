package uk.gov.hmcts.reform.pcs.ccd.domain.grounds;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

/**
 * The mandatory regulated tenancy grounds (Rent Act 1977) Manage Case offers a private landlord.
 */
@AllArgsConstructor
@Getter
public enum PrivateLandlordRegulatedMandatoryGround implements HasLabel {

    REGULATED_GROUND_11(PrivateLandlordRegulatedGround.REGULATED_GROUND_11),
    REGULATED_GROUND_12(PrivateLandlordRegulatedGround.REGULATED_GROUND_12),
    REGULATED_GROUND_13(PrivateLandlordRegulatedGround.REGULATED_GROUND_13),
    REGULATED_GROUND_14(PrivateLandlordRegulatedGround.REGULATED_GROUND_14),
    REGULATED_GROUND_15(PrivateLandlordRegulatedGround.REGULATED_GROUND_15),
    REGULATED_GROUND_16(PrivateLandlordRegulatedGround.REGULATED_GROUND_16),
    REGULATED_GROUND_20(PrivateLandlordRegulatedGround.REGULATED_GROUND_20),
    OTHERS(null);

    /**
     * The ground chosen, or null for "Others", whose details are given in their own field.
     */
    private final PrivateLandlordRegulatedGround ground;

    @Override
    public String getLabel() {
        return ground == null ? "Others" : ground.getLegalRepLabel();
    }

}
