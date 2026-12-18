package uk.gov.hmcts.reform.pcs.ccd.service.order;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.ActorAttribution;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.reform.docassembly.domain.OutputType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderSeal;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderStepEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.model.OrderDocumentTaskData;
import uk.gov.hmcts.reform.pcs.ccd.repository.OrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.PackSkipRules;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimActivityLogService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.document.model.order.OrderDocumentPayload;
import uk.gov.hmcts.reform.pcs.document.model.order.OrderDocumentPayload.OrderParty;
import uk.gov.hmcts.reform.pcs.document.service.DocAssemblyService;
import uk.gov.hmcts.reform.pcs.location.model.CourtVenue;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.reference.service.JudicialProfileService;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState.ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper.partiesByRole;
import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

/**
 * An issued order's document: what it says, fixed as the order is issued, and rendering it and adding it
 * to the case in a system event on behalf of the caseworker who issued it. A re-run never adds a second
 * document.
 */
@Service
@Slf4j
@AllArgsConstructor
public class OrderDocumentService {

    static final String TEMPLATE_ID = "CV-PCS-GOR-ENG-Order.docx";
    static final String HIGH_COURT = "High Court of Justice King's Bench Division";

    private static final DateTimeFormatter ORDER_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);

    private final OrderRepository orderRepository;
    private final OrderSteps orderSteps;
    private final SystemEventExecutor systemEventExecutor;
    private final DocAssemblyService docAssemblyService;
    private final DocumentImportService documentImportService;
    private final PcsCaseRepository pcsCaseRepository;
    private final LocationReferenceService locationReferenceService;
    private final PartyService partyService;
    private final AddressMapper addressMapper;
    private final AddressFormatter addressFormatter;
    private final CaseReferenceFormatter caseReferenceFormatter;
    private final ClaimActivityLogService claimActivityLogService;
    private final NotificationService notificationService;
    private final PackSkipRules packSkipRules;
    private final JudicialProfileService judicialProfiles;

    public void generateAndAttach(OrderDocumentTaskData generation) {
        UUID orderId = generation.getOrderId();
        if (orderRepository.existsByIdAndDocumentIsNotNull(orderId)) {
            return;
        }
        OrderDocumentPayload payload = withJudge(
            withCourt(generation.getPayload(), generation.getCaseReference()), orderId);
        String dmStoreUrl = docAssemblyService.generateDocument(
            payload, TEMPLATE_ID, OutputType.PDF, payload.getOrderTitle());
        systemEventExecutor.execute(generation.getCaseReference(), caseworker(generation), orderId,
            context -> attach(orderId, dmStoreUrl));
    }

    /**
     * The court managing the case, which the document names, seals with and gives the office address of, looked up
     * as it is made. A lookup that fails, or finds no court, fails the job, which is retried.
     */
    private OrderDocumentPayload withCourt(OrderDocumentPayload payload, long caseReference) {
        Integer epimsId = pcsCaseRepository.findByCaseReference(caseReference)
            .map(PcsCaseEntity::getCaseManagementLocation)
            .orElse(null);
        List<CourtVenue> venues = epimsId == null ? List.of()
            : locationReferenceService.getCourtVenues(List.of(epimsId));
        if (venues == null || venues.isEmpty()) {
            throw new IllegalStateException(
                "No court venue found for epimsId " + epimsId + " on case " + caseReference);
        }
        CourtVenue court = venues.getFirst();
        payload.setCourtName(court.displayName());
        payload.setCourtAddress(Stream.of(court.courtAddress(), court.postcode())
            .filter(part -> part != null && !part.isBlank())
            .collect(Collectors.joining(", ")));
        payload.setSealName(payload.isHighCourtSeal() ? HIGH_COURT : court.displayName());
        return payload;
    }

    /**
     * The judge who made the order, named with their judicial title as Judicial Reference Data has them, looked up as
     * the document is made. A judge it cannot name fails the job, which is retried: an order is never sealed without
     * its judge's name and title.
     */
    private OrderDocumentPayload withJudge(OrderDocumentPayload payload, UUID orderId) {
        String judge = orderRepository.findById(orderId)
            .map(OrderEntity::getAuthorIdamUserId)
            .orElseThrow(() -> new IllegalStateException("No order " + orderId));
        payload.setJudgeName(judicialProfiles.orderJudgeName(judge).orElseThrow(() -> new IllegalStateException(
            "No judicial title and name in Judicial Reference Data for the judge who made order " + orderId)));
        return payload;
    }

    /** Adds the document to the case; the system event's idempotency key means this runs once per order. */
    private SystemEventResult attach(UUID orderId, String dmStoreUrl) {
        OrderEntity order = orderRepository.findById(orderId)
            .filter(issued -> issued.getState() == ISSUED)
            .orElseThrow(() -> new IllegalStateException("No issued order " + orderId));
        DocumentEntity document = documentImportService.addDocumentToCase(
            order.getPcsCase(), dmStoreUrl, CaseFileCategory.ORDERS_AND_NOTICE_OF_HEARINGS);
        // An order served without notice is seen only by the parties it was served on and court staff.
        document.setType(order.getServedParties().isEmpty() ? DocumentType.ORDER : DocumentType.WITHOUT_NOTICE_ORDER);
        // The order is issued, so its latest step is the issuing one.
        document.setIssueDate(orderSteps.latest(order).getCreatedAt().atZone(UK_ZONE_ID).toLocalDate());
        order.setDocument(document);
        // Lets the bulk print sweep find the case and post the order to the parties who receive it by post.
        claimActivityLogService.logGenerationSuccess(order.getPcsCase(), null);
        emailRecipients(order);
        return SystemEventResult.withoutStateTransition("orderDocumentGenerated", "Order document generated");
    }

    /**
     * Emails each party the order is served on, or a defendant's legal representative, that it is on their digital
     * case. Nothing goes out on a case needing Welsh documents, which go to the Welsh Language Unit first.
     */
    private void emailRecipients(OrderEntity order) {
        PcsCaseEntity pcsCase = order.getPcsCase();
        ClaimEntity claim = pcsCase.getMainClaim();
        if (claim == null || packSkipRules.shouldSkipOrderPack(pcsCase, claim)) {
            return;
        }
        Set<UUID> servedOn = order.getServedParties().stream().map(PartyEntity::getId).collect(Collectors.toSet());
        Stream.of(PartyRole.CLAIMANT, PartyRole.DEFENDANT).forEach(role -> partiesByRole(claim, role).stream()
            .filter(party -> !party.isRemoved())
            .filter(party -> servedOn.isEmpty() || servedOn.contains(party.getId()))
            .forEach(party -> notificationService.sendOrderIssuedEmail(pcsCase, party, role)));
    }

    private static ActorAttribution caseworker(OrderDocumentTaskData generation) {
        return new ActorAttribution(generation.getCaseworkerId(), generation.getCaseworkerFirstName(),
            generation.getCaseworkerLastName());
    }

    /**
     * What the document of an order being issued says, from the case as it stands; it does not change after. The
     * court and the judge are added as the document is made.
     */
    public OrderDocumentPayload payload(OrderEntity order, OrderStepEntity issued) {
        PcsCaseEntity pcsCase = order.getPcsCase();
        OrderType orderType = issued.getOrderType();
        Optional<ClaimEntity> claim = pcsCase.getClaims().stream().findFirst();
        return OrderDocumentPayload.builder()
            .caseNumber(caseReferenceFormatter.formatCaseReferenceWithDashes(pcsCase.getCaseReference()))
            .orderTitle(orderType.getDocumentTitle())
            .parties(claim.map(c -> Stream.concat(
                parties(c, PartyRole.CLAIMANT, "Claimant"), parties(c, PartyRole.DEFENDANT, "Defendant")).toList())
                .orElse(List.of()))
            .propertyAddress(addressFormatter.formatFullAddressWithoutCountry(
                addressMapper.toAddressUK(pcsCase.getPropertyAddress()), AddressFormatter.COMMA_DELIMITER))
            .orderDate(ORDER_DATE.format(order.getMadeOn()))
            .orderHtml(issued.getOrderHtml())
            .countyCourtSeal(order.getSeal() == OrderSeal.COUNTY_COURT)
            .highCourtSeal(order.getSeal() == OrderSeal.HIGH_COURT)
            .outrightPossessionNotes(orderType == OrderType.OUTRIGHT_POSSESSION)
            .suspendedPossessionNotes(orderType == OrderType.SUSPENDED_POSSESSION)
            .generalNotes(orderType != OrderType.OUTRIGHT_POSSESSION && orderType != OrderType.SUSPENDED_POSSESSION)
            .build();
    }

    /**
     * The claim's parties in a role still on the case, numbered when there is more than one: "Defendant 1",
     * "Defendant 2".
     */
    private Stream<OrderParty> parties(ClaimEntity claim, PartyRole role, String label) {
        List<String> names = PartyDisplayMapper.partiesByRole(claim, role).stream()
            .map(partyService::getPartyName)
            .toList();
        return IntStream.range(0, names.size())
            .mapToObj(i -> new OrderParty(names.get(i), names.size() == 1 ? label : label + " " + (i + 1)));
    }
}
