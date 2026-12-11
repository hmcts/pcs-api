package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;

import java.util.List;

/**
 * A recipient with name and address already resolved, so the send phase touches no lazy associations. Evidence is
 * the part of the documents a claim pack may be sent without.
 */
public record ResolvedRecipient(PcsCaseEntity pcsCase,
                                PartyEntity recipient,
                                LetterType letterType,
                                List<DocumentEntity> documents,
                                String recipientName,
                                AddressUK address,
                                List<DocumentEntity> evidence,
                                boolean includesHlpasLeaflet) {

    public ResolvedRecipient(PcsCaseEntity pcsCase, PartyEntity recipient, LetterType letterType,
                             List<DocumentEntity> documents, String recipientName, AddressUK address) {
        this(pcsCase, recipient, letterType, documents, recipientName, address, List.of(), false);
    }
}
