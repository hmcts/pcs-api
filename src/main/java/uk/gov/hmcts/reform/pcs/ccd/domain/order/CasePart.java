package uk.gov.hmcts.reform.pcs.ccd.domain.order;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.util.UUID;

/**
 * A part of a case an order can finally resolve, by its kind and the id of its record: the case's main claim, one of
 * its general applications or counterclaims, or an enforcement application on its claim.
 */
@Embeddable
public record CasePart(@Enumerated(EnumType.STRING) Kind kind, @Column(name = "part_id") UUID id) {

    public enum Kind {
        MAIN_CLAIM,
        GENERAL_APPLICATION,
        COUNTERCLAIM,
        ENFORCEMENT
    }
}
