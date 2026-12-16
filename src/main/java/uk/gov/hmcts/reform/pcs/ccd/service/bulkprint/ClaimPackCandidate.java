package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;

import java.util.List;

/**
 * One envelope to post: the recipient and the ordered pack documents. The coversheet is prepended at send time.
 * A bilingual pack carries the Welsh access-code letter and is posted with the Welsh blank forms. Evidence is the
 * documents the pack may be sent without; it is always empty for a citizen claim, whose uploads are always posted.
 */
public record ClaimPackCandidate(PartyRole recipientType, PartyEntity party, List<DocumentEntity> documents,
                                 boolean bilingual, List<DocumentEntity> evidence) {

    public ClaimPackCandidate(PartyRole recipientType, PartyEntity party, List<DocumentEntity> documents) {
        this(recipientType, party, documents, false, List.of());
    }

    public ClaimPackCandidate(PartyRole recipientType, PartyEntity party, List<DocumentEntity> documents,
                              boolean bilingual) {
        this(recipientType, party, documents, bilingual, List.of());
    }
}
