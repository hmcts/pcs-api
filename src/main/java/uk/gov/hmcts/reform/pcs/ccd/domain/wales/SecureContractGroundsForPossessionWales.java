package uk.gov.hmcts.reform.pcs.ccd.domain.wales;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.FieldType;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession.OTHER_GROUNDS_DETAILS_LABEL;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.UpperCamelCaseStrategy.class)
public class SecureContractGroundsForPossessionWales {
    @CCD(
        label = "Discretionary grounds",
        hint = "Select all that apply",
        typeOverride = FieldType.MultiSelectList,
        typeParameterOverride = "SecureContractDiscretionaryGroundsWales"
    )
    private Set<SecureContractDiscretionaryGroundsWales> discretionaryGrounds;

    @CCD(
        label = "Discretionary grounds",
        hint = "Select all that apply",
        searchable = false,
        typeOverride = FieldType.MultiSelectList,
        typeParameterOverride = "PrivateLandlordDiscretionaryGroundWales"
    )
    private Set<PrivateLandlordDiscretionaryGroundWales> privateLandlordDiscretionaryGrounds;

    @CCD(
        label = OTHER_GROUNDS_DETAILS_LABEL,
        hint = "You can enter up to 500 characters",
        searchable = false,
        typeOverride = FieldType.TextArea
    )
    private String privateLandlordOtherGroundsDetails;

    @CCD(
        label = "Mandatory grounds",
        hint = "Select all that apply",
        typeOverride = FieldType.MultiSelectList,
        typeParameterOverride = "SecureContractMandatoryGroundsWales"
    )
    private Set<SecureContractMandatoryGroundsWales> mandatoryGrounds;

    @CCD(
        label = "Estate management grounds",
        typeOverride = FieldType.MultiSelectList,
        typeParameterOverride = "EstateManagementGroundsWales"
    )
    private Set<EstateManagementGroundsWales> estateManagementGrounds;

    /**
     * The discretionary grounds chosen. A private landlord chooses them from a list with "Others", so they are
     * read from that list when it was answered.
     */
    @JsonIgnore
    public Set<SecureContractDiscretionaryGroundsWales> chosenDiscretionaryGrounds() {
        if (privateLandlordDiscretionaryGrounds == null) {
            return Objects.requireNonNullElse(discretionaryGrounds, Set.of());
        }
        return privateLandlordDiscretionaryGrounds.stream()
            .filter(ground -> !ground.isOthers())
            .map(ground -> SecureContractDiscretionaryGroundsWales.valueOf(ground.name()))
            .collect(Collectors.toCollection(() -> EnumSet.noneOf(SecureContractDiscretionaryGroundsWales.class)));
    }

    @JsonIgnore
    public boolean hasPrivateLandlordOthers() {
        return privateLandlordDiscretionaryGrounds != null
            && privateLandlordDiscretionaryGrounds.contains(PrivateLandlordDiscretionaryGroundWales.OTHERS);
    }
}
