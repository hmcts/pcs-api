package uk.gov.hmcts.reform.pcs.ccd.event.order;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderStepEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.CaseBundleRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.OrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.order.OrderSteps;
import uk.gov.hmcts.reform.pcs.ccd.repository.SubmittedDraftOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseNameFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseBundlesView;
import uk.gov.hmcts.reform.pcs.location.model.CourtVenue;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState.COUNTER_CLAIM_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper.toDomainParties;

/**
 * The case as the order journeys show it: its property, its main claim's parties, its open applications, the drafts
 * the parties have filed, the hearings an order can be made at, with the orders already made at each, and the court
 * managing it, and its latest issued order.
 */
@Component
@AllArgsConstructor
class OrderCaseContext {

    /** The states of an order that has been made: its judge has sent it for review. */
    private static final Set<OrderState> MADE =
        Set.of(OrderState.SUBMITTED_FOR_REVIEW, OrderState.RETURNED_TO_JUDGE, OrderState.ISSUED);

    private final AddressMapper addressMapper;
    private final PartyService partyService;
    private final CaseNameFormatter caseNameFormatter;
    private final OrderTasks orderTasks;
    private final CaseBundleRepository bundles;
    private final CaseBundlesView bundleView;
    private final LocationReferenceService locationReferenceService;
    private final SubmittedDraftOrderRepository submittedDraftOrders;
    private final OrderRepository orderRepository;
    private final OrderSteps orderSteps;

