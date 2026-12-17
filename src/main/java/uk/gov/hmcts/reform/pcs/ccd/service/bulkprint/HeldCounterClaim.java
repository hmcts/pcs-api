package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * A counterclaim held while court staff check its Help with Fees. It has no form yet, so it is listed by its id and
 * the file name its form will have, named as the generator names it.
 */
public record HeldCounterClaim(CounterClaimEntity counterClaim, String formFileName) implements HeldPack {

    static final String CODE_PREFIX = "counterclaim:";
    static final String HELP_WITH_FEES_SUFFIX = " (Help with Fees)";

    @Override
    public HeldPackType type() {
        return HeldPackType.COUNTERCLAIM;
    }

    @Override
    public String code() {
        return CODE_PREFIX + counterClaim.getId();
    }

    @Override
    public String label() {
        return HeldPack.withoutPdfExtension(formFileName) + HELP_WITH_FEES_SUFFIX;
    }

    // Its form will be filed under statements of case, so it sorts with them.
    @Override
    public String categoryId() {
        return CaseFileCategory.STATEMENTS_OF_CASE.getId();
    }

    @Override
    public Instant submittedDate() {
        LocalDateTime submitted = counterClaim.getClaimSubmittedDate();
        return submitted == null ? null : submitted.toInstant(ZoneOffset.UTC);
    }
}
