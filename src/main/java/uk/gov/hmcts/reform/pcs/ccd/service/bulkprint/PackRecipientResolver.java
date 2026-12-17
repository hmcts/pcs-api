package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.form.DefenceCorrespondenceAddressResolver;
import uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper;
import uk.gov.hmcts.reform.pcs.ccd.service.form.RecipientAddressResolver;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HmcHearingNoticeAddressResolver;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HmcHearingNoticeAddressee;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;

import java.util.List;
import java.util.UUID;

/**
 * Resolves each pack recipient (name + postal address) in a read-only transaction, so the senders can post
 * outside any transaction and never hold a DB connection across the external render/fetch/merge/post calls.
 */
@Service
public class PackRecipientResolver {

    private final PcsCaseRepository pcsCaseRepository;
    private final ClaimPackSelector claimPackSelector;
    private final DefencePackSelector defencePackSelector;
    private final GenAppPackSelector genAppPackSelector;
    private final HearingNoticePackSelector hearingNoticePackSelector;
    private final HmcHearingNoticePackSelector hmcHearingNoticePackSelector;
    private final OrderPackSelector orderPackSelector;
    private final RecipientAddressResolver recipientAddressResolver;
    private final DefenceCorrespondenceAddressResolver defenceCorrespondenceAddressResolver;
    private final AddressMapper addressMapper;
    private final HmcHearingNoticeAddressResolver hmcHearingNoticeAddressResolver;

    public PackRecipientResolver(PcsCaseRepository pcsCaseRepository,
                                 ClaimPackSelector claimPackSelector,
                                 DefencePackSelector defencePackSelector,
                                 GenAppPackSelector genAppPackSelector,
                                 HearingNoticePackSelector hearingNoticePackSelector,
                                 HmcHearingNoticePackSelector hmcHearingNoticePackSelector,
                                 OrderPackSelector orderPackSelector,
                                 RecipientAddressResolver recipientAddressResolver,
                                 DefenceCorrespondenceAddressResolver defenceCorrespondenceAddressResolver,
                                 AddressMapper addressMapper,
                                 HmcHearingNoticeAddressResolver hmcHearingNoticeAddressResolver) {
        this.pcsCaseRepository = pcsCaseRepository;
        this.claimPackSelector = claimPackSelector;
        this.defencePackSelector = defencePackSelector;
        this.genAppPackSelector = genAppPackSelector;
        this.hearingNoticePackSelector = hearingNoticePackSelector;
        this.hmcHearingNoticePackSelector = hmcHearingNoticePackSelector;
        this.orderPackSelector = orderPackSelector;
        this.recipientAddressResolver = recipientAddressResolver;
        this.defenceCorrespondenceAddressResolver = defenceCorrespondenceAddressResolver;
        this.addressMapper = addressMapper;
        this.hmcHearingNoticeAddressResolver = hmcHearingNoticeAddressResolver;
    }

    @Transactional(readOnly = true)
    public List<ResolvedRecipient> resolveClaimRecipients(UUID caseId) {
        return pcsCaseRepository.findById(caseId)
            .map(pcsCase -> claimPackSelector.findClaimPackCandidates(pcsCase).stream()
                .map(candidate -> resolveClaimRecipient(pcsCase, candidate))
                .toList())
            .orElseGet(List::of);
    }

    @Transactional(readOnly = true)
    public List<ResolvedRecipient> resolveDefenceRecipients(UUID caseId) {
        return pcsCaseRepository.findById(caseId)
            .map(pcsCase -> defencePackSelector.findDefencePackCandidates(pcsCase).stream()
                .map(candidate -> resolveDefenceRecipient(pcsCase, candidate))
                .toList())
            .orElseGet(List::of);
    }

    @Transactional(readOnly = true)
    public List<ResolvedRecipient> resolveGenAppRecipients(UUID caseId) {
        return pcsCaseRepository.findById(caseId)
            .map(pcsCase -> genAppPackSelector.findGenAppPackCandidates(pcsCase).stream()
                .map(candidate -> resolveGenAppRecipient(pcsCase, candidate))
                .toList())
            .orElseGet(List::of);
    }

    @Transactional(readOnly = true)
    public List<ResolvedRecipient> resolveHearingNoticeRecipients(UUID caseId) {
        return pcsCaseRepository.findById(caseId)
            .map(pcsCase -> hearingNoticePackSelector.findHearingNoticePackCandidates(pcsCase).stream()
                .map(candidate -> new ResolvedRecipient(pcsCase, candidate.recipient(),
                    LetterType.HEARING_NOTICE_PACK, candidate.documents(),
                    displayName(pcsCase, candidate.recipient()),
                    correspondenceAddress(candidate.recipient(), candidate.role(), pcsCase.getPropertyAddress())))
                .toList())
            .orElseGet(List::of);
    }

    @Transactional(readOnly = true)
    public List<ResolvedRecipient> resolveHmcHearingNoticeRecipients(UUID caseId) {
        return pcsCaseRepository.findById(caseId)
            .map(this::hmcHearingNoticeRecipients)
            .orElseGet(List::of);
    }

