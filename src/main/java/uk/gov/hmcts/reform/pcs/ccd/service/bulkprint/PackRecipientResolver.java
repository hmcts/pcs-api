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
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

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
    private final OrderPackSelector orderPackSelector;
    private final RecipientAddressResolver recipientAddressResolver;
    private final DefenceCorrespondenceAddressResolver defenceCorrespondenceAddressResolver;
    private final AddressMapper addressMapper;

    public PackRecipientResolver(PcsCaseRepository pcsCaseRepository,
                                 ClaimPackSelector claimPackSelector,
                                 DefencePackSelector defencePackSelector,
                                 GenAppPackSelector genAppPackSelector,
                                 HearingNoticePackSelector hearingNoticePackSelector,
                                 OrderPackSelector orderPackSelector,
                                 RecipientAddressResolver recipientAddressResolver,
                                 DefenceCorrespondenceAddressResolver defenceCorrespondenceAddressResolver,
                                 AddressMapper addressMapper) {
        this.pcsCaseRepository = pcsCaseRepository;
        this.claimPackSelector = claimPackSelector;
        this.defencePackSelector = defencePackSelector;
        this.genAppPackSelector = genAppPackSelector;
        this.hearingNoticePackSelector = hearingNoticePackSelector;
        this.orderPackSelector = orderPackSelector;
        this.recipientAddressResolver = recipientAddressResolver;
        this.defenceCorrespondenceAddressResolver = defenceCorrespondenceAddressResolver;
        this.addressMapper = addressMapper;
    }

    @Transactional(readOnly = true)
    public List<ResolvedRecipient> resolveClaimRecipients(UUID caseId) {
        return resolve(caseId, pcsCase -> claimRecipients(pcsCase, claimPackSelector.findClaimPackCandidates(pcsCase)));
    }

    @Transactional(readOnly = true)
    public List<ResolvedRecipient> resolveDefenceRecipients(UUID caseId) {
        return resolve(caseId,
            pcsCase -> defenceRecipients(pcsCase, defencePackSelector.findDefencePackCandidates(pcsCase)));
    }

    @Transactional(readOnly = true)
    public List<ResolvedRecipient> resolveGenAppRecipients(UUID caseId) {
        return resolve(caseId,
            pcsCase -> genAppRecipients(pcsCase, genAppPackSelector.findGenAppPackCandidates(pcsCase)));
    }

    @Transactional(readOnly = true)
    public List<ResolvedRecipient> resolveHearingNoticeRecipients(UUID caseId) {
        return resolve(caseId, pcsCase -> hearingNoticeRecipients(pcsCase,
            hearingNoticePackSelector.findHearingNoticePackCandidates(pcsCase)));
    }

    @Transactional(readOnly = true)
    public List<ResolvedRecipient> resolveOrderRecipients(UUID caseId) {
        return resolve(caseId,
            pcsCase -> orderRecipients(pcsCase, orderPackSelector.findOrderPackCandidates(pcsCase)));
    }

    /**
     * Every pack the selectors pick, for a case already loaded in the caller's transaction, given the
     * {@link SentPackDocuments} keys of what has been posted. Starts no transaction of its own, so nothing it throws
     * marks the caller's for rollback. In the order the sweep posts them.
     */
    public List<ResolvedRecipient> allRecipients(PcsCaseEntity pcsCase, Supplier<Set<String>> sent,
                                                 BiConsumer<String, RuntimeException> onFailure) {
        List<ResolvedRecipient> recipients = new ArrayList<>();
        collect(recipients, "claim pack", onFailure,
            () -> claimRecipients(pcsCase, claimPackSelector.findClaimPackCandidates(pcsCase, sent)));
        collect(recipients, "defence pack", onFailure,
            () -> defenceRecipients(pcsCase, defencePackSelector.findDefencePackCandidates(pcsCase, sent)));
        collect(recipients, "gen app pack", onFailure,
            () -> genAppRecipients(pcsCase, genAppPackSelector.findGenAppPackCandidates(pcsCase, sent)));
        collect(recipients, "hearing notice pack", onFailure, () -> hearingNoticeRecipients(pcsCase,
            hearingNoticePackSelector.findHearingNoticePackCandidates(pcsCase, sent)));
        collect(recipients, "order pack", onFailure,
            () -> orderRecipients(pcsCase, orderPackSelector.findOrderPackCandidates(pcsCase, sent)));
        return recipients;
    }

    // Each pack type on its own, as in the sweep, where one failing stops none of the others.
    private static void collect(List<ResolvedRecipient> recipients, String packType,
                                BiConsumer<String, RuntimeException> onFailure,
                                Supplier<List<ResolvedRecipient>> resolve) {
        try {
            recipients.addAll(resolve.get());
        } catch (RuntimeException e) {
            onFailure.accept(packType, e);
        }
    }

    private List<ResolvedRecipient> resolve(UUID caseId, Function<PcsCaseEntity, List<ResolvedRecipient>> resolve) {
        return pcsCaseRepository.findById(caseId).map(resolve).orElseGet(List::of);
    }

    private List<ResolvedRecipient> claimRecipients(PcsCaseEntity pcsCase, List<ClaimPackCandidate> candidates) {
        return candidates.stream().map(candidate -> resolveClaimRecipient(pcsCase, candidate)).toList();
    }

    private List<ResolvedRecipient> defenceRecipients(PcsCaseEntity pcsCase, List<DefencePackCandidate> candidates) {
        return candidates.stream().map(candidate -> resolveDefenceRecipient(pcsCase, candidate)).toList();
    }

    private List<ResolvedRecipient> genAppRecipients(PcsCaseEntity pcsCase, List<GenAppPackCandidate> candidates) {
        return candidates.stream().map(candidate -> resolveGenAppRecipient(pcsCase, candidate)).toList();
    }

    private List<ResolvedRecipient> hearingNoticeRecipients(PcsCaseEntity pcsCase,
                                                            List<HearingNoticePackCandidate> candidates) {
        return candidates.stream()
            .map(candidate -> new ResolvedRecipient(pcsCase, candidate.recipient(),
                LetterType.HEARING_NOTICE_PACK, candidate.documents(),
                displayName(pcsCase, candidate.recipient()),
                correspondenceAddress(candidate.recipient(), candidate.role(), pcsCase.getPropertyAddress())))
            .toList();
    }

    private List<ResolvedRecipient> orderRecipients(PcsCaseEntity pcsCase, List<OrderPackCandidate> candidates) {
        return candidates.stream()
            .map(candidate -> new ResolvedRecipient(pcsCase, candidate.recipient(),
                LetterType.ORDER_PACK, candidate.documents(),
                displayName(pcsCase, candidate.recipient()),
                correspondenceAddress(candidate.recipient(), candidate.role(), pcsCase.getPropertyAddress())))
            .toList();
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
