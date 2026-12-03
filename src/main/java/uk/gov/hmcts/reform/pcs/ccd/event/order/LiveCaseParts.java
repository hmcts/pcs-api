package uk.gov.hmcts.reform.pcs.ccd.event.order;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalRejection;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.CasePart;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.CasePart.Kind;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.GenAppDecision;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart.LivePart;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.OrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static java.util.Comparator.naturalOrder;
import static java.util.Comparator.nullsLast;
import static uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState.COUNTER_CLAIM_ISSUED;

/**
 * The parts of a case still open, which an order can finally resolve: its main claim, the applications an order can
 * still decide, its issued counterclaims and its submitted enforcement applications, less any part an issued order
 * has already finally resolved. Nothing else yet closes a part.
 */
@Component
@AllArgsConstructor
class LiveCaseParts {

    static final String SELECT_PARTS = "Select which parts of the claim the final order refers to";
    static final String NO_LIVE_PARTS =
        "There are no open parts of the case for this order to finally resolve. Answer No, or return the order to "
            + "the judge";
    static final String NOT_FINAL = "Only a final order says which parts of the case it resolves";
    static final String NO_LONGER_LIVE =
        "A part of the case you selected is no longer open. Reload the order and choose the parts again";
    static final String NO_ORDER_ON_CLAIM = "An order that makes no order on the claim does not finally resolve it";
    static final String LISTED_NOT_RESOLVED =
        "An order that lists an application for a hearing does not finally resolve it";

