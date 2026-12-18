package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper.partiesByRole;

/**
 * Selects defence-phase envelopes per recipient. Defence packs go to defendants who opted into postal contact;
 * claimants and defendants with a legal representative are not included. Only documents not covered by a
 * {@code PACK_SENT} success row are included, so late counter-claims follow without re-sending. When bulk
 * print 2 is on, uploads follow the form they belong to, and only on the send that includes that form.
 */
@Service
public class DefencePackSelector {

    private final ClaimActivityLogRepository claimActivityLogRepository;
    private final SentPackDocuments sentPackDocuments;
    private final FeatureToggleService featureToggleService;
    private final PackSkipRules packSkipRules;

    public DefencePackSelector(ClaimActivityLogRepository claimActivityLogRepository,
                               SentPackDocuments sentPackDocuments,
                               FeatureToggleService featureToggleService,
                               PackSkipRules packSkipRules) {
        this.claimActivityLogRepository = claimActivityLogRepository;
        this.sentPackDocuments = sentPackDocuments;
        this.featureToggleService = featureToggleService;
        this.packSkipRules = packSkipRules;
    }

    public List<DefencePackCandidate> findDefencePackCandidates(PcsCaseEntity pcsCase) {
        if (pcsCase.getClaims().isEmpty()) {
            return List.of();
        }
        if (packSkipRules.shouldSkipDefencePack(pcsCase)) {
            return List.of();
        }
        ClaimEntity claim = pcsCase.getClaims().getFirst();
        boolean includeEvidence = featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2);
        Set<String> sent =
            sentPackDocuments.sentDocumentKeys(claimActivityLogRepository.findAllByPcsCase_Id(pcsCase.getId()));

        List<PartyEntity> claimants = partiesByRole(claim, PartyRole.CLAIMANT);
        List<PartyEntity> defendants = partiesByRole(claim, PartyRole.DEFENDANT);
        List<PartyEntity> eligibleRecipients = eligibleRecipients(defendants);
        Set<UUID> claimantIds = claimants.stream().map(PartyEntity::getId).collect(Collectors.toSet());

        Map<UUID, PartyEntity> recipients = new LinkedHashMap<>();
        Map<UUID, Set<DocumentEntity>> documentsByRecipient = new LinkedHashMap<>();
        addDefenceForms(pcsCase, defendants, eligibleRecipients, recipients, documentsByRecipient);
        addCounterClaimForms(pcsCase, eligibleRecipients, recipients, documentsByRecipient);

