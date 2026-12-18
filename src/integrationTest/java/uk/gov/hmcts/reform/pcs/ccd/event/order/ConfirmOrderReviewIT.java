package uk.gov.hmcts.reform.pcs.ccd.event.order;

import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import uk.gov.hmcts.ccd.sdk.testing.ActorDetails;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport.Actor;
import uk.gov.hmcts.ccd.sdk.testing.ExternalEvent;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.Issue;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.IssuedOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.ReviewDateEntry;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ClaimOutcome;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MoneyJudgment;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.OrderChange;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.HearingChange;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart.Order;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderType;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.OrderEventIT;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static uk.gov.hmcts.reform.pcs.ccd.domain.ReviewReason.GENERAL_ORDER;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.Action.ISSUE;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.Action.RETURN_TO_JUDGE;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.Action.SAVE_DRAFT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.Action.SUBMIT_FOR_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderSeal.HIGH_COURT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState.ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState.RETURNED_TO_JUDGE;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState.SUBMITTED_FOR_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.event.order.ConfirmOrderReview.CONFIRM_ORDER_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.sendReplyMessage;
import static uk.gov.hmcts.reform.pcs.ccd.event.order.MakeOrder.MAKE_ORDER;

/**
 * Caseworkers review a submitted order through the confirm order review event as the frontend drives it,
 * naming the order in the client context, and return it to its judge or issue it.
 */
@DisplayName("Confirm order review")
class ConfirmOrderReviewIT extends OrderEventIT {

    private static final ClaimOutcome OTHER = ClaimOutcome.of(ClaimOutcome.Kind.OTHER);

    private static final String QUERY = "Which defendant does paragraph 2 mean?";

    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private IssuedCases cases;

    private long caseReference;
    private Actor judge;
    private Actor caseworker;
    private ExternalEvent<OrderStart, MakeOrderRequest> asJudge;
    private ExternalEvent<OrderStart, ConfirmOrderReviewRequest> asCaseworker;

    @BeforeEach
    void setUp() {
        caseReference = cases.issue();
        // Legacy IDAM accounts have numeric ids; review and return must work for them too.
        judge = events.registerActor(new ActorDetails(
            "123456", "judge@example.com", "A", "Judge", List.of("caseworker-pcs", "judiciary")));
        asJudge = events.external(caseReference, MAKE_ORDER).as(judge);
        caseworker = events.registerActor(new ActorDetails(
            "654321", "caseworker@example.com", "A", "Caseworker", List.of("caseworker-pcs")));
        asCaseworker = events.external(caseReference, CONFIRM_ORDER_REVIEW).as(caseworker);
    }

    @Test
    @DisplayName("shows the caseworker the order the judge submitted and the case, and lists it as waiting for review")
    void showsTheSubmittedOrderAndTheCase() {
        Order submitted = judgeSubmitsOrder("the judge's order");

        OrderStart start = asCaseworker.start();

        assertThat(start.order().id()).isEqualTo(submitted.id());
        assertThat(start.order().formData()).containsEntry("notes", "the judge's order");
        assertThat(start.caseContext().caseReference()).isEqualTo(caseReference);
        assertThat(start.caseContext().defendants()).extracting(Party::name).containsExactly(IssuedCases.DEFENDANT);
        // Made before the judge who made it, not the caseworker reviewing it.
        assertThat(start.judge()).isEqualTo("District Judge A Judge");
        assertThat(events.view(caseReference, caseworker).getOrderListMarkdown())
            .contains("Outright possession", "Waiting for review");
    }

    @Test
    @DisplayName("starts only the review of a chosen order that is waiting for one")
    void refusesToStartWithoutAnOrderAwaitingReview() {
        asJudge.submitExpectingSuccess(startDraft("still a draft"));

        assertThat(asCaseworker.startExpectingRejection())
            .containsExactly("Open the order to review from its task");
        choose(asJudge.start().order().id());
        assertThat(asCaseworker.startExpectingRejection())
            .containsExactly("The order is no longer waiting for review");
    }