    /** The case for the order, which offers the applications no issued order has decided. */
    public OrderStart.CaseContext of(PcsCaseEntity pcsCase) {
        Optional<ClaimEntity> claim = pcsCase.getClaims().stream().findFirst();
        List<OrderEntity> made = orderRepository.findByPcsCaseIdAndStateIn(pcsCase.getId(), MADE);
        Map<Integer, List<OrderStart.MadeOrder>> madeAt = ordersMadeAtHearings(made);
        return new OrderStart.CaseContext(
            pcsCase.getCaseReference(),
            addressMapper.toAddressUK(pcsCase.getPropertyAddress()),
            claim.map(this::buildCaseName).orElse(null),
            claim.map(c -> parties(c, PartyRole.CLAIMANT)).orElse(List.of()),
            claim.map(c -> parties(c, PartyRole.DEFENDANT)).orElse(List.of()),
            pcsCase.getCounterClaims().stream()
                .filter(counterClaim -> counterClaim.getStatus() == COUNTER_CLAIM_ISSUED)
                .map(counterClaim -> counterClaim.getParty().getId())
                .distinct()
                .toList(),
            pcsCase.getGenApps().stream()
                .filter(orderTasks::canDecide)
                .sorted(Comparator.comparing(GenAppEntity::getRank, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::application)
                .toList(),
            submittedDraftOrders.findByPartyPcsCaseIdOrderBySubmittedAtDescIdDesc(pcsCase.getId()).stream()
                .map(draft -> new OrderStart.SubmittedDraft(draft.getId(), draft.getParty().getId(),
                    partyService.getPartyName(draft.getParty()), draft.getSubmittedAt(), draft.getWording()))
                .toList(),
            caseBundle(pcsCase),
            pcsCase.getHearings().stream()
                .filter(HearingRecords::canHaveOrder)
                .sorted(Comparator.comparing(HearingEntity::getHearingDate))
                .map(hearing -> new OrderStart.HearingOption(hearing.getId(), hearing.getHearingDate(),
                    madeAt.getOrDefault(hearing.getId(), List.of())))
                .toList(),
            court(pcsCase),
            lastOrder(made)
        );
    }

    /**
     * The orders made at each of the case's hearings, by hearing id, earliest first: sent for review, returned to their
     * judge or issued, each as its latest step left it.
     */
    private Map<Integer, List<OrderStart.MadeOrder>> ordersMadeAtHearings(List<OrderEntity> made) {
        return made.stream()
            .filter(order -> order.getHearing() != null)
            .map(order -> Map.entry(order.getHearing().getId(), madeOrder(order)))
            .sorted(Comparator.comparing(entry -> entry.getValue().on()))
            .collect(Collectors.groupingBy(Map.Entry::getKey, LinkedHashMap::new,
                Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
    }

    /** The case's latest issued order whose document is on the case, at a hearing or not, for the judge to open. */
    private OrderStart.MadeOrder lastOrder(List<OrderEntity> made) {
        return made.stream()
            .filter(order -> order.getState() == OrderState.ISSUED && order.getDocument() != null)
            .map(this::madeOrder)
            .max(Comparator.comparing(OrderStart.MadeOrder::on))
            .orElse(null);
    }

    /** A made order as its latest step left it. */
    private OrderStart.MadeOrder madeOrder(OrderEntity order) {
        OrderStepEntity latest = orderSteps.latest(order);
        return new OrderStart.MadeOrder(order.getId(), latest.getOrderType(), order.getState(), latest.getCreatedAt(),
            order.getDocument() == null ? null : order.getDocument().getDocumentId());
    }

    /** The court managing the case, as an order names where the judge sits. */
    private String court(PcsCaseEntity pcsCase) {
        Integer epimsId = pcsCase.getCaseManagementLocation();
        List<CourtVenue> venues = epimsId == null ? List.of()
            : locationReferenceService.getCourtVenues(List.of(epimsId));
        if (venues == null || venues.isEmpty()) {
            throw new IllegalStateException(
                "No court venue found for epimsId " + epimsId + " on case " + pcsCase.getCaseReference());
        }
        return venues.getFirst().displayName();
    }

    /** The case's current bundle, for those given the case's bundles. */
    private OrderStart.CaseBundle caseBundle(PcsCaseEntity pcsCase) {
        if (!bundleView.shownInMakeOrder()) {
            return null;
        }
        return bundles.findFirstByCaseIdOrderByCaseRevisionDescCreatedAtDesc(pcsCase.getId())
            .map(bundle -> new OrderStart.CaseBundle(bundle.getDocumentId(), bundle.getFileName(),
                                                     bundle.getCreatedAt()))
            .orElse(null);
    }

    private OrderStart.Application application(GenAppEntity genApp) {
        return new OrderStart.Application(
            genApp.getId(),
            genApp.getType() == GenAppType.SUSPEND,
            genApp.getType() == GenAppType.ADJOURN,
            orderTasks.isListed(genApp),
            "GA" + genApp.getRank(),
            genApp.getType().getShortName(),
            genApp.getSomethingElseDetails(),
            genApp.getParty().getId(),
            partyService.getPartyName(genApp.getParty()),
            // A paper application court staff entered is dated when the court received it, not when they entered it.
            genApp.getApplicationReceivedDate() != null
                ? genApp.getApplicationReceivedDate() : genApp.getApplicationSubmittedDate().toLocalDate(),
            genApp.getWithin14Days(),
            genApp.getOtherPartiesAgreed(),
            genApp.getWithoutNotice(),
            genApp.getWithoutNoticeReason(),
            genApp.getWhatOrderWanted(),
            genApp.getDraftOrderWording(),
            applicationDocuments(genApp)
        );
    }

    /** The application form, then the documents filed with it; the form is also one of them, so each is once. */
    private static List<OrderStart.ApplicationDocument> applicationDocuments(GenAppEntity genApp) {
        Map<UUID, OrderStart.ApplicationDocument> documents = new LinkedHashMap<>();
        Stream.concat(Stream.ofNullable(genApp.getSubmissionDocument()), genApp.getDocuments().stream())
            .filter(document -> document.getDocumentId() != null)
            .forEach(document -> documents.putIfAbsent(document.getDocumentId(),
                new OrderStart.ApplicationDocument(document.getDocumentId(), document.getFileName())));
        return List.copyOf(documents.values());
    }

    /** The claim's parties in a role that are still on the case: one removed is in no future order. */
    private List<OrderStart.Party> parties(ClaimEntity claim, PartyRole role) {
        return PartyDisplayMapper.partiesByRole(claim, role).stream()
            .map(party -> new OrderStart.Party(party.getId().toString(), partyService.getPartyName(party)))
            .toList();
    }

    private String buildCaseName(ClaimEntity mainClaim) {
        List<PartyEntity> claimants = PartyDisplayMapper.partiesByRole(mainClaim, PartyRole.CLAIMANT);
        List<PartyEntity> defendants = PartyDisplayMapper.partiesByRole(mainClaim, PartyRole.DEFENDANT);
        return caseNameFormatter.formatCaseName(toDomainParties(claimants), toDomainParties(defendants));
    }

}