        List<DefencePackCandidate> candidates = new ArrayList<>();
        for (Map.Entry<UUID, PartyEntity> entry : recipients.entrySet()) {
            PartyEntity recipient = entry.getValue();
            List<DocumentEntity> unsent =
                unsentDocuments(pcsCase, recipient, documentsByRecipient.get(entry.getKey()), sent, includeEvidence);
            if (!unsent.isEmpty()) {
                PartyRole role = claimantIds.contains(recipient.getId()) ? PartyRole.CLAIMANT : PartyRole.DEFENDANT;
                candidates.add(new DefencePackCandidate(role, recipient, unsent));
            }
        }
        return candidates;
    }

    private void addDefenceForms(PcsCaseEntity pcsCase, List<PartyEntity> defendants,
                                 List<PartyEntity> eligibleRecipients, Map<UUID, PartyEntity> recipients,
                                 Map<UUID, Set<DocumentEntity>> documentsByRecipient) {
        for (PartyEntity defendant : defendants) {
            DocumentEntity defenceForm = defenceFormDocument(pcsCase, defendant);
            if (defenceForm != null) {
                recipientsOf(defenceForm, defendant, eligibleRecipients).forEach(
                    party -> addPending(recipients, documentsByRecipient, party, defenceForm));
            }
        }
    }

    private void addCounterClaimForms(PcsCaseEntity pcsCase, List<PartyEntity> eligibleRecipients,
                                      Map<UUID, PartyEntity> recipients,
                                      Map<UUID, Set<DocumentEntity>> documentsByRecipient) {
        for (DocumentEntity counterClaimForm : counterClaimDocuments(pcsCase)) {
            PartyEntity owner = counterClaimOwner(counterClaimForm);
            List<PartyEntity> targets = owner == null
                ? eligibleRecipients
                : recipientsOf(counterClaimForm, owner, eligibleRecipients);
            targets.forEach(party -> addPending(recipients, documentsByRecipient, party, counterClaimForm));
        }
    }

    // Each form not yet sent to the recipient, followed by its uploads not yet sent when bulk print 2 is on.
    private List<DocumentEntity> unsentDocuments(PcsCaseEntity pcsCase, PartyEntity recipient,
                                                 Set<DocumentEntity> documents, Set<String> sent,
                                                 boolean includeEvidence) {
        List<DocumentEntity> unsent = new ArrayList<>();
        for (DocumentEntity document : documents) {
            if (sent.contains(key(recipient, document))) {
                continue;
            }
            unsent.add(document);
            if (includeEvidence) {
                supportingEvidence(pcsCase, document).stream()
                    .filter(upload -> !sent.contains(key(recipient, upload)))
                    .forEach(unsent::add);
            }
        }
        return unsent;
    }

    // Skip the defendant whose legal representative filed this form.
    private List<PartyEntity> recipientsOf(DocumentEntity form, PartyEntity owner, List<PartyEntity> eligible) {
        if (!LegalRepResponseDocuments.isFromLegalRepResponse(form)) {
            return eligible;
        }
        return eligible.stream()
            .filter(party -> !party.getId().equals(owner.getId()))
            .toList();
    }

    private List<PartyEntity> eligibleRecipients(List<PartyEntity> defendants) {
        return defendants.stream()
            .filter(PostalPreferences::wantsPost)
            .filter(defendant -> !PostalPreferences.isRepresented(defendant))
            .toList();
    }

    private void addPending(Map<UUID, PartyEntity> recipients, Map<UUID, Set<DocumentEntity>> documentsByRecipient,
                            PartyEntity recipient, DocumentEntity document) {
        recipients.putIfAbsent(recipient.getId(), recipient);
        documentsByRecipient.computeIfAbsent(recipient.getId(), key -> new LinkedHashSet<>()).add(document);
    }

    private List<DocumentEntity> supportingEvidence(PcsCaseEntity pcsCase, DocumentEntity form) {
        return pcsCase.getDocuments().stream()
            .filter(upload -> belongsWith(form, upload))
            .sorted(Comparator.comparing(DocumentEntity::getSubmittedDate,
                Comparator.nullsLast(Comparator.naturalOrder())))
            .toList();
    }

    private boolean belongsWith(DocumentEntity form, DocumentEntity upload) {
        if (form.getType() == DocumentType.DEFENDANT_RESPONSE) {
            return form.getDefendantResponse() != null
                && form.getDefendantResponse().getId() != null
                && upload.getDefendantResponse() != null
                && form.getDefendantResponse().getId().equals(upload.getDefendantResponse().getId())
                && upload.getType() != DocumentType.DEFENDANT_RESPONSE;
        }
        return form.getType() == DocumentType.COUNTERCLAIM
            && form.getCounterClaim() != null
            && form.getCounterClaim().getId() != null
            && upload.getType() == DocumentType.DOCUMENTS_SUPPORTING_A_COUNTERCLAIM
            && SupportingEvidence.savedWithSubmission(upload, form)
            && upload.getCounterClaim() != null
            && form.getCounterClaim().getId().equals(upload.getCounterClaim().getId());
    }

    private DocumentEntity defenceFormDocument(PcsCaseEntity pcsCase, PartyEntity defendant) {
        return pcsCase.getDocuments().stream()
            .filter(document -> document.getType() == DocumentType.DEFENDANT_RESPONSE)
            .filter(document -> belongsToDefendant(document, defendant))
            .findFirst()
            .orElse(null);
    }

    private List<DocumentEntity> counterClaimDocuments(PcsCaseEntity pcsCase) {
        return pcsCase.getDocuments().stream()
            .filter(document -> document.getType() == DocumentType.COUNTERCLAIM)
            .toList();
    }

    private PartyEntity counterClaimOwner(DocumentEntity document) {
        if (document.getParty() != null) {
            return document.getParty();
        }
        if (document.getCounterClaim() != null) {
            return document.getCounterClaim().getParty();
        }
        return null;
    }

    private boolean belongsToDefendant(DocumentEntity document, PartyEntity defendant) {
        return document.getDefendantResponse() != null
            && document.getDefendantResponse().getParty() != null
            && document.getDefendantResponse().getParty().getId().equals(defendant.getId());
    }

    private String key(PartyEntity party, DocumentEntity document) {
        return SentPackDocuments.key(party.getId(), document.getId());
    }
}
