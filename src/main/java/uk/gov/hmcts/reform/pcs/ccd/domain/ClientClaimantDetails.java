package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.FieldType;
import uk.gov.hmcts.reform.pcs.ccd.util.PersonNames;

import java.util.Optional;

import static org.apache.commons.lang3.StringUtils.isNotBlank;

/**
 * The claimant a legal representative names when making the claim for a client, rather than for their own
 * organisation.
 */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ClientClaimantDetails {

    @CCD(
        label = "Claimant name",
        typeOverride = FieldType.FixedRadioList,
        typeParameterOverride = "ClientClaimantType"
    )
    private ClientClaimantType clientClaimantType;

    @CCD(
        label = "First name",
        showCondition = "clientClaimantType=\"INDIVIDUAL\"",
        max = 60
    )
    private String firstName;

    @CCD(
        label = "Last name",
        showCondition = "clientClaimantType=\"INDIVIDUAL\"",
        max = 60
    )
    private String lastName;

    @CCD(
        label = "Organisation – enter name of organisation",
        showCondition = "clientClaimantType=\"ORGANISATION\"",
        typeOverride = FieldType.Text,
        max = 60
    )
    private String organisationName;

    @CCD(label = """
        <h2 class="govuk-heading-m">Address (registered address)</h2>
        <p class="govuk-body">
        Enter the claimant’s registered address.<br>
        This address will not be used for serving documents.
        </p>
        """, typeOverride = FieldType.Label)
    private String addressSectionLabel;

    @CCD(label = "Registered address")
    private AddressUK registeredAddress;

    public static Optional<ClientClaimantDetails> forClient(PCSCase pcsCase) {
        ClaimMadeFor claimMadeFor = pcsCase.getClaimMadeFor();
        if (!ClaimMadeFor.isForClient(claimMadeFor)) {
            return Optional.empty();
        }
        return Optional.ofNullable(pcsCase.getClientClaimantDetails()).filter(ClientClaimantDetails::hasName);
    }

    /**
     * The claimant name for the type chosen, or an empty string when there is no type or no name entered.
     */
    public String displayName() {
        if (clientClaimantType == ClientClaimantType.ORGANISATION) {
            return organisationName == null ? "" : organisationName.trim();
        }
        if (clientClaimantType == ClientClaimantType.INDIVIDUAL) {
            return PersonNames.joinName(firstName, lastName);
        }
        return "";
    }

    public boolean hasName() {
        return isNotBlank(displayName());
    }

}
