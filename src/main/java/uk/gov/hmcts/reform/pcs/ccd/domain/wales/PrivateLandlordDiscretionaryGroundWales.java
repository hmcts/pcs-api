package uk.gov.hmcts.reform.pcs.ccd.domain.wales;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

/**
 * The discretionary grounds a private landlord is offered on a standard or secure contract: the social landlords'
 * list and "Others", whose details are given in their own field.
 */
@AllArgsConstructor
@Getter
public enum PrivateLandlordDiscretionaryGroundWales implements HasLabel {

    RENT_ARREARS_S157(DiscretionaryGroundWales.RENT_ARREARS_S157.getLabel()),
    ANTISOCIAL_BEHAVIOUR_S157(DiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157.getLabel()),
    OTHER_BREACH_OF_CONTRACT_S157(DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157.getLabel()),
    ESTATE_MANAGEMENT_GROUNDS_S160(DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160.getLabel()),
    OTHERS("Others");

    private final String label;

    public boolean isOthers() {
        return this == OTHERS;
    }

}
