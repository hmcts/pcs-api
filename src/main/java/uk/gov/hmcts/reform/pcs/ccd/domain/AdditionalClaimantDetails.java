package uk.gov.hmcts.reform.pcs.ccd.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.FieldType;
import uk.gov.hmcts.reform.pcs.ccd.util.PersonNames;

/**
 * Another claimant a legal representative names on a private landlord's claim, such as a co-owner of the property.
 * The firm is the contact for every claimant, so no contact details are asked for.
 */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdditionalClaimantDetails {

    @CCD(
        label = "Is the claimant an individual or a registered company?",
        typeOverride = FieldType.FixedRadioList,
        typeParameterOverride = "AdditionalClaimantType"
    )
    private AdditionalClaimantType claimantType;

    @CCD(
        label = "First name",
        showCondition = "claimantType=\"INDIVIDUAL\"",
        max = 60
    )
    private String firstName;

    @CCD(
        label = "Last name",
        showCondition = "claimantType=\"INDIVIDUAL\"",
        max = 60
    )
    private String lastName;

    @CCD(
        label = "Company or organisation’s name",
        showCondition = "claimantType=\"ORGANISATION\"",
        typeOverride = FieldType.Text,
        max = 60
    )
    private String organisationName;

    @CCD(label = "What is their address?")
    private AddressUK address;

    @JsonIgnore
    public String displayName() {
        if (claimantType == AdditionalClaimantType.ORGANISATION) {
            return organisationName == null ? "" : organisationName.trim();
        }
        if (claimantType == AdditionalClaimantType.INDIVIDUAL) {
            return PersonNames.joinName(firstName, lastName);
        }
        return "";
    }

}
