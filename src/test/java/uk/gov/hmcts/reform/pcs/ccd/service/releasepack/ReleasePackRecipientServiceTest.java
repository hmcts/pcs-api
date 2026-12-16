package uk.gov.hmcts.reform.pcs.ccd.service.releasepack;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackRecipients;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class ReleasePackRecipientServiceTest {

    private final ReleasePackRecipientService service = new ReleasePackRecipientService(mock(PartyService.class,
        invocation -> {
            PartyEntity party = invocation.getArgument(0);
            return party.getOrgName() != null ? party.getOrgName() : party.getFirstName() + " " + party.getLastName();
        }));

    private static final DynamicStringListElement CLAIM_PACK = pack("claim", "Claim pack");
    private static final DynamicStringListElement GA_PACK = pack("ga", "General application (GA2)");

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
    void shouldGiveEachSelectedPackASectionWithEveryRecipientSelected() {
        List<DynamicStringListElement> recipients = List.of(pack("p1", "Treetops Housing (Claimant)"),
                                                            pack("p2", "Billy Wright (Defendant)"));

        List<ListValue<ReleasePackRecipients>> sections =
            service.sections(List.of(CLAIM_PACK, GA_PACK), null, recipients);

        assertThat(sections).extracting(section -> section.getValue().getPackName())
            .containsExactly("Claim pack", "General application (GA2)");
        assertThat(sections).allSatisfy(section -> {
            assertThat(section.getValue().getRecipients().getValue()).isEqualTo(recipients);
            assertThat(section.getValue().getRecipients().getListItems()).isEqualTo(recipients);
        });
    }

    @Test
    void shouldKeepChosenRecipientsForPacksStillSelectedAndDropRemovedPacks() {
        DynamicStringListElement claimant = pack("p1", "Treetops Housing (Claimant)");
        DynamicStringListElement defendant = pack("p2", "Billy Wright (Defendant)");
        ReleasePackRecipients claimSection = ReleasePackRecipients.builder()
            .packCode("claim").packName("Claim pack")
            .recipients(DynamicMultiSelectStringList.builder()
                            .value(List.of(defendant)).listItems(List.of(claimant, defendant)).build())
            .build();
        ReleasePackRecipients removedSection = ReleasePackRecipients.builder().packCode("cc").packName("CC").build();

        List<ListValue<ReleasePackRecipients>> sections = service.sections(
            List.of(CLAIM_PACK, GA_PACK),
            List.of(ListValue.<ReleasePackRecipients>builder().value(removedSection).build(),
                    ListValue.<ReleasePackRecipients>builder().value(claimSection).build()),
            List.of(claimant, defendant));

        assertThat(sections).extracting(ListValue::getValue).extracting(ReleasePackRecipients::getPackCode)
            .containsExactly("claim", "ga");
        assertThat(sections.getFirst().getValue()).isSameAs(claimSection);
        assertThat(sections.get(1).getValue().getRecipients().getValue()).containsExactly(claimant, defendant);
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
