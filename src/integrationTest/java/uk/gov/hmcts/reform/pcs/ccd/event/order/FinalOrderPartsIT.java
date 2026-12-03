package uk.gov.hmcts.reform.pcs.ccd.event.order;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.ccd.sdk.testing.ExternalEvent;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ApplicationDecision;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.CasePart;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ClaimOutcome;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.Issue;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.IssuedOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart.LivePart;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart.Order;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderType;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.OrderEventIT;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.AWAITING_SUBMISSION_TO_HMCTS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.PENDING_CASE_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState.GEN_APP_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState.PENDING_GEN_APP_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType.ADJOURN;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.CasePart.Kind.COUNTERCLAIM;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.CasePart.Kind.GENERAL_APPLICATION;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.CasePart.Kind.MAIN_CLAIM;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.Action.ISSUE;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.GenAppDecision.DISPOSED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.Action.SUBMIT_FOR_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderSeal.COUNTY_COURT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState.COUNTER_CLAIM_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState.PENDING_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.event.order.ConfirmOrderReview.CONFIRM_ORDER_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.event.order.MakeOrder.MAKE_ORDER;

/** Court staff issuing a final order say which of the case's live parts it finally resolves. */
@DisplayName("Parts a final order resolves")
class FinalOrderPartsIT extends OrderEventIT {

    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private IssuedCases cases;
    @Autowired
    private EntityManager entityManager;

    private long caseReference;
    private ExternalEvent<OrderStart, MakeOrderRequest> asJudge;
    private ExternalEvent<OrderStart, ConfirmOrderReviewRequest> asCaseworker;

    @BeforeEach
    void setUp() {
        caseReference = cases.issue();
        asJudge = events.external(caseReference, MAKE_ORDER).as(events.registerActor("A", "Judge", "judiciary"));
        asCaseworker = events.external(caseReference, CONFIRM_ORDER_REVIEW)
            .as(events.registerActor("A", "Caseworker", "caseworker-pcs"));
    }

    @Test
    @DisplayName("offers each live part by its case label and records those the order finally resolves")
    void recordsTheChosenLiveParts() {
        cases.update(caseReference, pcsCase -> {
            PartyEntity claimant = party(pcsCase, IssuedCases.CLAIMANT);
            PartyEntity defendant = party(pcsCase, IssuedCases.DEFENDANT);
            // Two applications of the same kind, and one not yet issued, which is not live.
            pcsCase.addGenApp(adjournment(defendant, GEN_APP_ISSUED));
            pcsCase.addGenApp(adjournment(claimant, GEN_APP_ISSUED));
            pcsCase.addGenApp(adjournment(claimant, PENDING_GEN_APP_ISSUED));
            pcsCase.addCounterClaim(CounterClaimEntity.builder().party(defendant).status(COUNTER_CLAIM_ISSUED).build());
            pcsCase.addCounterClaim(CounterClaimEntity.builder().party(defendant).status(PENDING_REVIEW).build());
            addWarrant(pcsCase, warrant(), LocalDateTime.of(2026, 11, 2, 10, 0));
        });
        Order order = judgeSubmitsOrder();

        List<LivePart> live = asCaseworker.start().caseContext().liveParts();

        assertThat(live).extracting(LivePart::kind, LivePart::label).containsExactly(
            tuple(MAIN_CLAIM, "Main claim"),
            tuple(GENERAL_APPLICATION, "General application GA1 - Defendant 1"),
            tuple(GENERAL_APPLICATION, "General application GA2 - Claimant 1"),
            tuple(COUNTERCLAIM, "Counterclaim CC1 - Defendant 1"),
            tuple(CasePart.Kind.ENFORCEMENT, "Warrant of possession 1 - submitted 2 November 2026"));
        CasePart ga2 = live.get(2).part();
        CasePart counterclaim = live.get(3).part();
        CasePart warrant = live.get(4).part();
        // A part sent twice is recorded once.
        asCaseworker.submitExpectingSuccess(issuing(order, true, List.of(ga2, counterclaim, warrant, ga2)));

        assertThat(finalParts(order)).containsExactlyInAnyOrder(ga2, counterclaim, warrant);
        assertThat(claimFinallyResolved(order)).isFalse();
        // Once resolved, a part is not offered again.
        judgeSubmitsOrder();
        assertThat(asCaseworker.start().caseContext().liveParts())
            .extracting(LivePart::label).containsExactly("Main claim", "General application GA1 - Defendant 1");
    }

