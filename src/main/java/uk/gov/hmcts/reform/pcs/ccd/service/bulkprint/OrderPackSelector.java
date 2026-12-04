package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.OrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.workallocation.WelshLanguageUnit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState.ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper.partiesByRole;

/**
 * Selects the issued orders to post once their document is on the case. An order served on all parties goes to each
 * party on the claim; one served without notice goes only to the parties court staff chose. A party is posted to when
 * they are still on the claim, accept post and are not served through a legal representative. Claimants are left out
 * when the release 1.4 flag excludes them from every pack, and an order on a case needing Welsh is posted only once
 * the Welsh Language Unit has released it, with its Welsh version. A posted order is never posted to the same party
 * again.
 */
@Service
public class OrderPackSelector {

    private final OrderRepository orderRepository;
    private final ClaimActivityLogRepository claimActivityLogRepository;
    private final SentPackDocuments sentPackDocuments;
    private final PackSkipRules packSkipRules;
    private final WelshLanguageUnit welshLanguageUnit;

    public OrderPackSelector(OrderRepository orderRepository,
                             ClaimActivityLogRepository claimActivityLogRepository,
                             SentPackDocuments sentPackDocuments,
                             PackSkipRules packSkipRules,
                             WelshLanguageUnit welshLanguageUnit) {
        this.orderRepository = orderRepository;
        this.claimActivityLogRepository = claimActivityLogRepository;
        this.sentPackDocuments = sentPackDocuments;
        this.packSkipRules = packSkipRules;
        this.welshLanguageUnit = welshLanguageUnit;
    }

    public List<OrderPackCandidate> findOrderPackCandidates(PcsCaseEntity pcsCase) {
        if (pcsCase.getClaims().isEmpty()) {
            return List.of();
        }
        ClaimEntity claim = pcsCase.getClaims().getFirst();
        List<OrderEntity> orders = orderRepository.findByPcsCaseIdAndStateAndDocumentIsNotNull(pcsCase.getId(), ISSUED)
            .stream()
            // One the Welsh Language Unit holds waits for its Welsh version.
            .filter(order -> welshLanguageUnit.isSendable(pcsCase, order.getDocument()))
            .sorted(Comparator.comparing(OrderEntity::getMadeOn, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(OrderEntity::getId))
            .toList();
        if (orders.isEmpty()) {
            return List.of();
        }

        List<ClaimParty> claimParties = new ArrayList<>();
        if (!packSkipRules.shouldExcludeClaimant()) {
            partiesByRole(claim, PartyRole.CLAIMANT).forEach(party ->
                claimParties.add(new ClaimParty(party, PartyRole.CLAIMANT)));
        }
        partiesByRole(claim, PartyRole.DEFENDANT).forEach(party ->
            claimParties.add(new ClaimParty(party, PartyRole.DEFENDANT)));

        Set<String> sent =
            sentPackDocuments.sentDocumentKeys(claimActivityLogRepository.findAllByPcsCase_Id(pcsCase.getId()));
        return orders.stream()
            .flatMap(order -> {
                Set<UUID> servedOn = order.getServedParties().stream().map(PartyEntity::getId)
                    .collect(Collectors.toSet());
                return claimParties.stream()
                    .filter(party -> servedOn.isEmpty() || servedOn.contains(party.party().getId()))
                    .filter(party -> isPostable(party.party(), party.role()))
                    .filter(party -> !sent.contains(
                        SentPackDocuments.key(party.party().getId(), order.getDocument().getId())))
                    .map(party -> new OrderPackCandidate(party.role(), party.party(),
                        withWelshVersions(pcsCase, order.getDocument())));
            })
            .toList();
    }

    /** An order released by the Welsh Language Unit goes with its Welsh version. */
    static List<DocumentEntity> withWelshVersions(PcsCaseEntity pcsCase, DocumentEntity document) {
        List<DocumentEntity> documents = new ArrayList<>(List.of(document));
        documents.addAll(WelshLanguageUnit.welshVersions(pcsCase, document));
        return documents;
    }

    private record ClaimParty(PartyEntity party, PartyRole role) {
    }

    private static boolean isPostable(PartyEntity party, PartyRole role) {
        if (party.isRemoved() || !PostalPreferences.wantsPost(party)) {
            return false;
        }
        return role != PartyRole.DEFENDANT || !PostalPreferences.isRepresented(party);
    }
}
