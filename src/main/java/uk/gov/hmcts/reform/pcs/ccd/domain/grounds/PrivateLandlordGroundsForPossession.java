package uk.gov.hmcts.reform.pcs.ccd.domain.grounds;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;

import java.util.Collection;
import java.util.Set;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.MultiSelectList;
import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;

/**
 * The grounds a legal representative chooses for a private landlord's assured or regulated tenancy in England.
 * Social landlords keep their own assured grounds lists (DEC-075).
 */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.UpperCamelCaseStrategy.class)
public class PrivateLandlordGroundsForPossession {

    public static final String OTHER_GROUNDS_DETAILS_LABEL = "Give details of your other grounds for possession";

    private static final String SELECT_ALL_HINT = "Select all that you allege apply";
    private static final String OTHER_GROUNDS_DETAILS_HINT = "You can enter up to 500 characters";

    @CCD(
        searchable = false,
        label = "Mandatory grounds",
        hint = SELECT_ALL_HINT,
        typeOverride = MultiSelectList,
        typeParameterOverride = "PrivateLandlordAssuredAdditionalMandatoryGround"
    )
    private Set<PrivateLandlordAssuredAdditionalMandatoryGround> additionalMandatoryGrounds;

    @CCD(
        searchable = false,
        label = "Discretionary grounds",
        hint = SELECT_ALL_HINT,
        typeOverride = MultiSelectList,
        typeParameterOverride = "PrivateLandlordAssuredAdditionalDiscretionaryGround"
    )
    private Set<PrivateLandlordAssuredAdditionalDiscretionaryGround> additionalDiscretionaryGrounds;

    @CCD(
        searchable = false,
        label = "Additional grounds",
        hint = SELECT_ALL_HINT,
        typeOverride = MultiSelectList,
        typeParameterOverride = "AssuredAdditionalOtherGround"
    )
    private Set<AssuredAdditionalOtherGround> additionalOtherGround;

    @CCD(
        searchable = false,
        label = OTHER_GROUNDS_DETAILS_LABEL,
        hint = OTHER_GROUNDS_DETAILS_HINT,
        typeOverride = TextArea
    )
    private String additionalOtherGroundDescription;

    @CCD(
        searchable = false,
        label = "Mandatory grounds",
        hint = SELECT_ALL_HINT,
        typeOverride = MultiSelectList,
        typeParameterOverride = "PrivateLandlordAssuredMandatoryGround"
    )
    private Set<PrivateLandlordAssuredMandatoryGround> noArrearsMandatoryGrounds;

    @CCD(
        searchable = false,
        label = "Discretionary grounds",
        hint = SELECT_ALL_HINT,
        typeOverride = MultiSelectList,
        typeParameterOverride = "PrivateLandlordAssuredDiscretionaryGround"
    )
    private Set<PrivateLandlordAssuredDiscretionaryGround> noArrearsDiscretionaryGrounds;

    @CCD(
        searchable = false,
        label = "Additional grounds",
        hint = SELECT_ALL_HINT,
        typeOverride = MultiSelectList,
        typeParameterOverride = "AssuredAdditionalOtherGround"
    )
    private Set<AssuredAdditionalOtherGround> noArrearsOtherGround;

    @CCD(
        searchable = false,
        label = OTHER_GROUNDS_DETAILS_LABEL,
        hint = OTHER_GROUNDS_DETAILS_HINT,
        typeOverride = TextArea
    )
    private String noArrearsOtherGroundDescription;

    @CCD(searchable = false)
    private YesOrNo showAssuredReasonsPage;

    @CCD(
        searchable = false,
        label = "Mandatory grounds",
        hint = SELECT_ALL_HINT,
        typeOverride = MultiSelectList,
        typeParameterOverride = "PrivateLandlordRegulatedMandatoryGround"
    )
    private Set<PrivateLandlordRegulatedMandatoryGround> regulatedMandatoryGrounds;

    @CCD(
        searchable = false,
        label = "Discretionary grounds",
        hint = SELECT_ALL_HINT,
        typeOverride = MultiSelectList,
        typeParameterOverride = "PrivateLandlordRegulatedDiscretionaryGround"
    )
    private Set<PrivateLandlordRegulatedDiscretionaryGround> regulatedDiscretionaryGrounds;

    @CCD(
        searchable = false,
        label = OTHER_GROUNDS_DETAILS_LABEL,
        hint = OTHER_GROUNDS_DETAILS_HINT,
        typeOverride = TextArea
    )
    private String regulatedOtherGroundDescription;

    @CCD(
        searchable = false,
        label = "Are you claiming possession because you’re owed rent?",
        hint = "This is known as ‘rent arrears’."
    )
    private VerticalYesNo regulatedOwedRent;

    @CCD(searchable = false)
    private YesOrNo showRegulatedReasonsPage;

    /**
     * Whether Ground 1 of a regulated tenancy is chosen.
     */
    @JsonIgnore
    public boolean hasRegulatedGround1() {
        return contains(regulatedDiscretionaryGrounds, PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_1);
    }

    @JsonIgnore
    public boolean hasRegulatedOthers() {
        return contains(regulatedMandatoryGrounds, PrivateLandlordRegulatedMandatoryGround.OTHERS)
            || contains(regulatedDiscretionaryGrounds, PrivateLandlordRegulatedDiscretionaryGround.OTHERS);
    }

    private static <T> boolean contains(Collection<T> values, T value) {
        return values != null && values.contains(value);
    }

}
