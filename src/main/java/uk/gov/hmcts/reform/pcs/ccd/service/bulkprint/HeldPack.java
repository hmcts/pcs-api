package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;

import static uk.gov.hmcts.reform.pcs.ccd.service.counterclaimform.CounterClaimFormDocumentGenerator.expectedCounterClaimFormFilename;
import static uk.gov.hmcts.reform.pcs.ccd.service.counterclaimform.CounterClaimFormPersistenceService.defendantNumber;

/**
 * Something the bulk print sweep is holding back, and the kind of pack it would go out in. Usually a document; a
 * counterclaim waiting on Help with Fees has no form yet, so it is held as the counterclaim itself.
 */
public record HeldPack(HeldPackType type, DocumentEntity document, CounterClaimEntity pendingCounterClaim) {

    static final String PENDING_COUNTER_CLAIM_CODE_PREFIX = "counterclaim:";
    static final String HELP_WITH_FEES_SUFFIX = " (Help with Fees)";

    public HeldPack(HeldPackType type, DocumentEntity document) {
        this(type, document, null);
    }

    public static HeldPack pendingCounterClaim(CounterClaimEntity counterClaim) {
        return new HeldPack(HeldPackType.COUNTERCLAIM, null, counterClaim);
    }

    /** The option's code in the Release Pack list: the document id, or the counterclaim id with a prefix. */
    public String code() {
        return pendingCounterClaim == null
            ? document.getId().toString()
            : PENDING_COUNTER_CLAIM_CODE_PREFIX + pendingCounterClaim.getId();
    }

    /** The option's label: the document's file name, or the name the counterclaim's form will have. */
    public String label() {
        return pendingCounterClaim == null
            ? document.getFileName()
            : expectedCounterClaimFormFilename(defendantNumber(pendingCounterClaim)) + HELP_WITH_FEES_SUFFIX;
    }
}
