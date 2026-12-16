package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.Flags;
import uk.gov.hmcts.ccd.sdk.type.OrganisationPolicy;
import uk.gov.hmcts.reform.pcs.LegalRepresentative;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.ExternalCaseFlagAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.InternalCaseFlagAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.OrganisationPolicyAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;

import java.time.LocalDate;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Party {

    private String id;

    private Integer rank;

    private String idamId;

    private String firstName;

    private String lastName;

    private String orgName;

    private VerticalYesNo nameKnown;

    private String emailAddress;

    private AddressUK address;

    private AddressUK registeredAddress;

    private VerticalYesNo addressKnown;

    private VerticalYesNo addressSameAsProperty;

    private String phoneNumber;

    private VerticalYesNo phoneNumberProvided;

    private String textMessageNumber;
    @CCD(searchable = false)
    private String pcqId;

    private LocalDate dateOfBirth;

    private LegalRepresentative legalRepresentative;

    private String actingForPartyId;

    @CCD(
        access = {InternalCaseFlagAccess.class},
        label = "Party Flags",
        retainHiddenValue = true
    )
    private Flags defendantFlags;

    @CCD(
        access = {OrganisationPolicyAccess.class}
    )
    private OrganisationPolicy<UserRole> organisationPolicy;

    @CCD(
        access = {InternalCaseFlagAccess.class, ExternalCaseFlagAccess.class},
        label = "Party Flags (external)",
        retainHiddenValue = true
    )
    private Flags partyFlagsExternal;

}
