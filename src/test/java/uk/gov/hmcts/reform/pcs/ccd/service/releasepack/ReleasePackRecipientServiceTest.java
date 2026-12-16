package uk.gov.hmcts.reform.pcs.ccd.service.releasepack;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackSlots;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackSlotFields.MAX_PACKS;

class ReleasePackRecipientServiceTest {

    private final ReleasePackRecipientService service = new ReleasePackRecipientService(mock(PartyService.class,
        invocation -> {
            PartyEntity party = invocation.getArgument(0);
            return party.getOrgName() != null ? party.getOrgName() : party.getFirstName() + " " + party.getLastName();
        }));

    private static final DynamicStringListElement CLAIM_PACK = pack("claim", "Claim pack");
    private static final DynamicStringListElement GA_PACK = pack("ga", "General application (GA2)");
    private static final DynamicStringListElement CC_PACK = pack("cc", "Counterclaim (CC1)");
    private static final List<DynamicStringListElement> HELD_PACKS = List.of(CLAIM_PACK, GA_PACK, CC_PACK);

    @Test
    void shouldListEveryActivePartyByRoleWithNameAndRole() {
        PartyEntity claimant = PartyEntity.builder().id(UUID.randomUUID()).orgName("Treetops Housing").build();
        PartyEntity secondDefendant = person("Jane", "Wright");
        PartyEntity firstDefendant = person("Billy", "Wright");
        PartyEntity removedDefendant = person("Gone", "Away");
        removedDefendant.setRemoved(true);
        PartyEntity mortgagee = PartyEntity.builder().id(UUID.randomUUID()).orgName("Big Bank").build();
        PartyEntity litigationFriend = person("Lita", "Friend");

        ClaimEntity claim = ClaimEntity.builder().claimParties(new ArrayList<>(List.of(
            claimParty(litigationFriend, PartyRole.LITIGATION_FRIEND, 1),
            claimParty(secondDefendant, PartyRole.DEFENDANT, 2),
            claimParty(mortgagee, PartyRole.UNDERLESSEE_OR_MORTGAGEE, 1),
            claimParty(removedDefendant, PartyRole.DEFENDANT, 3),
            claimParty(firstDefendant, PartyRole.DEFENDANT, 1),
            claimParty(claimant, PartyRole.CLAIMANT, 1)
        ))).build();

        List<DynamicStringListElement> recipients = service.recipients(claim);

        assertThat(recipients).extracting(DynamicStringListElement::getLabel).containsExactly(
            "Treetops Housing (Claimant)",
            "Billy Wright (Defendant)",
            "Jane Wright (Defendant)",
            "Big Bank (Underlessee or mortgagee)",
            "Lita Friend (Litigation friend)");
        assertThat(recipients.getFirst().getCode()).isEqualTo(claimant.getId().toString());
    }

    @Test
    void shouldHaveNoRecipientsWithoutAClaim() {
        assertThat(service.recipients(null)).isEmpty();
    }

    @Test
    void shouldGiveEachHeldPackItsOwnSlotWithEveryRecipientSelectedForChosenPacks() {
        List<DynamicStringListElement> recipients = List.of(pack("p1", "Treetops Housing (Claimant)"),
                                                            pack("p2", "Billy Wright (Defendant)"));

        ReleasePackSlots slots = service.slots(HELD_PACKS, List.of(CLAIM_PACK, CC_PACK), null, recipients);

        assertThat(slots.getPack1Code()).isEqualTo("claim");
        assertThat(slots.getPack1Name()).isEqualTo("Claim pack");
        assertThat(slots.getPack1Recipients().getValue()).isEqualTo(recipients);
        assertThat(slots.getPack1Recipients().getListItems()).isEqualTo(recipients);
        assertThat(slots.getPack2Name()).isEmpty();
        assertThat(slots.getPack2Recipients()).isNull();
        assertThat(slots.getPack3Code()).isEqualTo("cc");
        assertThat(slots.getPack3Name()).isEqualTo("Counterclaim (CC1)");
        assertThat(slots.getPack3Recipients().getValue()).isEqualTo(recipients);
        assertThat(slots.getPack4Name()).isNull();
    }

    @Test
    void shouldLeaveRecipientsAloneForPacksAlreadyInTheirSlot() {
        List<DynamicStringListElement> recipients = List.of(pack("p1", "Treetops Housing (Claimant)"));
        ReleasePackSlots existing = new ReleasePackSlots();
        existing.setSlot(0, "claim", "Claim pack", null);
        existing.setSlot(1, "", "", null);

        ReleasePackSlots slots = service.slots(HELD_PACKS, List.of(CLAIM_PACK, GA_PACK), existing, recipients);

        assertThat(slots.getPack1Name()).isEqualTo("Claim pack");
        assertThat(slots.getPack1Recipients()).isNull();
        assertThat(slots.getPack2Name()).isEqualTo("General application (GA2)");
        assertThat(slots.getPack2Recipients().getValue()).isEqualTo(recipients);
    }

    @Test
    void shouldHideTheSlotOfAPackNoLongerChosen() {
        ReleasePackSlots existing = new ReleasePackSlots();
        existing.setSlot(0, "claim", "Claim pack", null);
        existing.setSlot(1, "ga", "General application (GA2)", null);

        ReleasePackSlots slots = service.slots(HELD_PACKS, List.of(CLAIM_PACK), existing, List.of());

        assertThat(slots.getPack1Recipients()).isNull();
        assertThat(slots.getPack2Code()).isEmpty();
        assertThat(slots.getPack2Name()).isEmpty();
    }

    @Test
    void shouldOnlyFitPacksWithinTheSlots() {
        List<DynamicStringListElement> held = IntStream.rangeClosed(1, MAX_PACKS + 1)
            .mapToObj(number -> pack("pack" + number, "Pack " + number))
            .toList();

        assertThat(service.fitsInSlots(held, List.of(held.get(MAX_PACKS - 1)))).isTrue();
        assertThat(service.fitsInSlots(held, List.of(held.getFirst(), held.get(MAX_PACKS)))).isFalse();
        assertThat(service.fitsInSlots(held, null)).isTrue();
    }

    @Test
    void shouldFillNoMoreSlotsThanThereAre() {
        List<DynamicStringListElement> held = IntStream.rangeClosed(1, MAX_PACKS + 1)
            .mapToObj(number -> pack("pack" + number, "Pack " + number))
            .toList();

        ReleasePackSlots slots = service.slots(held, held, null, List.of());

        assertThat(slots.packName(MAX_PACKS - 1)).isEqualTo("Pack " + MAX_PACKS);
    }

    private static DynamicStringListElement pack(String code, String label) {
        return DynamicStringListElement.builder().code(code).label(label).build();
    }

    private static PartyEntity person(String firstName, String lastName) {
        return PartyEntity.builder().id(UUID.randomUUID()).firstName(firstName).lastName(lastName).build();
    }

    private static ClaimPartyEntity claimParty(PartyEntity party, PartyRole role, int rank) {
        return ClaimPartyEntity.builder().party(party).role(role).rank(rank).build();
    }
}
