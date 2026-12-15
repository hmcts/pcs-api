package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class HeldCounterClaimTest {

    @Test
    @DisplayName("A pending Help with Fees counterclaim is listed by its id and the name its form will have")
    void shouldListPendingCounterClaimByIdAndFutureFormName() {
        CounterClaimEntity counterClaim = counterClaim(LocalDateTime.of(2026, 10, 29, 12, 0));

        HeldCounterClaim heldCounterClaim = new HeldCounterClaim(counterClaim, "Counterclaim CC1 - Defendant 2.pdf");

        assertThat(heldCounterClaim.type()).isEqualTo(HeldPackType.COUNTERCLAIM);
        assertThat(heldCounterClaim.code()).isEqualTo("counterclaim:" + counterClaim.getId());
        assertThat(heldCounterClaim.label()).isEqualTo("Counterclaim CC1 - Defendant 2.pdf (Help with Fees)");
    }

    @Test
    @DisplayName("A pending counterclaim sorts with statements of case, by the date it was submitted")
    void shouldSortWithStatementsOfCaseBySubmittedDate() {
        HeldCounterClaim heldCounterClaim =
            new HeldCounterClaim(counterClaim(LocalDateTime.of(2026, 10, 29, 12, 0)), "Counterclaim.pdf");

        assertThat(heldCounterClaim.categoryId()).isEqualTo(CaseFileCategory.STATEMENTS_OF_CASE.getId());
        assertThat(heldCounterClaim.submittedDate()).isEqualTo(Instant.parse("2026-10-29T12:00:00Z"));
    }

    @Test
    @DisplayName("A pending counterclaim with no submitted date has none to sort by")
    void shouldHaveNoSubmittedDateWhenCounterClaimHasNone() {
        HeldCounterClaim heldCounterClaim = new HeldCounterClaim(counterClaim(null), "Counterclaim.pdf");

        assertThat(heldCounterClaim.submittedDate()).isNull();
    }

    private static CounterClaimEntity counterClaim(LocalDateTime submitted) {
        return CounterClaimEntity.builder()
            .id(UUID.randomUUID())
            .status(CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED)
            .hwfReferenceNumber("HWF-A1B-2C3")
            .claimSubmittedDate(submitted)
            .build();
    }
}