    @Test
    @DisplayName("returns the order to the judge with a query, for them to change and submit for review again")
    void returnsTheOrderToTheJudge() {
        Order order = judgeSubmitsOrder("the judge's order");
        assertThat(asCaseworker.submitExpectingRejection(new ConfirmOrderReviewRequest(
            RETURN_TO_JUDGE, order.id(), order.version(), "staff-review", " ", null)).errors())
            .containsExactly("Enter a query for the judge");
        assertThat(asCaseworker.submitExpectingRejection(new ConfirmOrderReviewRequest(
            RETURN_TO_JUDGE, order.id(), order.version(), "staff-review", "q".repeat(30_001), null)).errors())
            .containsExactly("The query must be 30,000 characters or fewer");

        var outcome = asCaseworker.submitExpectingSuccess(returnToJudge(order));

        assertThat(outcome.changed("orders", OrderRow.class).state()).isEqualTo(RETURNED_TO_JUDGE);
        assertThat(outcome.audit().summary()).isEqualTo("Order returned to judge");
        assertThat(events.view(caseReference, caseworker).getCaseNotes()).isNullOrEmpty();
        // The step that returned the order carries the query, kept as a closed message: the order's task asks for it.
        assertThat(jdbcTemplate.queryForList("SELECT step.state, entry.sender_name, entry.body, "
            + "message.closed_at IS NOT NULL AS closed FROM order_steps step "
            + "JOIN case_message_entry entry ON entry.id = step.message_entry_id "
            + "JOIN case_message message ON message.id = entry.message_id WHERE step.order_id = ?", order.id()))
            .extracting(row -> row.get("state"), row -> row.get("sender_name"), row -> row.get("body"),
                row -> row.get("closed"))
            .containsExactly(tuple("RETURNED_TO_JUDGE", "A Caseworker", QUERY, true));
        assertThat(events.view(caseReference, judge).getOrderListMarkdown()).contains("Returned to judge");
        assertThat(asCaseworker.startExpectingRejection())
            .containsExactly("The order is no longer waiting for review");
        verify(taskManagementApi).completeTask(any(), any(), eq("staff-review"), any());
        // The judge reads the query on the order, where it can be as long as court staff need, not in their task.
        verify(camundaService).createTask(eq(caseReference), eq(TaskType.REVIEW_ORDER_QUERY),
            argThat(description -> description.contains("has returned your") && !description.contains(QUERY)),
            eq(judge.uid()));

        // The judge opens the order from their task, seeing the query, and can save changes to it.
        var asAuthor = asJudge.withClientContext(Map.of("orderId", order.id().toString()));
        asAuthor.submitExpectingSuccess(change(SAVE_DRAFT, asAuthor.start().order(), "half way"));
        Order saved = asAuthor.start().order();
        assertThat(saved.formData()).containsEntry("notes", "half way");
        assertThat(saved.queryFromCaseworker()).isEqualTo(QUERY);

        // Sent back, the order answers the query: amended or left as it is, with any reply.
        assertThat(asAuthor.submitExpectingRejection(change(SUBMIT_FOR_REVIEW, saved, "the defendant named",
            "judge-query")).errors())
            .containsExactly("Select whether you've amended the order or no change is needed");
        OrderRow resubmitted = asAuthor
            .submitExpectingSuccess(answering(saved, "the defendant named", "amended", "  Named the defendant.\n",
                "judge-query"))
            .changed("orders", OrderRow.class);
        assertThat(resubmitted.id()).isEqualTo(order.id());
        assertThat(resubmitted.state()).isEqualTo(SUBMITTED_FOR_REVIEW);
        Order toReview = asCaseworker.start().order();
        assertThat(toReview.formData()).containsEntry("notes", "the defendant named");
        // Court staff read the judge's answer beside their query, as the Messages tab keeps it.
        assertThat(toReview.queryFromCaseworker()).isEqualTo(QUERY);
        assertThat(closedMessages()).extracting(row -> row.get("sender_side"), row -> row.get("body"))
            .containsExactly(tuple("COURT_STAFF", QUERY),
                tuple("JUDGE", "Answer to your query: I've amended the order.\n\nNamed the defendant."));
        assertThat(asAuthor.startExpectingRejection())
            .containsExactly("The order is no longer waiting for you to change it");
        verify(taskManagementApi).completeTask(any(), any(), eq("judge-query"), any());
        verify(camundaService).createTask(eq(caseReference), eq(TaskType.CONFIRM_ORDER_REVIEW),
            contains("has changed an order that was returned to them"));

    }

    @Test
    @DisplayName("refuses an order sent for review without the wording its page builds, which could not be issued")
    void refusesToSendAnOrderWithoutWording() {
        asJudge.submitExpectingSuccess(startDraft("the judge's order"));
        Order draft = asJudge.start().order();

        assertThat(asJudge.submitExpectingRejection(new MakeOrderRequest(SUBMIT_FOR_REVIEW, new OrderChange(
            draft.id(), draft.version(), draft.orderType(), draft.formData(), NullNode.getInstance()), null))
            .errors()).containsExactly(MakeOrder.NO_WORDING);
    }

    @Test
    @DisplayName("refuses to issue an order without the wording its review page builds, leaving it to review again")
    void refusesToIssueAnOrderWithoutWording() {
        Order order = judgeSubmitsOrder("the judge's order");

        assertThat(asCaseworker.submitExpectingRejection(new ConfirmOrderReviewRequest(ISSUE, order.id(),
            order.version(), "staff-review", null, new Issue(
                new IssuedOrder(order.orderType(), order.formData(), null, null), List.of(), HIGH_COURT, true,
                List.of(), true, OTHER)))
            .errors()).containsExactly(ConfirmOrderReview.NO_WORDING);
        assertThat(asCaseworker.start().order().id()).isEqualTo(order.id());
    }