    @Transactional(readOnly = true)
    public List<ResolvedRecipient> resolveHmcHearingNoticeRecipients(long caseReference) {
        return pcsCaseRepository.findByCaseReference(caseReference)
            .map(this::hmcHearingNoticeRecipients)
            .orElseGet(List::of);
    }

    private List<ResolvedRecipient> hmcHearingNoticeRecipients(PcsCaseEntity pcsCase) {
        return hmcHearingNoticePackSelector.findHearingNoticePackCandidates(pcsCase).stream()
            .map(candidate -> resolveHmcHearingNoticeRecipient(pcsCase, candidate))
            .toList();
    }

    // The address page goes to the litigation friend when the party has one, otherwise to the party. It is the same
    // for English and Welsh notices, so it is always resolved in English.
    private ResolvedRecipient resolveHmcHearingNoticeRecipient(PcsCaseEntity pcsCase,
                                                               HearingNoticePackCandidate candidate) {
        HmcHearingNoticeAddressee addressee = hmcHearingNoticeAddressResolver.resolveAddressee(pcsCase,
            pcsCase.getMainClaim(), candidate.recipient(), candidate.role() == PartyRole.CLAIMANT, false);
        String recipientName = addressee.litigationFriendName() != null
            ? addressee.litigationFriendName()
            : addressee.name();
        return new ResolvedRecipient(pcsCase, candidate.recipient(), LetterType.HEARING_NOTICE_PACK,
            candidate.documents(), recipientName, addressee.address());
    }

    @Transactional(readOnly = true)
    public List<ResolvedRecipient> resolveOrderRecipients(UUID caseId) {
        return pcsCaseRepository.findById(caseId)
            .map(pcsCase -> orderPackSelector.findOrderPackCandidates(pcsCase).stream()
                .map(candidate -> new ResolvedRecipient(pcsCase, candidate.recipient(),
                    LetterType.ORDER_PACK, candidate.documents(),
                    displayName(pcsCase, candidate.recipient()),
                    correspondenceAddress(candidate.recipient(), candidate.role(), pcsCase.getPropertyAddress())))
                .toList())
            .orElseGet(List::of);
    }

    private ResolvedRecipient resolveClaimRecipient(PcsCaseEntity pcsCase, ClaimPackCandidate candidate) {
        PartyEntity recipient = candidate.party();
        PartyRole role = candidate.recipientType();
        LetterType letterType = claimLetterType(role, candidate.bilingual());
        return new ResolvedRecipient(pcsCase, recipient, letterType, candidate.documents(),
            displayName(pcsCase, recipient),
            postalAddress(recipient, role, pcsCase.getPropertyAddress()), candidate.evidence());
    }

    private ResolvedRecipient resolveDefenceRecipient(PcsCaseEntity pcsCase, DefencePackCandidate candidate) {
        PartyEntity recipient = candidate.recipient();
        PartyRole role = candidate.role();
        List<DocumentEntity> documents = candidate.documents();
        return new ResolvedRecipient(pcsCase, recipient, defenceLetterType(documents), documents,
            displayName(pcsCase, recipient),
            correspondenceAddress(recipient, role, pcsCase.getPropertyAddress()));
    }

    // DEF-01-IN1 when any form comes from a legal representative's response.
    private LetterType defenceLetterType(List<DocumentEntity> documents) {
        return documents.stream().anyMatch(LegalRepResponseDocuments::isFromLegalRepResponse)
            ? LetterType.DEFENCE_PACK_LEGAL_REP
            : LetterType.DEFENCE_PACK;
    }

    private ResolvedRecipient resolveGenAppRecipient(PcsCaseEntity pcsCase, GenAppPackCandidate candidate) {
        PartyEntity recipient = candidate.recipient();
        PartyRole role = candidate.role();
        return new ResolvedRecipient(pcsCase, recipient, LetterType.GEN_APP_PACK, candidate.documents(),
            displayName(pcsCase, recipient),
            correspondenceAddress(recipient, role, pcsCase.getPropertyAddress()));
    }

    private String displayName(PcsCaseEntity pcsCase, PartyEntity recipient) {
        String firmName = PartyDisplayMapper.clientClaimantFirmName(pcsCase, recipient);
        return firmName != null ? firmName : recipientAddressResolver.resolveDisplayName(recipient);
    }

    private AddressUK correspondenceAddress(PartyEntity recipient, PartyRole role, AddressEntity propertyAddress) {
        if (role == PartyRole.DEFENDANT) {
            return defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(recipient, propertyAddress);
        }
        return postalAddress(recipient, role, propertyAddress);
    }

    private AddressUK postalAddress(PartyEntity recipient, PartyRole role, AddressEntity propertyAddress) {
        AddressEntity resolved = recipientAddressResolver.resolvePostalAddress(recipient, role, propertyAddress);
        return resolved == null ? null : addressMapper.toAddressUK(resolved);
    }

    private LetterType claimLetterType(PartyRole role, boolean bilingual) {
        if (role == PartyRole.CLAIMANT) {
            return LetterType.CLAIMANT_CLAIM_PACK;
        }
        return bilingual ? LetterType.DEFENDANT_CLAIM_PACK_WELSH : LetterType.DEFENDANT_CLAIM_PACK;
    }
}
