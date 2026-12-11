package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.HasDraftVersion;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;

import java.util.List;
import java.util.Set;

@Builder(toBuilder = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CitizenPossessionClaim implements HasDraftVersion {

    private AddressUK propertyAddress;

    private CitizenClaimEligibility eligibility;

    private CitizenClaimClaimant claimant;

    private List<ListValue<CitizenClaimDefendant>> defendants;

    private VerticalYesNo additionalDefendants;

    // The claimants claiming alongside the claimant
    private List<ListValue<CitizenClaimAdditionalClaimant>> additionalClaimants;

    // Draft only: the frontend's record of the claimant confirming there are no more claimants
    private VerticalYesNo additionalClaimantsConfirmed;

    // Draft only: the frontend's record of the claimant confirming there are no more defendants
    private VerticalYesNo defendantsConfirmed;

    private CitizenClaimTenancy tenancy;

    private CitizenClaimGrounds grounds;

    private CitizenClaimNotice notice;

    private CitizenClaimRentArrears rentArrears;

    private CitizenClaimOtherInformation otherInformation;

    // Draft only: the sections whose check your answers page the claimant has continued from
    private Set<CitizenClaimSection> confirmedSections;

    // Version of the stored draft these answers were read from; a save or submit that echoes it is bound to it.
    private Long draftVersion;

    // Request only: the frontend sets it on a save the claimant made with Save for later. It is never stored.
    private VerticalYesNo saveForLater;

}