    @Test
    @DisplayName("dates an order made without a hearing the day its judge sent it, however much later it is reviewed")
    void datesTheOrderTheDayItWasSent() {
        Order sent = judgeSubmitsOrder("the judge's order");
        jdbcTemplate.update("UPDATE order_steps SET created_at = '2026-09-21T12:00:00Z' WHERE id = ?", sent.version());
        assertThat(asJudge.start().order().madeOn()).isNull();

        Order reviewed = asCaseworker.start().order();
        assertThat(reviewed.madeOn()).isEqualTo(LocalDate.of(2026, 9, 21));

        var issued = new IssuedOrder(OrderType.OUTRIGHT_POSSESSION, Map.of(), WORDING, "wording");
        asCaseworker.submitExpectingSuccess(new ConfirmOrderReviewRequest(ISSUE, reviewed.id(), reviewed.version(),
            "staff-review", null, new Issue(issued, List.of(), HIGH_COURT, true, List.of(), true, OTHER)));
        assertThat(jdbcTemplate.queryForObject("SELECT made_on FROM orders WHERE id = ?", LocalDate.class, sent.id()))
            .isEqualTo(reviewed.madeOn());
    }

    @Test
    @DisplayName("issues the order as the caseworker changed it, with its seal, and adds the review dates to the case")
    void issuesTheOrder() {
        Order order = judgeSubmitsOrder("the judge's order");
        var changed = new IssuedOrder(OrderType.SUSPENDED_POSSESSION, Map.of("notes", "the caseworker's order"),
            WORDING, "the caseworker's wording");
        var reviewDate = new ReviewDateEntry(LocalDate.of(2027, 1, 15), GENERAL_ORDER, "Check the rent is paid");

        var outcome = asCaseworker.submitExpectingSuccess(new ConfirmOrderReviewRequest(ISSUE, order.id(),
            order.version(), "staff-review", null,
            new Issue(changed, List.of(reviewDate), HIGH_COURT, true, List.of(), true, OTHER)));

        Issued issued = outcome.changed("orders", Issued.class);
        assertThat(issued.state()).isEqualTo(ISSUED);
        assertThat(issued.seal()).isEqualTo("HIGH_COURT");
        assertThat(outcome.audit().summary()).isEqualTo("Order issued");
        PCSCase view = events.view(caseReference, caseworker);
        assertThat(view.getOrderListMarkdown()).contains("Suspended possession", "Issued");
        assertThat(view.getCaseReviewDatesMarkdown())
            .contains("Review date 1", "15 Jan 2027", GENERAL_ORDER.getLabel(), "Check the rent is paid");
        verify(taskManagementApi).completeTask(any(), any(), eq("staff-review"), any());
        // Issued is final: neither the caseworker nor the judge can open the order again.
        assertThat(asCaseworker.startExpectingRejection())
            .containsExactly("The order is no longer waiting for review");
        assertThat(asJudge.withClientContext(Map.of("orderId", order.id().toString())).startExpectingRejection())
            .containsExactly("The order is no longer waiting for you to change it");
    }

    @Test
    @DisplayName("lists an issued order under its hearing as the caseworker issued it")
    void listsAnIssuedOrderUnderItsHearing() {
        int hearingId = cases.hearing(caseReference, LocalDateTime.of(2026, 9, 1, 10, 0), false);
        UUID orderId = asJudge.withClientContext(Map.of("hearingId", String.valueOf(hearingId)))
            .submitExpectingSuccess(new MakeOrderRequest(SUBMIT_FOR_REVIEW,
                new OrderChange(null, 0, OrderType.ADJOURNMENT, Map.of(), WORDING), null,
                new HearingChange(hearingId, null, null, null)))
            .changed("orders", OrderRow.class).id();
        choose(orderId);
        Order order = asCaseworker.start().order();
        asCaseworker.submitExpectingSuccess(new ConfirmOrderReviewRequest(ISSUE, order.id(), order.version(),
            "staff-review", null, new Issue(new IssuedOrder(OrderType.SUSPENDED_POSSESSION, Map.of(), WORDING,
                "the caseworker's wording"), List.of(), HIGH_COURT, true, List.of(), true, OTHER)));

        assertThat(asJudge.start().caseContext().hearings()).singleElement()
            .satisfies(hearing -> assertThat(hearing.orders()).singleElement().satisfies(made -> {
                assertThat(made.id()).isEqualTo(orderId);
                assertThat(made.orderType()).isEqualTo(OrderType.SUSPENDED_POSSESSION);
                assertThat(made.state()).isEqualTo(ISSUED);
                assertThat(made.documentId()).as("its document is made by a job").isNull();
            }));
    }

