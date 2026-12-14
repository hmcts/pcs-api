package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;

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
        CounterClaimEntity counterClaim = CounterClaimEntity.builder()
            .id(UUID.randomUUID())
            .status(CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED)
            .hwfReferenceNumber("HWF-A1B-2C3")
            .build();

        HeldPack heldPack = HeldPack.pendingCounterClaim(counterClaim, "Counterclaim CC1 - Defendant 2.pdf");

        assertThat(heldPack.type()).isEqualTo(HeldPackType.COUNTERCLAIM);
        assertThat(heldPack.document()).isNull();
        assertThat(heldPack.code()).isEqualTo("counterclaim:" + counterClaim.getId());
        assertThat(heldPack.label()).isEqualTo("Counterclaim CC1 - Defendant 2.pdf (Help with Fees)");
    }
}