    @Test
    @DisplayName("keeps court staff's answer apart from what the order decides about each part")
    void keepsTheAnswerApartFromTheDecision() {
        cases.update(caseReference, pcsCase -> {
            pcsCase.addGenApp(adjournment(party(pcsCase, IssuedCases.DEFENDANT), GEN_APP_ISSUED));
            pcsCase.addGenApp(adjournment(party(pcsCase, IssuedCases.CLAIMANT), GEN_APP_ISSUED));
        });
        Order order = judgeSubmitsOrder();
        List<LivePart> live = asCaseworker.start().caseContext().liveParts();
        CasePart mainClaim = live.getFirst().part();
        CasePart ga1 = live.get(1).part();
        CasePart ga2 = live.get(2).part();

        // The order makes no order on the claim and does not deal with GA1, yet court staff say it resolves both;
        // it disposes of GA2, which they do not choose.
        asCaseworker.submitExpectingSuccess(issuing(order, true, List.of(mainClaim, ga1),
            List.of(new ApplicationDecision(ga2.id(), DISPOSED)), ClaimOutcome.of(ClaimOutcome.Kind.NO_ORDER)));

        assertThat(finalParts(order)).containsExactlyInAnyOrder(mainClaim, ga1);
        assertThat(jdbcTemplate.queryForList("SELECT gen_app_id, decision, finally_resolves FROM order_gen_app "
            + "WHERE order_id = ?", order.id()))
            .extracting(row -> row.get("gen_app_id"), row -> row.get("decision"), row -> row.get("finally_resolves"))
            .containsExactlyInAnyOrder(tuple(ga1.id(), null, true), tuple(ga2.id(), "DISPOSED", false));
        assertThat(jdbcTemplate.queryForMap("SELECT kind, finally_resolves FROM order_claim WHERE order_id = ?",
            order.id())).containsEntry("kind", null).containsEntry("finally_resolves", true);
        // An application an order has resolved or disposed of is no longer one to decide.
        judgeSubmitsOrder();
        assertThat(asCaseworker.start().caseContext().liveParts()).isEmpty();
    }

