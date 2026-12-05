package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** A recipient with name and address already resolved, so the send phase touches no lazy associations. */
public record ResolvedRecipient(PcsCaseEntity pcsCase,
                                PartyEntity recipient,
                                LetterType letterType,
                                List<DocumentEntity> documents,
                                String recipientName,
                                AddressUK address,
                                Set<UUID> evidenceIds) {

    public ResolvedRecipient {
        evidenceIds = evidenceIds == null ? Set.of() : Set.copyOf(evidenceIds);
    }

    public ResolvedRecipient(PcsCaseEntity pcsCase, PartyEntity recipient, LetterType letterType,
                             List<DocumentEntity> documents, String recipientName, AddressUK address) {
        this(pcsCase, recipient, letterType, documents, recipientName, address, Set.of());
    }
}
