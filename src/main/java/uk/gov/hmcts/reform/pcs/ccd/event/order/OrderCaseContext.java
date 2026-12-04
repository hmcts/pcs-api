package uk.gov.hmcts.reform.pcs.ccd.event.order;

import lombok.AllArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart;
import uk.gov.hmcts.reform.pcs.ccd.repository.CaseBundleRepository;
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
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState.COUNTER_CLAIM_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper.toDomainParties;

/**
 * The case as the order journeys show it: its property, its main claim's parties, its open applications, the drafts
 * the parties have filed, the hearings an order can be made at and the court managing it.
 */
@Component
@AllArgsConstructor
class OrderCaseContext {

    private final AddressMapper addressMapper;
    private final PartyService partyService;
    private final CaseNameFormatter caseNameFormatter;
    private final OrderTasks orderTasks;
    private final CaseBundleRepository bundles;
    private final CaseBundlesView bundleView;
    private final LocationReferenceService locationReferenceService;
    private final SubmittedDraftOrderRepository submittedDraftOrders;

    /** The case for the judge's order, which offers the applications no issued order has decided. */
    public OrderStart.CaseContext of(PcsCaseEntity pcsCase) {
        return of(pcsCase, List.of());
    }

    /** The case for the order, with the live parts court staff choose from when they issue it as final. */
    public OrderStart.CaseContext of(PcsCaseEntity pcsCase, List<OrderStart.LivePart> liveParts) {
        Optional<ClaimEntity> claim = pcsCase.getClaims().stream().findFirst();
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
                .map(hearing -> new OrderStart.HearingOption(hearing.getId(), hearing.getHearingDate()))
                .toList(),
            court(pcsCase),
            liveParts
        );
    }

    /** The court managing the case, as an order names where the judge sits: its name and its venue's short name. */
    private String court(PcsCaseEntity pcsCase) {
        Integer epimsId = pcsCase.getCaseManagementLocation();
        List<CourtVenue> venues = epimsId == null ? List.of()
            : locationReferenceService.getCourtVenues(List.of(epimsId));
        if (venues == null || venues.isEmpty()) {
            throw new IllegalStateException(
                "No court venue found for epimsId " + epimsId + " on case " + pcsCase.getCaseReference());
        }
        CourtVenue venue = venues.getFirst();
        return Stream.of(venue.courtName(), Optional.ofNullable(venue.externalShortName()).orElse(venue.venueName()))
            .filter(StringUtils::isNotBlank)
            .collect(Collectors.joining(" "));
    }

    /** The case's current bundle, for those given the case's bundles. */
    private OrderStart.CaseBundle caseBundle(PcsCaseEntity pcsCase) {
        if (!bundleView.shownInMakeOrder()) {
            return null;
        }
        return bundles.findFirstByCaseIdOrderByCaseRevisionDesc(pcsCase.getId())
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