    @Test
    @DisplayName("leaves each part's record to say something, and the transfer answer to an outright order")
    void constrainsWhatIsRecordedAboutAPart() {
        Order order = judgeSubmitsOrder();
        asCaseworker.submitExpectingSuccess(issuing(order, false, List.of()));

        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE order_claim SET kind = NULL WHERE order_id = ?",
            order.id())).hasMessageContaining("order_claim_says_something_check");
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE order_claim SET enforcement_transferred = true "
            + "WHERE order_id = ?", order.id())).hasMessageContaining("order_claim_enforcement_transferred_check");
        assertThatThrownBy(() -> jdbcTemplate.update("INSERT INTO order_gen_app (order_id, gen_app_id) "
            + "VALUES (?, gen_random_uuid())", order.id())).hasMessageContaining("order_gen_app_says_something_check");
    }

    @Test
    @DisplayName("records the only live part, which court staff are not asked to choose")
    void recordsTheOnlyLivePart() {
        Order order = judgeSubmitsOrder();
        List<LivePart> live = asCaseworker.start().caseContext().liveParts();
        assertThat(live).extracting(LivePart::label).containsExactly("Main claim");

        asCaseworker.submitExpectingSuccess(issuing(order, true, List.of(live.getFirst().part())));

        assertThat(finalParts(order)).containsExactly(live.getFirst().part());
        assertThat(finalOrder(order)).isTrue();
        assertThat(claimFinallyResolved(order)).isTrue();
    }

    @Test
    @DisplayName("records an order that resolves no part as not final, with no parts")
    void recordsANonFinalOrder() {
        Order order = judgeSubmitsOrder();
        CasePart mainClaim = asCaseworker.start().caseContext().liveParts().getFirst().part();

        assertThat(asCaseworker.submitExpectingRejection(issuing(order, false, List.of(mainClaim))).errors())
            .containsExactly(LiveCaseParts.NOT_FINAL);
        asCaseworker.submitExpectingSuccess(issuing(order, false, List.of()));

        assertThat(finalOrder(order)).isFalse();
        assertThat(finalParts(order)).isEmpty();
        assertThat(claimFinallyResolved(order)).isFalse();
    }

    @Test
    @DisplayName("refuses a final order naming no part, or a part that is not live on the case, recording nothing")
    void refusesPartsThatAreNotLive() {
        Order order = judgeSubmitsOrder();
        CasePart mainClaim = asCaseworker.start().caseContext().liveParts().getFirst().part();
        long otherCase = cases.issue();
        CasePart otherCasesClaim = new CasePart(MAIN_CLAIM, jdbcTemplate.queryForObject("SELECT c.id FROM claim c "
            + "JOIN pcs_case pc ON pc.id = c.case_id WHERE pc.case_reference = ?", UUID.class, otherCase));

        assertThat(asCaseworker.submitExpectingRejection(issuing(order, true, List.of())).errors())
            .containsExactly(LiveCaseParts.SELECT_PARTS);
        assertThat(asCaseworker.submitExpectingRejection(issuing(order, true, List.of(otherCasesClaim))).errors())
            .containsExactly(LiveCaseParts.NO_LONGER_LIVE);
        assertThat(asCaseworker.submitExpectingRejection(issuing(order, true,
            List.of(new CasePart(GENERAL_APPLICATION, mainClaim.id())))).errors())
            .containsExactly(LiveCaseParts.NO_LONGER_LIVE);

        // Another order finally resolves the main claim while this one is in review.
        Order other = judgeSubmitsOrder();
        asCaseworker.submitExpectingSuccess(issuing(other, true, List.of(mainClaim)));
        choose(order);
        assertThat(asCaseworker.start().caseContext().liveParts()).isEmpty();
        assertThat(asCaseworker.submitExpectingRejection(issuing(order, true, List.of(mainClaim))).errors())
            .containsExactly(LiveCaseParts.NO_LONGER_LIVE);
        assertThat(asCaseworker.submitExpectingRejection(issuing(order, true, List.of())).errors())
            .containsExactly(LiveCaseParts.NO_LIVE_PARTS);

        assertThat(finalParts(order)).isEmpty();
        assertThat(asCaseworker.start().order().id()).isEqualTo(order.id());
    }

    @Test
    @DisplayName("refuses a final order that does not say which parts, but issues one from a client with no answer")
    void refusesAFinalOrderWithoutItsParts() {
        Order order = judgeSubmitsOrder();

        assertThat(asCaseworker.submitExpectingRejection(issuing(order, true, null)).errors())
            .containsExactly(LiveCaseParts.SELECT_PARTS);
        asCaseworker.submitExpectingSuccess(issuing(order, null, null));

        assertThat(finalOrder(order)).isNull();
        assertThat(finalParts(order)).isEmpty();
        assertThat(claimFinallyResolved(order)).isNull();
    }

    @Test
    @DisplayName("tells apart enforcement applications of a type made the same day, and labels one missing its answers")
    void labelsEachEnforcementApplication() {
        cases.update(caseReference, pcsCase -> {
            addWarrant(pcsCase, warrant(), LocalDateTime.of(2026, 11, 2, 15, 0));
            addWarrant(pcsCase, warrant(), LocalDateTime.of(2026, 11, 2, 10, 0));
            // Stored without its type answer, as older records may be.
            addWarrant(pcsCase, EnforcementOrder.builder().build(), LocalDateTime.of(2026, 11, 3, 9, 0));
            // A draft the claimant has not submitted is not a part of the case.
            pcsCase.getEnforcementOrders().add(EnforcementOrderEntity.builder().pcsCase(pcsCase)
                .state(AWAITING_SUBMISSION_TO_HMCTS).enforcementOrder(warrant()).build());
        });
        judgeSubmitsOrder();

        assertThat(asCaseworker.start().caseContext().liveParts()).extracting(LivePart::label).containsExactly(
            "Main claim", "Warrant of possession 1 - submitted 2 November 2026",
            "Warrant of possession 2 - submitted 2 November 2026",
            "Enforcement application 1 - submitted 3 November 2026");
    }

    private Order judgeSubmitsOrder() {
        asJudge.submitExpectingSuccess(startDraft("the judge's order"));
        Order draft = asJudge.start().order();
        asJudge.submitExpectingSuccess(change(SUBMIT_FOR_REVIEW, draft, "the judge's order"));
        choose(draft);
        return asCaseworker.start().order();
    }

    private void choose(Order order) {
        asCaseworker = asCaseworker.withClientContext(Map.of("orderId", order.id().toString()));
    }

    private static ConfirmOrderReviewRequest issuing(Order order, Boolean finalOrder, List<CasePart> parts) {
        return issuing(order, finalOrder, parts, List.of());
    }

    private static ConfirmOrderReviewRequest issuing(Order order, Boolean finalOrder, List<CasePart> parts,
                                                     List<ApplicationDecision> decisions) {
        return issuing(order, finalOrder, parts, decisions, ClaimOutcome.of(ClaimOutcome.Kind.OTHER));
    }

    private static ConfirmOrderReviewRequest issuing(Order order, Boolean finalOrder, List<CasePart> parts,
                                                     List<ApplicationDecision> decisions, ClaimOutcome outcome) {
        var issued = new IssuedOrder(OrderType.FREE_FORM, Map.of(), WORDING, "the order", decisions);
        return new ConfirmOrderReviewRequest(ISSUE, order.id(), order.version(), null, null, new Issue(issued,
            List.of(), COUNTY_COURT, true, List.of(), true, outcome, null, null, false, finalOrder, parts, null));
    }

    private Boolean finalOrder(Order order) {
        return jdbcTemplate.queryForObject("SELECT final_order FROM orders WHERE id = ?", Boolean.class, order.id());
    }

    /** The parts the order finally resolves, each read from the record of what the order decides about it. */
    private List<CasePart> finalParts(Order order) {
        return jdbcTemplate.query("SELECT 'MAIN_CLAIM' AS kind, claim_id AS id FROM order_claim "
                + "WHERE order_id = ? AND finally_resolves "
                + "UNION ALL SELECT 'GENERAL_APPLICATION', gen_app_id FROM order_gen_app "
                + "WHERE order_id = ? AND finally_resolves "
                + "UNION ALL SELECT 'COUNTERCLAIM', counter_claim_id FROM order_counter_claim WHERE order_id = ? "
                + "UNION ALL SELECT 'ENFORCEMENT', enf_application_id FROM order_enf_application WHERE order_id = ?",
            (row, i) -> new CasePart(CasePart.Kind.valueOf(row.getString("kind")), row.getObject("id", UUID.class)),
            order.id(), order.id(), order.id(), order.id());
    }

    private Boolean claimFinallyResolved(Order order) {
        return jdbcTemplate.queryForObject("SELECT finally_resolves FROM order_claim WHERE order_id = ?",
            Boolean.class, order.id());
    }

    private static PartyEntity party(PcsCaseEntity pcsCase, String name) {
        return pcsCase.getParties().stream()
            .filter(party -> name.equals(party.getOrgName()) || name.equals(party.getFirstName() + " "
                + party.getLastName()))
            .findFirst().orElseThrow();
    }

    private static GenAppEntity adjournment(PartyEntity applicant, GenAppState state) {
        return GenAppEntity.builder().party(applicant).type(ADJOURN).state(state)
            .applicationSubmittedDate(LocalDateTime.of(2026, 10, 1, 9, 30)).build();
    }

    /** An enforcement application the claimant submitted on the case's claim, as enforcing the order stores it. */
    private void addWarrant(PcsCaseEntity pcsCase, EnforcementOrder answers, LocalDateTime submitted) {
        var statementOfTruth = StatementOfTruthEntity.builder().accepted(YesOrNo.YES).fullName("A Solicitor")
            .completedDate(submitted).build();
        entityManager.persist(statementOfTruth);
        pcsCase.getEnforcementOrders().add(EnforcementOrderEntity.builder().pcsCase(pcsCase)
            .state(PENDING_CASE_ISSUED).statementOfTruth(statementOfTruth).enforcementOrder(answers).build());
    }

    private static EnforcementOrder warrant() {
        return EnforcementOrder.builder().chooseEnforcementType(DynamicStringList.builder()
            .value(DynamicStringListElement.builder().code("WARRANT").label("Warrant of possession").build())
            .build()).build();
    }
}
