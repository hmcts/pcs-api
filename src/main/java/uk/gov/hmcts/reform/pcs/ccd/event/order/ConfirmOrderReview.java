package uk.gov.hmcts.reform.pcs.ccd.event.order;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalEventId;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalRejection;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalStartRequest;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalStartResponse;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalSubmitRequest;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalSubmitResponse;
import uk.gov.hmcts.ccd.sdk.bankholidays.BankHolidays;
import uk.gov.hmcts.reform.pcs.camunda.TaskCompletionService;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.ReviewDate;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ApplicationDecision;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.CasePart;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ClaimOutcome;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.Issue;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.IssuedOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.ReviewDateEntry;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.GenAppDecision;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MoneyJudgment;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderLink;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.MoneyJudgmentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderClaim;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderGenApp;
import uk.gov.hmcts.reform.pcs.ccd.entity.OrderStepEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.model.OrderDocumentTaskData;
import uk.gov.hmcts.reform.pcs.ccd.repository.OrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReviewDateService;
import uk.gov.hmcts.reform.pcs.ccd.service.message.MessageService;
import uk.gov.hmcts.reform.pcs.ccd.service.order.OrderDocumentService;
import uk.gov.hmcts.reform.pcs.ccd.service.order.OrderSteps;
import uk.gov.hmcts.reform.pcs.idam.IdamUserIds;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.Action.RETURN_TO_JUDGE;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState.ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState.RETURNED_TO_JUDGE;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState.SUBMITTED_FOR_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.task.OrderDocumentGenerationComponent.ORDER_DOCUMENT_TASK_DESCRIPTOR;

/**
 * A caseworker reviews an order a judge submitted, opened from their Work Allocation task, and either
 * returns it to the judge with a query or issues it, with any changes they made. Issuing fixes what the
 * order's document says and schedules its generation; serving it is not built yet.
 */
@Component
@AllArgsConstructor
public class ConfirmOrderReview implements CCDConfig<PCSCase, State, UserRole> {

    /** As HDPI-8476 allows; the judge reads it on the order and the Messages tab, not in their task. */
    static final int QUERY_LIMIT = 30_000;
    public static final ExternalEventId<OrderStart, ConfirmOrderReviewRequest> CONFIRM_ORDER_REVIEW =
        ExternalEventId.of("ext:confirmOrderReview", OrderStart.class, ConfirmOrderReviewRequest.class);
    static final String NO_WORDING = "The order's wording did not load. Reload the review and issue the order again";
    static final String NO_PARTY_TO_SERVE = "Select who to serve the order on";
    static final String NO_CLAIM_OUTCOME = "Record what the order does";
    static final String INCOMPLETE_MONEY_JUDGMENT =
        "Record who each money judgment is between, its sums and how they are paid";
    static final String REMOVED_PARTY =
        "A party the order names has been removed from the case. Return the order to the judge to reconsider it";
    static final String RETURN_TO_JUDGE_TO_DECIDE = "Return the order to the judge with a query";
    static final String NOT_TRANSFERABLE =
        "Only a free-form order for outright possession says whether enforcement transfers to the High Court";
    static final String TASKS_OUTSTANDING =
        "You must complete all outstanding tasks before issuing this order and serving it on the parties";

