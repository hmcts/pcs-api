package uk.gov.hmcts.reform.pcs.ccd.service.form;

import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;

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

    public static String joinName(String firstName, String lastName) {
        boolean hasFirst = isPopulated(firstName);
        boolean hasLast = isPopulated(lastName);
        return (hasFirst ? firstName : "") + (hasFirst && hasLast ? " " : "") + (hasLast ? lastName : "");
    }

    public static String displayName(Party party) {
        return displayName(party.getOrgName(), party.getFirstName(), party.getLastName());
    }

    /**
     * The organisation name when there is one, otherwise the first and last names joined.
     */
    public static String displayName(String orgName, String firstName, String lastName) {
        return isPopulated(orgName) ? orgName : joinName(firstName, lastName);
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

    private static boolean isActive(PartyEntity party) {
        return party != null && !party.isRemoved();
    }
}
