package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class HeldPackTest {

    @Test
    @DisplayName("A held document is listed by its id and file name")
    void shouldListDocumentByIdAndFileName() {
        DocumentEntity document = DocumentEntity.builder().id(UUID.randomUUID()).fileName("Claim form.pdf").build();

        HeldPack heldPack = new HeldPack(HeldPackType.CLAIM, document);

        assertThat(heldPack.code()).isEqualTo(document.getId().toString());
        assertThat(heldPack.label()).isEqualTo("Claim form.pdf");
    }

    @Test
    @DisplayName("A pending Help with Fees counterclaim is listed by its id and the name its form will have")
    void shouldListPendingCounterClaimByIdAndFutureFormName() {
        PartyEntity firstDefendant = PartyEntity.builder().id(UUID.randomUUID()).build();
        PartyEntity secondDefendant = PartyEntity.builder().id(UUID.randomUUID()).build();
        ClaimEntity claim = ClaimEntity.builder()
            .claimParties(List.of(
                ClaimPartyEntity.builder().party(firstDefendant).role(PartyRole.DEFENDANT).rank(1).build(),
                ClaimPartyEntity.builder().party(secondDefendant).role(PartyRole.DEFENDANT).rank(2).build()))
            .build();
        CounterClaimEntity counterClaim = CounterClaimEntity.builder()
            .id(UUID.randomUUID())
            .pcsCase(PcsCaseEntity.builder().claims(List.of(claim)).build())
            .party(secondDefendant)
            .status(CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED)
            .hwfReferenceNumber("HWF-A1B-2C3")
            .build();

        HeldPack heldPack = HeldPack.pendingCounterClaim(counterClaim);

        assertThat(heldPack.type()).isEqualTo(HeldPackType.COUNTERCLAIM);
        assertThat(heldPack.document()).isNull();
        assertThat(heldPack.code()).isEqualTo("counterclaim:" + counterClaim.getId());
        assertThat(heldPack.label()).isEqualTo("Counterclaim - Defendant 2 (Help with Fees)");
    }
}