    @Test
    @DisplayName("records what every issued order decides about the claim, which it needs")
    void recordsWhatTheOrderDecidesAboutTheClaim() {
        Order order = judgeSubmitsOrder("the judge's order");
        var freeForm = new IssuedOrder(OrderType.FREE_FORM, Map.of(), WORDING, "the judge's wording");
        var outright = new ClaimOutcome(ClaimOutcome.Kind.OUTRIGHT_POSSESSION, false, LocalDate.of(2026, 12, 4),
            LocalTime.of(16, 0), ClaimOutcome.Grounds.MANDATORY, "Ground 8", null);

        assertThat(asCaseworker.submitExpectingRejection(new ConfirmOrderReviewRequest(ISSUE, order.id(),
            order.version(), "staff-review", null,
            new Issue(freeForm, List.of(), HIGH_COURT, true, List.of(), true, null)))
            .errors()).containsExactly(ConfirmOrderReview.NO_CLAIM_OUTCOME);
        // Possession is ordered forthwith or by a date, which an outright order must say.
        assertThat(asCaseworker.submitExpectingRejection(new ConfirmOrderReviewRequest(ISSUE, order.id(),
            order.version(), "staff-review", null, new Issue(freeForm, List.of(), HIGH_COURT, true, List.of(), true,
                ClaimOutcome.of(ClaimOutcome.Kind.OUTRIGHT_POSSESSION))))
            .errors()).containsExactly(ConfirmOrderReview.NO_CLAIM_OUTCOME);

        asCaseworker.submitExpectingSuccess(new ConfirmOrderReviewRequest(ISSUE, order.id(),
            order.version(), "staff-review", null,
            new Issue(freeForm, List.of(), HIGH_COURT, true, List.of(), true, outright)));

        // Recorded against the case's claim.
        assertThat(jdbcTemplate.queryForMap("SELECT oc.kind, oc.possession_forthwith, "
            + "oc.possession_date::text AS date, oc.possession_time::text AS time, oc.grounds, oc.grounds_details "
            + "FROM order_claim oc "
            + "JOIN claim c ON c.id = oc.claim_id JOIN pcs_case pc ON pc.id = c.case_id "
            + "WHERE oc.order_id = ? AND pc.case_reference = ?", order.id(), caseReference))
            .containsAllEntriesOf(Map.of("kind", "OUTRIGHT_POSSESSION", "possession_forthwith", false,
                "date", "2026-12-04", "time", "16:00:00", "grounds", "MANDATORY", "grounds_details", "Ground 8"));
        // The database holds possession to a date or forthwith, as the event does.
        assertThatThrownBy(() -> jdbcTemplate.update(
            "UPDATE order_claim SET possession_forthwith = true WHERE order_id = ?", order.id()))
            .hasMessageContaining("order_claim_outright_check");
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE order_claim SET kind = 'SUSPENDED_POSSESSION', "
            + "possession_date = NULL, possession_time = NULL WHERE order_id = ?", order.id()))
            .hasMessageContaining("order_claim_suspended_check");
        // A time is the time on the day possession is ordered by, so it needs that day.
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE order_claim SET possession_forthwith = true, "
            + "possession_date = NULL WHERE order_id = ?", order.id()))
            .hasMessageContaining("order_claim_possession_time_check");
    }

    @Test
    @DisplayName("records each money judgment between the case's parties, and restitution")
    void recordsMoneyJudgments() {
        Order order = judgeSubmitsOrder("the judge's order");
        var context = asCaseworker.start().caseContext();
        UUID claimant = UUID.fromString(context.claimants().getFirst().id());
        UUID defendant = UUID.fromString(context.defendants().getFirst().id());
        var freeForm = new IssuedOrder(OrderType.FREE_FORM, Map.of(), WORDING, "the judge's wording");

        // A judgment needs a debtor, and parties of the case.
        assertThat(asCaseworker.submitExpectingRejection(issuing(order, freeForm,
            List.of(new MoneyJudgment(BigDecimal.TEN, null, null, null, null, null, null, null, false,
                List.of(), List.of(claimant))))).errors())
            .containsExactly(ConfirmOrderReview.INCOMPLETE_MONEY_JUDGMENT);
        assertThat(asCaseworker.submitExpectingRejection(issuing(order, freeForm,
            List.of(new MoneyJudgment(BigDecimal.TEN, null, null, null, null, null, null, null, false,
                List.of(UUID.randomUUID()), List.of(claimant))))).errors())
            .containsExactly(ConfirmOrderReview.INCOMPLETE_MONEY_JUDGMENT);

        // Sums are in pounds and pence.
        assertThat(asCaseworker.submitExpectingRejection(issuing(order, freeForm,
            List.of(new MoneyJudgment(new BigDecimal("1.234"), null, null, null, null, null, null, null, false,
                List.of(defendant), List.of(claimant))))).errors())
            .containsExactly(ConfirmOrderReview.INCOMPLETE_MONEY_JUDGMENT);

        var arrears = new MoneyJudgment(new BigDecimal("2450.00"), new BigDecimal("12.50"),
            new BigDecimal("100.00"), LocalDate.of(2026, 12, 1), LocalDate.of(2027, 6, 1), new BigDecimal("50.00"),
            MoneyJudgment.InstalmentFrequency.MONTHLY, LocalDate.of(2027, 1, 1), true, List.of(defendant),
            List.of(claimant));
        asCaseworker.submitExpectingSuccess(issuing(order, freeForm, List.of(arrears)));

        assertThat(jdbcTemplate.queryForObject("SELECT restitution_permitted FROM orders WHERE id = ?",
            Boolean.class, order.id())).isTrue();
        assertThat(jdbcTemplate.queryForList("SELECT mj.arrears::text AS arrears, "
            + "mj.instalment_frequency, mj.suspended, mj.status, mjp.role, mjp.party_id FROM money_judgment mj "
            + "JOIN money_judgment_party mjp ON mjp.judgment_id = mj.id WHERE mj.order_id = ?", order.id()))
            .extracting(row -> row.get("arrears"), row -> row.get("instalment_frequency"),
                row -> row.get("suspended"), row -> row.get("status"), row -> row.get("role"),
                row -> row.get("party_id"))
            .containsExactlyInAnyOrder(
                tuple("2450.00", "MONTHLY", true, "ACTIVE", "DEBTOR", defendant),
                tuple("2450.00", "MONTHLY", true, "ACTIVE", "CREDITOR", claimant));
        // The database holds each way of paying in full, and a status date exactly when it is no longer active.
        assertThatThrownBy(() -> jdbcTemplate.update(
            "UPDATE money_judgment SET one_off_date = NULL WHERE order_id = ?", order.id()))
            .hasMessageContaining("money_judgment_one_off_check");
        assertThatThrownBy(() -> jdbcTemplate.update(
            "UPDATE money_judgment SET status = 'SATISFIED' WHERE order_id = ?", order.id()))
            .hasMessageContaining("money_judgment_status_date_check");
    }

    @Test
    @DisplayName("records an adjournment of the claim, and a transfer of enforcement to the High Court")
    void recordsAnAdjournmentAndATransferToTheHighCourt() {
        Order order = judgeSubmitsOrder("the judge's order");
        var freeForm = new IssuedOrder(OrderType.FREE_FORM, Map.of(), WORDING, "the judge's wording");

        asCaseworker.submitExpectingSuccess(new ConfirmOrderReviewRequest(ISSUE, order.id(), order.version(),
            "staff-review", null, new Issue(freeForm, List.of(), HIGH_COURT, true, List.of(), true,
                ClaimOutcome.of(ClaimOutcome.Kind.ADJOURNED_GENERALLY), List.of(), false, true)));

        assertThat(jdbcTemplate.queryForObject("SELECT kind FROM order_claim WHERE order_id = ?", String.class,
            order.id())).isEqualTo("ADJOURNED_GENERALLY");
        assertThat(jdbcTemplate.queryForObject("SELECT high_court_enforcement FROM orders WHERE id = ?",
            Boolean.class, order.id())).isTrue();
    }

    @Test
    @DisplayName("moves the case to all final orders when court staff say the order finally resolves the claim")
    void movesTheCaseToAllFinalOrdersWhenTheOrderResolvesTheClaim() {
        Order order = judgeSubmitsOrder("the judge's order");

        asCaseworker.submitExpectingSuccess(issuingWith(order, true));

        assertThat(caseState()).isEqualTo(State.ALL_FINAL_ORDERS_ISSUED.name());
    }

    @Test
    @DisplayName("leaves the case where it is when court staff do not say the order finally resolves the claim, "
        + "whatever it decides")
    void leavesTheCaseWhenTheOrderDoesNotResolveTheClaim() {
        String before = caseState();
        Order order = judgeSubmitsOrder("the judge's order");

        asCaseworker.submitExpectingSuccess(issuingWith(order, false));

        assertThat(caseState()).isEqualTo(before);
    }

    @Test
    @DisplayName("leaves the case where it is when an order resolves the claim but a counterclaim is still open")
    void leavesTheCaseWhileACounterclaimIsOpen() {
        String before = caseState();
        jdbcTemplate.update("INSERT INTO counter_claim (id, case_id, party_id, status, rank) "
            + "SELECT gen_random_uuid(), pc.id, p.id, 'COUNTER_CLAIM_ISSUED', 1 FROM pcs_case pc "
            + "JOIN party p ON p.case_id = pc.id WHERE pc.case_reference = ? LIMIT 1", caseReference);
        Order order = judgeSubmitsOrder("the judge's order");

        asCaseworker.submitExpectingSuccess(issuingWith(order, true));

        assertThat(caseState()).isEqualTo(before);
    }

    /** Issues an order that strikes out the claim, which court staff say finally resolves it or not. */
    private static ConfirmOrderReviewRequest issuingWith(Order order, boolean resolvesClaim) {
        return new ConfirmOrderReviewRequest(ISSUE, order.id(), order.version(), "staff-review", null,
            new Issue(new IssuedOrder(OrderType.FREE_FORM, Map.of(), WORDING, "the judge's wording"), List.of(),
                HIGH_COURT, true, List.of(), true, ClaimOutcome.of(ClaimOutcome.Kind.STRUCK_OUT), List.of(), false,
                false, resolvesClaim));
    }

    private String caseState() {
        return jdbcTemplate.queryForObject("SELECT state FROM ccd.case_data WHERE reference = ?", String.class,
            caseReference);
    }

    private static ConfirmOrderReviewRequest issuing(Order order, IssuedOrder issued, List<MoneyJudgment> judgments) {
        return new ConfirmOrderReviewRequest(ISSUE, order.id(), order.version(), "staff-review", null,
            new Issue(issued, List.of(), HIGH_COURT, true, List.of(), true, OTHER, judgments, true));
    }

    @Test
    @DisplayName("refuses to issue an order while court staff still have tasks to do, leaving it to review again")
    void refusesToIssueWithTasksOutstanding() {
        Order order = judgeSubmitsOrder("the judge's order");

        assertThat(asCaseworker.submitExpectingRejection(new ConfirmOrderReviewRequest(ISSUE, order.id(),
            order.version(), "staff-review", null, new Issue(
                new IssuedOrder(order.orderType(), order.formData(), WORDING, "the order"), List.of(), HIGH_COURT,
                true, List.of(), false, OTHER)))
            .errors()).containsExactly(ConfirmOrderReview.TASKS_OUTSTANDING);
        assertThat(asCaseworker.start().order().id()).isEqualTo(order.id());
    }

    @Test
    @DisplayName("keeps an order returned to the judge apart from their draft on the case: each opens, saves and is "
        + "sent as itself")
    void keepsAReturnedOrderApartFromTheJudgesDraft() {
        Order order = judgeSubmitsOrder("the judge's order");
        // With an order in review, the judge's next order is a new draft.
        asJudge.submitExpectingSuccess(startDraft("the next order"));
        final UUID draftId = asJudge.start().order().id();
        assertThat(draftId).isNotEqualTo(order.id());
        asCaseworker.submitExpectingSuccess(returnToJudge(order));

        // The returned order's task opens it, not the draft, which every other link opens.
        var asAuthor = asJudge.withClientContext(Map.of("orderId", order.id().toString()));
        Order returned = asAuthor.start().order();
        assertThat(returned.id()).isEqualTo(order.id());
        assertThat(returned.state()).isEqualTo(RETURNED_TO_JUDGE);
        assertThat(returned.queryFromCaseworker()).isEqualTo(QUERY);
        assertThat(asJudge.start().order().id()).isEqualTo(draftId);
        assertThat(asJudge.start().order().queryFromCaseworker()).isNull();

        // Saved, it is the same order, still returned, beside the draft.
        asAuthor.submitExpectingSuccess(change(SAVE_DRAFT, returned, "half way"));
        assertThat(asAuthor.start().order()).extracting(Order::id, Order::state, saved -> saved.formData().get("notes"))
            .containsExactly(order.id(), RETURNED_TO_JUDGE, "half way");
        asJudge.submitExpectingSuccess(change(SAVE_DRAFT, asJudge.start().order(), "the next order, changed"));
        assertThat(jdbcTemplate.queryForList("SELECT state FROM orders WHERE case_id = "
            + "(SELECT id FROM pcs_case WHERE case_reference = ?) ORDER BY state", String.class, caseReference))
            .containsExactly("DRAFT", "RETURNED_TO_JUDGE");

        // Sent again, it leaves the draft the judge's draft.
        assertThat(asAuthor.submitExpectingSuccess(answering(asAuthor.start().order(), "answered", "no-change", null,
            null))
            .changed("orders", OrderRow.class)).extracting(OrderRow::id, OrderRow::state)
            .containsExactly(order.id(), SUBMITTED_FOR_REVIEW);
        Order draft = asJudge.start().order();
        assertThat(draft.id()).isEqualTo(draftId);
        assertThat(draft.formData()).containsEntry("notes", "the next order, changed");
    }

    @Test
    @DisplayName("does not act on a copy of the order from before it was returned and resubmitted")
    void rejectsAStaleReview() {
        Order staleCopy = judgeSubmitsOrder("the judge's order");
        asCaseworker.submitExpectingSuccess(returnToJudge(staleCopy));
        var asAuthor = asJudge.withClientContext(Map.of("orderId", staleCopy.id().toString()));
        asAuthor.submitExpectingSuccess(answering(asAuthor.start().order(), "changed", "amended", null, null));

        assertThat(asCaseworker.submitExpectingRejection(returnToJudge(staleCopy)).errors())
            .containsExactly("The order has been updated by another user. Reload it and try again");
    }

    @Test
    @DisplayName("keeps each query, and each message the judge sends court staff with the order, on the Messages tab "
        + "as closed messages that came with the order, and keeps the judge's message on the order to send again")
    void keepsEachQueryAndJudgesMessageAsClosedMessages() {
        asJudge.submitExpectingSuccess(startDraft("the judge's order"));
        Order draft = asJudge.start().order();
        asJudge.submitExpectingSuccess(withStaffMessage(draft, "  Serve this by post.\n"));
        // Court staff read it from the order's review task, so it is closed and asks nothing of them.
        assertThat(events.view(caseReference, caseworker).getMessagesMarkdown())
            .contains("There are no open messages", "Message with the order written ", "Serve this by post.");
        assertThat(events.start(caseReference, sendReplyMessage.name()).as(caseworker).startExpectingSuccess()
            .caseData().getMessageReplyList().getListItems()).isEmpty();
        verify(camundaService, never()).createTask(eq(caseReference), eq(TaskType.REVIEW_MESSAGE_STAFF), any(),
            anyBoolean(), any());
        choose(draft.id());
        Order order = asCaseworker.start().order();
        asCaseworker.submitExpectingSuccess(returnToJudge(order));
        var asAuthor = asJudge.withClientContext(Map.of("orderId", order.id().toString()));
        Order returned = asAuthor.start().order();
        assertThat(returned.formData()).containsEntry("staff-message-text", "  Serve this by post.\n");
        asAuthor.submitExpectingSuccess(answering(returned, "the judge's order", "no-change",
            "Paragraph 2 means the first defendant.", null));
        Order resubmitted = asCaseworker.start().order();
        asCaseworker.submitExpectingSuccess(new ConfirmOrderReviewRequest(RETURN_TO_JUDGE, resubmitted.id(),
            resubmitted.version(), null, "Which defendant?", null));

        // The judge's own message is not a query they are asked to answer, and they answer the new query afresh.
        Order returnedAgain = asAuthor.start().order();
        assertThat(returnedAgain.queryFromCaseworker()).isEqualTo("Which defendant?");
        assertThat(returnedAgain.formData()).doesNotContainKeys("query-answer", "query-reply");
        assertThat(closedMessages())
            .extracting(row -> row.get("sender_side"), row -> row.get("body"), row -> row.get("closure_note"))
            .containsExactly(
                tuple("JUDGE", "Serve this by post.", "Sent with the order, which went to court staff to review"),
                tuple("COURT_STAFF", QUERY, "Sent with the order, which went back to its judge"),
                tuple("JUDGE", "Answer to your query: no change needed.\n\nParagraph 2 means the first defendant.",
                    "Sent with the order, which went to court staff to review"),
                tuple("COURT_STAFF", "Which defendant?", "Sent with the order, which went back to its judge"));
        assertThat(events.view(caseReference, caseworker).getMessagesMarkdown())
            .contains("There are no open messages", "Query on the order written ", QUERY,
                "Message with the order written ", "Paragraph 2 means the first defendant.");
    }

    @Test
    @DisplayName("keeps the judge's message once when they resubmit the order with it unchanged, and none for a draft "
        + "or an order sent without one")
    void keepsAnUnchangedMessageOnce() {
        asJudge.submitExpectingSuccess(startDraft("the judge's order"));
        Order draft = asJudge.start().order();
        // A draft is not sent to anyone, and an unticked message is not sent.
        asJudge.submitExpectingSuccess(new MakeOrderRequest(SAVE_DRAFT, new OrderChange(draft.id(), draft.version(),
            draft.orderType(), Map.of("staff-message", List.of("yes"), "staff-message-text", "Serve this by post."),
            draft.docweaveSnapshot()), null));
        draft = asJudge.start().order();
        asJudge.submitExpectingSuccess(new MakeOrderRequest(SUBMIT_FOR_REVIEW, new OrderChange(draft.id(),
            draft.version(), draft.orderType(), Map.of("staff-message-text", "Serve this by post."),
            draft.docweaveSnapshot()), null));
        assertThat(closedMessages()).isEmpty();
        choose(draft.id());
        asCaseworker.submitExpectingSuccess(returnToJudge(asCaseworker.start().order()));
        var asAuthor = asJudge.withClientContext(Map.of("orderId", draft.id().toString()));
        asAuthor.submitExpectingSuccess(answering(asAuthor.start().order(), "the judge's order", "no-change",
            "Serve this by post.", null));
        asCaseworker.submitExpectingSuccess(returnToJudge(asCaseworker.start().order()));

        asAuthor.submitExpectingSuccess(answering(asAuthor.start().order(), "the judge's order", "no-change",
            "Serve this by post.", null));

        assertThat(closedMessages()).extracting(row -> row.get("body"))
            .containsExactly(QUERY, "Answer to your query: no change needed.\n\nServe this by post.", QUERY);
        assertThat(jdbcTemplate.queryForList("SELECT DISTINCT message_entry_id FROM order_steps "
            + "WHERE order_id = ? AND state = 'SUBMITTED_FOR_REVIEW' AND message_entry_id IS NOT NULL",
            draft.id())).hasSize(1);
    }

    /** The case's closed messages, each with its one entry, oldest first. */
    private List<Map<String, Object>> closedMessages() {
        return jdbcTemplate.queryForList("SELECT entry.sender_side, entry.body, message.closure_note "
            + "FROM case_message message JOIN case_message_entry entry ON entry.message_id = message.id "
            + "JOIN pcs_case pc ON pc.id = message.case_id "
            + "WHERE pc.case_reference = ? AND message.closed_at IS NOT NULL ORDER BY entry.created_at", caseReference);
    }

    @Test
    @DisplayName("takes a query of up to 30,000 characters as typed, dated on the Messages tab by when the judge wrote "
        + "the order, and leaves it out of the judge's task")
    void takesALongQueryDatedByTheOrder() {
        Order order = judgeSubmitsOrder("the judge's order");
        // The judge wrote the order on an earlier day than court staff return it.
        jdbcTemplate.update("UPDATE order_steps SET created_at = '2026-03-01T10:00:00Z' "
            + "WHERE order_id = ? AND state = 'SUBMITTED_FOR_REVIEW'", order.id());
        String query = "Which defendant; paragraph 2 & \"costs\" (£250)?\n".repeat(700).substring(0, 30_000);

        asCaseworker.submitExpectingSuccess(new ConfirmOrderReviewRequest(
            RETURN_TO_JUDGE, order.id(), order.version(), "staff-review", query, null));

        assertThat(asJudge.withClientContext(Map.of("orderId", order.id().toString())).start().order()
            .queryFromCaseworker()).isEqualTo(query);
        assertThat(jdbcTemplate.queryForList("SELECT message.subject, entry.body FROM case_message message "
            + "JOIN case_message_entry entry ON entry.message_id = message.id "
            + "JOIN pcs_case pc ON pc.id = message.case_id WHERE pc.case_reference = ?", caseReference))
            .extracting(row -> row.get("subject"), row -> row.get("body"))
            .containsExactly(tuple("Query on the order written 1 Mar 2026", query));
        verify(camundaService).createTask(eq(caseReference), eq(TaskType.REVIEW_ORDER_QUERY),
            argThat(description -> description.contains(">Review the order</a>")
                && description.contains("ext:makeOrder?expected_sub=${[EXPECTED_SUB]}&amp;orderId=" + order.id())
                && !description.contains("Which defendant")),
            eq(judge.uid()));
    }

    /** The judge submits the order for review with a message for court staff. */
    private static MakeOrderRequest withStaffMessage(Order order, String message) {
        return new MakeOrderRequest(SUBMIT_FOR_REVIEW, new OrderChange(order.id(), order.version(), order.orderType(),
            Map.of("notes", "the judge's order", "staff-message", List.of("yes"), "staff-message-text", message),
            order.docweaveSnapshot()), null);
    }

    /** The judge submits an order for review, which the caseworker then chooses to review. */
    private Order judgeSubmitsOrder(String notes) {
        asJudge.submitExpectingSuccess(startDraft(notes));
        Order draft = asJudge.start().order();
        asJudge.submitExpectingSuccess(change(SUBMIT_FOR_REVIEW, draft, notes));
        choose(draft.id());
        return asCaseworker.start().order();
    }

    private static ConfirmOrderReviewRequest returnToJudge(Order order) {
        return new ConfirmOrderReviewRequest(RETURN_TO_JUDGE, order.id(), order.version(), "staff-review", QUERY, null);
    }

    /** The caseworker chooses an order to review, which the frontend names in the client context. */
    private void choose(UUID orderId) {
        asCaseworker = asCaseworker.withClientContext(Map.of("orderId", orderId.toString()));
    }

    /** The orders row once issued. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Issued(OrderState state, String seal) {
    }
}