    private static final DateTimeFormatter SUBMITTED_ON = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);
    /** Enforcement applications the claimant has submitted; drafts and discarded ones are not parts of the case. */
    private static final Set<EnforcementState> SUBMITTED_ENFORCEMENT = EnumSet.of(
        EnforcementState.PENDING_CASE_ISSUED, EnforcementState.CASE_PROGRESSION, EnforcementState.BREATHING_SPACE);

    private final OrderTasks orderTasks;
    private final OrderRepository orderRepository;
    private final PartyService partyService;

    public List<LivePart> of(PcsCaseEntity pcsCase) {
        ClaimEntity claim = pcsCase.getMainClaim();
        if (claim == null) {
            return List.of();
        }
        Set<CasePart> resolved = Set.copyOf(orderRepository.findResolvedParts(pcsCase.getId()));
        return Stream.of(
                Stream.of(new LivePart(Kind.MAIN_CLAIM, claim.getId(), "Main claim")),
                pcsCase.getGenApps().stream()
                    .filter(orderTasks::canDecide)
                    .sorted(Comparator.comparing(GenAppEntity::getRank, nullsLast(naturalOrder())))
                    .map(genApp -> new LivePart(Kind.GENERAL_APPLICATION, genApp.getId(),
                        "General application GA%d - %s".formatted(genApp.getRank(), party(claim, genApp.getParty())))),
                pcsCase.getCounterClaims().stream()
                    .filter(counterClaim -> counterClaim.getStatus() == COUNTER_CLAIM_ISSUED)
                    .sorted(Comparator.comparing(CounterClaimEntity::getRank, nullsLast(naturalOrder())))
                    .map(counterClaim -> new LivePart(Kind.COUNTERCLAIM, counterClaim.getId(), "Counterclaim%s - %s"
                        .formatted(Optional.ofNullable(counterClaim.getRank()).map(rank -> " CC" + rank).orElse(""),
                            party(claim, counterClaim.getParty())))),
                enforcements(pcsCase))
            .flatMap(parts -> parts)
            .filter(part -> !resolved.contains(part.part()))
            .toList();
    }

    /**
     * The parts court staff chose for a final order, each still live, repeats counted once: an order not recorded as
     * final, or with no answer as older clients send, names none, and a final order names at least one.
     */
    public Set<CasePart> chosen(PcsCaseEntity pcsCase, Boolean finalOrder, List<CasePart> chosen) {
        if (!Boolean.TRUE.equals(finalOrder)) {
            if (chosen != null && !chosen.isEmpty()) {
                throw ExternalRejection.because(NOT_FINAL);
            }
            return Set.of();
        }
        List<CasePart> live = of(pcsCase).stream().map(LivePart::part).toList();
        if (chosen == null || chosen.isEmpty()) {
            throw ExternalRejection.because(live.isEmpty() ? NO_LIVE_PARTS : SELECT_PARTS);
        }
        if (!live.containsAll(chosen)) {
            throw ExternalRejection.because(NO_LONGER_LIVE);
        }
        return new LinkedHashSet<>(chosen);
    }

    /**
     * Records the chosen parts on the order, each with what the order decides about it: the claim it makes an order
     * on, an application it disposes of, and the counterclaims and enforcement applications it resolves. The claim
     * outcome records whether it is resolved, unknown when an older client did not say whether the order is final.
     */
    public void resolve(OrderEntity order, Boolean finalOrder, Set<CasePart> parts) {
        order.getClaimOutcomes().replaceAll((claimId, outcome) -> outcome.withFinallyResolves(
            finalOrder == null ? null : parts.contains(new CasePart(Kind.MAIN_CLAIM, claimId))));
        for (CasePart part : parts) {
            switch (part.kind()) {
                case MAIN_CLAIM -> {
                    if (!order.getClaimOutcomes().containsKey(part.id())) {
                        throw ExternalRejection.because(NO_ORDER_ON_CLAIM);
                    }
                }
                case GENERAL_APPLICATION -> {
                    if (order.getGenAppDecisions().put(part.id(), GenAppDecision.DISPOSED) == GenAppDecision.LISTED) {
                        throw ExternalRejection.because(LISTED_NOT_RESOLVED);
                    }
                }
                case COUNTERCLAIM -> order.getResolvedCounterClaims().add(part.id());
                case ENFORCEMENT -> order.getResolvedEnforcements().add(part.id());
                default -> throw new IllegalStateException("Unknown part " + part.kind());
            }
        }
    }

    /**
     * The party as the claim numbers them, as Claimant 1, or by name if they are not on the claim or it numbers only
     * claimants and defendants, for which the label is null.
     */
    private String party(ClaimEntity claim, PartyEntity party) {
        return claim.getClaimParties().stream()
            .filter(claimParty -> claimParty.getParty().getId().equals(party.getId()))
            .findFirst()
            .map(claimParty -> partyService.getPartyLabel(claim, party.getId()))
            .orElseGet(() -> partyService.getPartyName(party));
    }

    /**
     * The case's submitted enforcement applications, earliest first, each numbered among those of its type in the
     * order they were submitted, as "Warrant of possession 2 - submitted 2 November 2026", so two made the same day
     * differ and keep their labels as more are made.
     */
    private static Stream<LivePart> enforcements(PcsCaseEntity pcsCase) {
        Map<String, Integer> counts = new HashMap<>();
        List<LivePart> parts = new ArrayList<>();
        pcsCase.getEnforcementOrders().stream()
            .filter(enforcement -> SUBMITTED_ENFORCEMENT.contains(enforcement.getState()))
            .sorted(Comparator.comparing(LiveCaseParts::submitted, nullsLast(naturalOrder()))
                .thenComparing(EnforcementOrderEntity::getId))
            .forEach(enforcement -> {
                String type = type(enforcement);
                LocalDateTime submitted = submitted(enforcement);
                String label = "%s %d".formatted(type, counts.merge(type, 1, Integer::sum));
                parts.add(new LivePart(Kind.ENFORCEMENT, enforcement.getId(), submitted == null ? label
                    : "%s - submitted %s".formatted(label, SUBMITTED_ON.format(submitted))));
            });
        return parts.stream();
    }

    /**
     * The type of enforcement applied for, as its answers record it, or else as the details stored for that type, so
     * one record missing its answers does not stop court staff reviewing orders on the case.
     */
    private static String type(EnforcementOrderEntity enforcement) {
        return Optional.ofNullable(enforcement.getEnforcementOrder())
            .map(EnforcementOrder::getChooseEnforcementType)
            .map(DynamicStringList::getValueCode)
            .flatMap(code -> Arrays.stream(SelectEnforcementType.values())
                .filter(type -> type.name().equals(code)).findFirst())
            .or(() -> enforcement.getWarrantDetails() != null ? Optional.of(SelectEnforcementType.WARRANT)
                : enforcement.getWritDetails() != null ? Optional.of(SelectEnforcementType.WRIT)
                : enforcement.getWarrantOfRestitutionDetails() != null
                    ? Optional.of(SelectEnforcementType.WARRANT_OF_RESTITUTION) : Optional.empty())
            .map(SelectEnforcementType::getLabel)
            .orElse("Enforcement application");
    }

    private static LocalDateTime submitted(EnforcementOrderEntity enforcement) {
        return enforcement.getStatementOfTruth() == null ? null : enforcement.getStatementOfTruth().getCompletedDate();
    }
}
