package uk.gov.hmcts.reform.pcs.ccd.domain.grounds;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

/**
 * The discretionary assured tenancy grounds Manage Case offers a private landlord in addition to the rent arrears
 * grounds, so without grounds 10 and 11.
 */
@AllArgsConstructor
@Getter
public enum PrivateLandlordAssuredAdditionalDiscretionaryGround
    implements HasLabel, PrivateLandlordAssuredGroundOption {

    GROUND_9(PrivateLandlordAssuredGround.GROUND_9),
    GROUND_12(PrivateLandlordAssuredGround.GROUND_12),
    GROUND_13(PrivateLandlordAssuredGround.GROUND_13),
    GROUND_14(PrivateLandlordAssuredGround.GROUND_14),
    GROUND_14A(PrivateLandlordAssuredGround.GROUND_14A),
    GROUND_14ZA(PrivateLandlordAssuredGround.GROUND_14ZA),
    GROUND_15(PrivateLandlordAssuredGround.GROUND_15),
    GROUND_17(PrivateLandlordAssuredGround.GROUND_17),
    GROUND_18(PrivateLandlordAssuredGround.GROUND_18);

    private final PrivateLandlordAssuredGround ground;

    @Override
    public String getLabel() {
        return ground.getLegalRepLabel();
    }

}
