package uk.gov.hmcts.reform.pcs.ccd.entity.party;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class ClaimPartyEntityTest {

    @ParameterizedTest
    @CsvSource({"CLAI, CLAIMANT", "DEFE, DEFENDANT", "LIFR, LITIGATION_FRIEND"})
    void shouldReadTheRoleFromTheEntityRoleCodeKey(String key, PartyRole expectedRole) {
        // The legacy column says otherwise, so this proves the key wins
        ClaimPartyEntity claimParty = claimParty(key, PartyRole.UNDERLESSEE_OR_MORTGAGEE);

        assertThat(claimParty.getRole()).isEqualTo(expectedRole);
    }

    @Test
    void shouldFallBackToTheLegacyRoleWhenThePartyHasNoKey() {
        ClaimPartyEntity claimParty = claimParty(null, PartyRole.DEFENDANT);

        assertThat(claimParty.getRole()).isEqualTo(PartyRole.DEFENDANT);
    }

    @Test
    void shouldFallBackToTheLegacyRoleForAnUnderlesseeOrMortgagee() {
        // This role has no MRD key, so the party never has one
        ClaimPartyEntity claimParty = claimParty(null, PartyRole.UNDERLESSEE_OR_MORTGAGEE);

        assertThat(claimParty.getRole()).isEqualTo(PartyRole.UNDERLESSEE_OR_MORTGAGEE);
    }

    @Test
    void shouldFallBackToTheLegacyRoleWhenTheKeyIsUnknown() {
        ClaimPartyEntity claimParty = claimParty("UNKNOWN", PartyRole.CLAIMANT);

        assertThat(claimParty.getRole()).isEqualTo(PartyRole.CLAIMANT);
    }

    @Test
    void shouldUseTheLegacyRoleWhenThereIsNoParty() {
        ClaimPartyEntity claimParty = ClaimPartyEntity.builder().role(PartyRole.CLAIMANT).build();

        assertThat(claimParty.getRole()).isEqualTo(PartyRole.CLAIMANT);
    }

    private static ClaimPartyEntity claimParty(String entityRoleCodeKey, PartyRole legacyRole) {
        PartyEntity party = PartyEntity.builder().entityRoleCodeKey(entityRoleCodeKey).build();
        return ClaimPartyEntity.builder().party(party).role(legacyRole).build();
    }
}