    private final OrderRepository orderRepository;
    private final OrderSteps orderSteps;
    private final OrderCaseContext orderCaseContext;
    private final CaseReviewDateService caseReviewDateService;
    private final SchedulerClient schedulerClient;
    private final SecurityContextService securityContextService;
    private final OrderTasks orderTasks;
    private final TaskCompletionService taskCompletionService;
    private final MessageService messageService;
    private final OrderDocumentService orderDocumentService;
    private final FeatureToggleService featureToggleService;
    private final BankHolidays bankHolidays;
    private final LiveCaseParts liveCaseParts;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        configBuilder
            .externalEvent(CONFIRM_ORDER_REVIEW, this::submit)
            .forStates(
                State.CASE_ISSUED,
                State.CASE_PROGRESSION,
                State.JUDICIAL_REFERRAL,
                State.HEARING_READINESS,
                State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
                State.DECISION_OUTCOME
            )
            .name("Confirm order review")
            .showCondition(ShowConditions.featureFlagsEnabled(FeatureFlag.MAKE_ORDER))
            .grant(Permission.CRUD, CASEWORKER_ROLES)
            // Judges see in the case history when their orders were returned or issued.
            .grant(Set.of(Permission.R), JUDICIAL_HISTORY_ROLES)
            .onStart(this::start);
    }

    private ExternalStartResponse<OrderStart> start(ExternalStartRequest start) {
        MakeOrder.requireMakeOrder(featureToggleService);
        UUID orderId = start.clientContext().as(OrderLink.class).map(OrderLink::orderId)
            .orElseThrow(() -> ExternalRejection.because("Open the order to review from its task"));
        OrderEntity order = orderAwaitingReview(orderId, start.caseReference());
        // Only court staff choose the parts a final order resolves, so only their review works them out.
        PcsCaseEntity pcsCase = order.getPcsCase();
        return ExternalStartResponse.started(new OrderStart(
            OrderStart.Order.submitted(order, orderSteps.latest(order)),
            orderCaseContext.of(pcsCase, liveCaseParts.of(pcsCase)), OrderStart.Hearing.ofOrder(order), List.of(), null,
            OrderStart.judge(order.getAuthorName()),
            OrderStart.bankHolidays(bankHolidays)));
    }

    private ExternalSubmitResponse<State> submit(ExternalSubmitRequest<ConfirmOrderReviewRequest> submit) {
        MakeOrder.requireMakeOrder(featureToggleService);
        ConfirmOrderReviewRequest request = submit.payload();
        OrderEntity order = orderAwaitingReview(request.orderId(), submit.caseReference());
        OrderStepEntity submitted = orderSteps.latest(order, request.version());
        submit.afterCommit(taskCompletionService.complete(request.taskId()));
        UserInfo caseworker = securityContextService.getCurrentUserDetails();
        return request.action() == RETURN_TO_JUDGE
            ? returnToJudge(order, submitted, validQuery(request.queryToJudge()), caseworker)
            : issue(order, submitted, request.issue(), caseworker);
    }

    /** The order goes back as the judge submitted it, with the query the judge will read, kept on the Messages tab. */
    private ExternalSubmitResponse<State> returnToJudge(OrderEntity order, OrderStepEntity submitted, String query,
                                                        UserInfo caseworker) {
        OrderStepEntity returned = orderSteps.append(
            order, RETURNED_TO_JUDGE, IdamUserIds.normalise(caseworker.getUid()),
            OrderStepEntity.builder()
                .orderType(submitted.getOrderType())
                .formData(submitted.getFormData())
                .docweaveSnapshot(submitted.getDocweaveSnapshot())
                .messageEntry(messageService.recordOrderQuery(order, submitted.getCreatedAt(),
                    IdamUserIds.normalise(caseworker.getUid()), orderTasks.currentUserName("Court staff"), query)));
        orderTasks.askJudgeToChange(order.getPcsCase().getCaseReference(), returned);
        return ExternalSubmitResponse.accepted("Order returned to judge", "Returned an order to the judge");
    }

    /**
     * Records what the order says about each part of the case: what it decides about the claim and each application,
     * as issued, and whether court staff said it finally resolves the part. Their answer stands apart from the
     * decision, so a part the order decides nothing about is recorded only when they chose it, and each answer is
     * unknown when an older client did not say whether the order is final.
     */
    private static void recordParts(OrderEntity order, Issue issue, Set<CasePart> resolves) {
        Function<CasePart, Boolean> resolved = part -> issue.finalOrder() == null ? null : resolves.contains(part);
        Map<UUID, GenAppDecision> decisions = issue.order().applicationDecisions().stream()
            .collect(Collectors.toMap(ApplicationDecision::genAppId, ApplicationDecision::decision, (a, b) -> b));
        Stream.concat(decisions.keySet().stream(), ids(resolves, CasePart.Kind.GENERAL_APPLICATION)).distinct()
            .forEach(genAppId -> order.getGenApps().put(genAppId, new OrderGenApp(decisions.get(genAppId),
                resolved.apply(new CasePart(CasePart.Kind.GENERAL_APPLICATION, genAppId)))));
        ClaimEntity claim = order.getPcsCase().getMainClaim();
        if (claim != null) {
            // An order making no order on the claim records no outcome for it.
            ClaimOutcome outcome = issue.claimOutcome().kind() == ClaimOutcome.Kind.NO_ORDER
                ? null : issue.claimOutcome();
            Boolean resolvesClaim = resolved.apply(new CasePart(CasePart.Kind.MAIN_CLAIM, claim.getId()));
            if (outcome != null || Boolean.TRUE.equals(resolvesClaim)) {
                order.getClaims().put(claim.getId(),
                    new OrderClaim(outcome, resolvesClaim, issue.enforcementTransferred()));
            }
        }
        ids(resolves, CasePart.Kind.COUNTERCLAIM).forEach(order.getResolvedCounterClaims()::add);
        ids(resolves, CasePart.Kind.ENFORCEMENT).forEach(order.getResolvedEnforcements()::add);
    }

    private static Stream<UUID> ids(Set<CasePart> parts, CasePart.Kind kind) {
        return parts.stream().filter(part -> part.kind() == kind).map(CasePart::id);
    }

    private ExternalSubmitResponse<State> issue(OrderEntity order, OrderStepEntity submitted, Issue issue,
                                                UserInfo caseworker) {
        // The review page posts the wording its script built, as Docweave and as the HTML the document is made from.
        IssuedOrder issuing = issue.order();
        if (issuing == null || issuing.docweaveSnapshot() == null || issuing.docweaveSnapshot().isNull()
            || issuing.html() == null || issuing.html().isBlank()) {
            throw ExternalRejection.because(NO_WORDING);
        }
        if (!issue.nextStepsComplete()) {
            throw ExternalRejection.because(TASKS_OUTSTANDING);
        }
        if (issue.claimOutcome() == null || !issue.claimOutcome().complete()) {
            throw ExternalRejection.because(NO_CLAIM_OUTCOME);
        }
        // Court staff answer on transfer only for the judge's free-form order when it orders outright possession.
        if (issue.enforcementTransferred() != null && (submitted.getOrderType() != OrderType.FREE_FORM
            || issue.claimOutcome().kind() != ClaimOutcome.Kind.OUTRIGHT_POSSESSION)) {
            throw ExternalRejection.because(NOT_TRANSFERABLE);
        }
        // Which of the case's applications the order disposes of or lists, as issued: each still the order's to decide.
        orderTasks.requireDecidable(order.getPcsCase(), issuing.applicationDecisions(), RETURN_TO_JUDGE_TO_DECIDE);
        // Checked against the case as it is before this order decides anything on it.
        recordParts(order, issue, liveCaseParts.chosen(order.getPcsCase(), issue.finalOrder(), issue.finalParts()));
        order.setSeal(issue.seal());
        order.setMadeOn(OrderStart.Order.madeOn(order, submitted));
        if (!issue.serveAllParties()) {
            order.getServedParties().addAll(partiesToServe(order, issue.partiesToServe()));
        }
        order.setCosts(issue.costs());
        order.setRestitutionPermitted(issue.restitutionPermitted());
        order.setFinalOrder(issue.finalOrder());
        issue.moneyJudgments().stream()
            .map(judgment -> MoneyJudgmentEntity.of(order, validJudgment(order, judgment)))
            .forEach(order.getMoneyJudgments()::add);
        OrderStepEntity issued = orderSteps.append(order, ISSUED, IdamUserIds.normalise(caseworker.getUid()),
            OrderStepEntity.builder()
                .orderType(issue.order().orderType())
                .formData(issue.order().formData())
                .docweaveSnapshot(issue.order().docweaveSnapshot())
                .orderHtml(issue.order().html()));
        schedulerClient.scheduleIfNotExists(ORDER_DOCUMENT_TASK_DESCRIPTOR
            .instance(order.getId().toString())
            .data(new OrderDocumentTaskData(order.getId(), order.getPcsCase().getCaseReference(),
                caseworker.getUid(), caseworker.getGivenName(), caseworker.getFamilyName(),
                orderDocumentService.payload(order, issued)))
            .scheduledTo(Instant.now()));
        if (!issue.reviewDates().isEmpty()) {
            caseReviewDateService.addCaseReviewDates(order.getPcsCase().getCaseReference(),
                issue.reviewDates().stream().map(ConfirmOrderReview::toReviewDate).toList());
        }
        return ExternalSubmitResponse.accepted("Order issued", "Reviewed and issued an order");
    }

    /** A judgment that says what it needs, between the case's own parties that have not been removed. */
    private static MoneyJudgment validJudgment(OrderEntity order, MoneyJudgment judgment) {
        Set<UUID> caseParties = order.getPcsCase().getParties().stream().map(PartyEntity::getId)
            .collect(Collectors.toSet());
        if (!judgment.complete() || !caseParties.containsAll(judgment.debtors())
            || !caseParties.containsAll(judgment.creditors())) {
            throw ExternalRejection.because(INCOMPLETE_MONEY_JUDGMENT);
        }
        rejectRemoved(order, judgment.debtors());
        rejectRemoved(order, judgment.creditors());
        return judgment;
    }

    /** The case's parties court staff chose to serve the order on without notice, at least one, none removed. */
    private static List<PartyEntity> partiesToServe(OrderEntity order, List<UUID> chosen) {
        List<PartyEntity> parties = order.getPcsCase().getParties().stream()
            .filter(party -> chosen.contains(party.getId()))
            .toList();
        if (chosen.isEmpty() || parties.size() != Set.copyOf(chosen).size()) {
            throw ExternalRejection.because(NO_PARTY_TO_SERVE);
        }
        rejectRemoved(order, chosen);
        return parties;
    }

    /**
     * Refuses an order naming a party removed since the judge made it: the judge reconsiders an order whose parties
     * have changed, rather than court staff issuing it against someone no longer on the case.
     */
    private static void rejectRemoved(OrderEntity order, List<UUID> named) {
        if (order.getPcsCase().getParties().stream()
            .anyMatch(party -> party.isRemoved() && named.contains(party.getId()))) {
            throw ExternalRejection.because(REMOVED_PARTY);
        }
    }

    private OrderEntity orderAwaitingReview(UUID orderId, long caseReference) {
        return orderRepository
            .findByIdAndPcsCaseCaseReferenceAndState(orderId, caseReference, SUBMITTED_FOR_REVIEW)
            .orElseThrow(() -> ExternalRejection.because("The order is no longer waiting for review"));
    }

    private static String validQuery(String query) {
        if (query == null || query.isBlank()) {
            throw ExternalRejection.because("Enter a query for the judge");
        }
        if (query.length() > QUERY_LIMIT) {
            throw ExternalRejection.because("The query must be 30,000 characters or fewer");
        }
        return query;
    }

    private static ReviewDate toReviewDate(ReviewDateEntry entry) {
        return ReviewDate.builder()
            .date(entry.date())
            .reason(entry.reason())
            .description(entry.description())
            .build();
    }
}
