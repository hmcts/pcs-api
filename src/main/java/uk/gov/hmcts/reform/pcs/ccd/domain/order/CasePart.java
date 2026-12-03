package uk.gov.hmcts.reform.pcs.ccd.domain.order;

import java.util.UUID;

/**
 * A part of a case an order can finally resolve, by its kind and the id of its record: the case's main claim, one of
 * its general applications or counterclaims, or one of its enforcement applications.
 */
public record CasePart(Kind kind, UUID id) {

    public enum Kind {
        MAIN_CLAIM,
        GENERAL_APPLICATION,
        COUNTERCLAIM,
        ENFORCEMENT
    }
}
