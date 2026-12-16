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

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;

/**
 * Another claimant named on a private landlord's claim, such as a co-owner of the property. On a legal
 * representative's claim the firm is the contact for every claimant, so the contact details are only asked for when
 * the landlord makes the claim themselves.
 */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdditionalClaimantDetails implements ClaimantContactDetails {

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

    @CCD(label = "Email address", showCondition = NEVER_SHOW)
    private String emailAddress;

    @CCD(label = "Can we call them?", showCondition = NEVER_SHOW)
    private VerticalYesNo contactByPhone;

    @CCD(label = "Phone number", showCondition = NEVER_SHOW)
    private String phoneNumber;

    @CCD(label = "Can we text them?", showCondition = NEVER_SHOW)
    private VerticalYesNo contactByText;

    @CCD(label = "Text message number", showCondition = NEVER_SHOW)
    private String textMessageNumber;

    @Override
    @JsonIgnore
    public boolean isOrganisation() {
        return claimantType == AdditionalClaimantType.ORGANISATION;
    }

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
