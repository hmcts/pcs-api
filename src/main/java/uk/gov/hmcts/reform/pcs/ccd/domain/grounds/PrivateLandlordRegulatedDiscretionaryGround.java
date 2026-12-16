package uk.gov.hmcts.reform.pcs.ccd.domain.grounds;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

/**
 * The discretionary regulated tenancy grounds (Rent Act 1977) Manage Case offers a private landlord.
 */
@AllArgsConstructor
@Getter
public enum PrivateLandlordRegulatedDiscretionaryGround implements HasLabel {

    REGULATED_GROUND_1(PrivateLandlordRegulatedGround.REGULATED_GROUND_1),
    REGULATED_GROUND_2(PrivateLandlordRegulatedGround.REGULATED_GROUND_2),
    REGULATED_GROUND_3(PrivateLandlordRegulatedGround.REGULATED_GROUND_3),
    REGULATED_GROUND_4(PrivateLandlordRegulatedGround.REGULATED_GROUND_4),
    REGULATED_GROUND_5(PrivateLandlordRegulatedGround.REGULATED_GROUND_5),
    REGULATED_GROUND_6(PrivateLandlordRegulatedGround.REGULATED_GROUND_6),
    REGULATED_GROUND_8(PrivateLandlordRegulatedGround.REGULATED_GROUND_8),
    REGULATED_GROUND_9(PrivateLandlordRegulatedGround.REGULATED_GROUND_9),
    REGULATED_GROUND_10(PrivateLandlordRegulatedGround.REGULATED_GROUND_10),
    REGULATED_GROUND_10A(PrivateLandlordRegulatedGround.REGULATED_GROUND_10A),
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
