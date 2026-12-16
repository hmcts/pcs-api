package uk.gov.hmcts.reform.pcs.ccd.service.form;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.util.PersonNames;

import java.util.Comparator;
import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.service.form.FormFieldFormatter.isPopulated;

/**
 * Party helpers shared by the claim-form and defence-form builders: name joining, the
 * {@link PartyEntity} to {@link Party} mapping used for case-name formatting, and rank-ordered
 * selection of a claim's parties by role.
 */
public final class PartyDisplayMapper {

    private PartyDisplayMapper() {
    }

    public static String displayName(Party party) {
        return displayName(party.getOrgName(), party.getFirstName(), party.getLastName());
    }

    /**
     * The organisation name when there is one, otherwise the first and last names joined.
     */
    public static String displayName(String orgName, String firstName, String lastName) {
        return isPopulated(orgName) ? orgName : PersonNames.joinName(firstName, lastName);
    }

    /**
     * Whether the recipient is a claimant on a claim made for a client, matched by party id.
     */
    public static boolean isClientClaimant(PcsCaseEntity pcsCase, PartyEntity recipient) {
        if (pcsCase.getClaims() == null || pcsCase.getClaims().isEmpty() || recipient.getId() == null) {
            return false;
        }
        ClaimEntity claim = pcsCase.getClaims().getFirst();
        return ClaimMadeFor.isForClient(claim.getClaimMadeFor())
            && partiesByRole(claim, PartyRole.CLAIMANT).stream()
                .anyMatch(claimant -> recipient.getId().equals(claimant.getId()));
    }

    /**
     * The firm's name when the recipient is a client claimant and the firm's name is stored, otherwise null.
     */
    public static String clientClaimantFirmName(PcsCaseEntity pcsCase, PartyEntity recipient) {
        if (!isClientClaimant(pcsCase, recipient)) {
            return null;
        }
        return StringUtils.trimToNull(pcsCase.getClaims().getFirst().getLegalRepOrganisationName());
    }

    public static List<Party> toDomainParties(List<PartyEntity> parties) {
        return parties.stream().map(PartyDisplayMapper::toDomainParty).toList();
    }

    public static Party toDomainParty(PartyEntity party) {
        return Party.builder()
            .firstName(party.getFirstName())
            .lastName(party.getLastName())
            .orgName(party.getOrgName())
            .nameKnown(party.getNameKnown())
            .build();
    }

    public static List<PartyEntity> partiesByRole(ClaimEntity claim, PartyRole role) {
        if (claim.getClaimParties() == null) {
            return List.of();
        }
        return claim.getClaimParties().stream()
            .filter(claimParty -> claimParty.getRole() == role)
            .sorted(Comparator.comparingInt(ClaimPartyEntity::getRank))
            .map(ClaimPartyEntity::getParty)
            .filter(PartyDisplayMapper::isActive)
            .toList();
    }

    /**
     * The claimants a pack is posted to. A firm acting for a client represents every claimant at one service address,
     * so it gets one pack, addressed to the first claimant, not one per co-owner.
     */
    public static List<PartyEntity> postalClaimants(ClaimEntity claim) {
        List<PartyEntity> claimants = partiesByRole(claim, PartyRole.CLAIMANT);
        if (ClaimMadeFor.isForClient(claim.getClaimMadeFor()) && claimants.size() > 1) {
            return claimants.subList(0, 1);
        }
        return claimants;
    }

    private static boolean isActive(PartyEntity party) {
        return party != null && !party.isRemoved();
    }
}
