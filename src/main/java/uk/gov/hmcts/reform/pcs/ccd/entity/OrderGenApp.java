package uk.gov.hmcts.reform.pcs.ccd.entity;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.GenAppDecision;

/**
 * What an issued order says about a general application: whether it disposes of it or lists it for a hearing, none
 * if it does not deal with it; and whether court staff said it finally resolves the application, unknown if they
 * were not asked.
 */
@Embeddable
public record OrderGenApp(@Enumerated(EnumType.STRING) GenAppDecision decision, Boolean finallyResolves) {
}
