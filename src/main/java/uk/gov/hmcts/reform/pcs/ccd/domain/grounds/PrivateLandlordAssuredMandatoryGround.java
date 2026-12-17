package uk.gov.hmcts.reform.pcs.ccd.domain.grounds;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

/**
 * The mandatory assured tenancy grounds Manage Case offers a private landlord when the claim
 * is not for rent arrears.
 */
@AllArgsConstructor
@Getter
public enum PrivateLandlordAssuredMandatoryGround
    implements HasLabel, PrivateLandlordAssuredGroundOption {

    GROUND_1(PrivateLandlordAssuredGround.GROUND_1),
    GROUND_1A(PrivateLandlordAssuredGround.GROUND_1A),
    GROUND_1B(PrivateLandlordAssuredGround.GROUND_1B),
    GROUND_2(PrivateLandlordAssuredGround.GROUND_2),
    GROUND_2ZA(PrivateLandlordAssuredGround.GROUND_2ZA),
    GROUND_2ZB(PrivateLandlordAssuredGround.GROUND_2ZB),
    GROUND_2ZC(PrivateLandlordAssuredGround.GROUND_2ZC),
    GROUND_2ZD(PrivateLandlordAssuredGround.GROUND_2ZD),
    GROUND_4(PrivateLandlordAssuredGround.GROUND_4),
    GROUND_4A(PrivateLandlordAssuredGround.GROUND_4A),
    GROUND_5(PrivateLandlordAssuredGround.GROUND_5),
    GROUND_5A(PrivateLandlordAssuredGround.GROUND_5A),
    GROUND_5B(PrivateLandlordAssuredGround.GROUND_5B),
    GROUND_5C(PrivateLandlordAssuredGround.GROUND_5C),
    GROUND_5D(PrivateLandlordAssuredGround.GROUND_5D),
    GROUND_5E(PrivateLandlordAssuredGround.GROUND_5E),
    GROUND_5F(PrivateLandlordAssuredGround.GROUND_5F),
    GROUND_5G(PrivateLandlordAssuredGround.GROUND_5G),
    GROUND_5H(PrivateLandlordAssuredGround.GROUND_5H),
    GROUND_6(PrivateLandlordAssuredGround.GROUND_6),
    GROUND_6A(PrivateLandlordAssuredGround.GROUND_6A),
    GROUND_6B(PrivateLandlordAssuredGround.GROUND_6B),
    GROUND_7(PrivateLandlordAssuredGround.GROUND_7),
    GROUND_7A(PrivateLandlordAssuredGround.GROUND_7A),
    GROUND_7B(PrivateLandlordAssuredGround.GROUND_7B),
    GROUND_8(PrivateLandlordAssuredGround.GROUND_8);

    private final PrivateLandlordAssuredGround ground;

    @Override
    public String getLabel() {
        return ground.getLegalRepLabel();
    }

}
