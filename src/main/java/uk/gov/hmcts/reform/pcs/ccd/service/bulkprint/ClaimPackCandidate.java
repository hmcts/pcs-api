package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * One envelope to post: the recipient and the ordered pack documents. The coversheet is prepended at send time.
 * A bilingual pack carries the Welsh access-code letter and is posted with the Welsh blank forms.
 * {@code evidenceIds} are the documents that are the claimant's supporting evidence rather than the pack itself.
 */
public record ClaimPackCandidate(PartyRole recipientType, PartyEntity party, List<DocumentEntity> documents,
                                 boolean bilingual, Set<UUID> evidenceIds) {

    public ClaimPackCandidate {
        evidenceIds = evidenceIds == null ? Set.of() : Set.copyOf(evidenceIds);
    }

    public ClaimPackCandidate(PartyRole recipientType, PartyEntity party, List<DocumentEntity> documents,
                              boolean bilingual) {
        this(recipientType, party, documents, bilingual, Set.of());
    }

    public ClaimPackCandidate(PartyRole recipientType, PartyEntity party, List<DocumentEntity> documents) {
        this(recipientType, party, documents, false);
    }
}
