package uk.gov.hmcts.reform.pcs.ccd.entity;

import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ClaimOutcome;

/**
 * What an issued order says about a claim: what it decides, none if it makes no order on the claim; whether court
 * staff said it finally resolves the claim, unknown if they were not asked; and their answer on transfer of
 * enforcement to the High Court, which they give only for an order for outright possession.
 */
@Embeddable
public record OrderClaim(@Embedded ClaimOutcome outcome, Boolean finallyResolves, Boolean enforcementTransferred) {
}
