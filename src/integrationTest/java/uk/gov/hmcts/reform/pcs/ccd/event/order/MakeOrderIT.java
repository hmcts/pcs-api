package uk.gov.hmcts.reform.pcs.ccd.event.order;

import com.fasterxml.jackson.databind.node.TextNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport.Actor;
import uk.gov.hmcts.ccd.sdk.testing.ExternalEvent;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.OrderChange;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart.Order;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderType;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.OrderEventIT;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.Action.SAVE_DRAFT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.Action.SUBMIT_FOR_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState.SUBMITTED_FOR_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState.COUNTER_CLAIM_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState.PENDING_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.event.order.ConfirmOrderReview.CONFIRM_ORDER_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.event.order.MakeOrder.MAKE_ORDER;
import static uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry.ENGLAND;

/**
 * Judges make orders through the make order event as the frontend drives it. The form is opaque to
 * pcs-api, so a single note stands in for it.
 */
@DisplayName("Make an order")
class MakeOrderIT extends OrderEventIT {

    private static final String JRD_USERS = "/refdata/judicial/users";

    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private IssuedCases cases;
    @Autowired
    @Qualifier("systemUpdateUserTokenProvider")
    private IdamTokenProvider systemUserTokenProvider;

    private long caseReference;
    private Actor firstJudge;
    private Actor secondJudge;
    private ExternalEvent<OrderStart, MakeOrderRequest> asFirstJudge;
    private ExternalEvent<OrderStart, MakeOrderRequest> asSecondJudge;

    @BeforeEach
    void setUp() {
        doReturn("Bearer judicial-test-token").when(systemUserTokenProvider).getAuthToken();
        caseReference = cases.issue();
        firstJudge = events.registerActor("First", "Judge", "caseworker-pcs", "judge");
        asFirstJudge = events.external(caseReference, MAKE_ORDER).as(firstJudge);
        secondJudge = events.registerActor("Second", "Judge", "caseworker-pcs", "judiciary");
        asSecondJudge = events.external(caseReference, MAKE_ORDER).as(secondJudge);
    }

    @Test
    @DisplayName("refuses making and reviewing orders while making orders is off")
    void refusedWhenMakeOrderIsOff() {
        doReturn(false).when(featureToggleService).isEnabled(FeatureFlag.MAKE_ORDER);

        assertThat(asFirstJudge.startExpectingRejection()).containsExactly(MakeOrder.NOT_AVAILABLE);
        assertThat(events.external(caseReference, CONFIRM_ORDER_REVIEW)
            .as(events.registerActor("A", "Caseworker", "caseworker-pcs")).startExpectingRejection())
            .containsExactly(MakeOrder.NOT_AVAILABLE);
    }

    @Test
    @DisplayName("refuses to start an order for a hearing centre administrator")
    void refusesToStartForCourtStaff() {
        var administrator = events.registerActor("Hearing Centre", "Administrator",
            "caseworker-pcs", "hearing-centre-admin");

        assertThat(events.external(caseReference, MAKE_ORDER).as(administrator).startExpectingRejection())
            .containsExactly(MakeOrder.NOT_PERMITTED);
    }

    @Test
    @DisplayName("shows the judge the property and parties of the claim")
    void showsThePropertyAndPartiesOfTheClaim() {
        PCSCase claim = cases.claim(ENGLAND);

        var start = events.external(cases.issue(claim), MAKE_ORDER).as(firstJudge).start();
        var context = start.caseContext();

        assertThat(context.propertyAddress().getPostCode()).isEqualTo(claim.getPropertyAddress().getPostCode());
        // The order is made before the judge making it.
        assertThat(start.judge()).isEqualTo("[judge’s name and title]");
        // England and Wales's bank holidays, from the SDK's copy of GOV.UK's as tests fetch none.
        assertThat(start.bankHolidays()).contains(LocalDate.of(2026, 12, 25)).doesNotContain(LocalDate.of(2026, 1, 2));
        assertThat(context.claimants()).extracting(Party::name).containsExactly(IssuedCases.CLAIMANT);
        assertThat(context.defendants()).extracting(Party::name).containsExactly(IssuedCases.DEFENDANT);
    }

    @Test
    @DisplayName("uses each judge's own reference data and reuses it on later starts")
    void usesCachedJudicialProfiles() {
        stubJudicialProfile(firstJudge, "Mr", "Deputy District Judge", "Preferred");
        stubJudicialProfile(secondJudge, "His Honour Judge", "Circuit Judge (sitting in retirement)", "Second");

        assertThat(asFirstJudge.start().judge()).isEqualTo("Deputy District Judge Preferred Judge");
        assertThat(asSecondJudge.start().judge()).isEqualTo("His Honour Judge Second Judge");
        assertThat(asFirstJudge.start().judge()).isEqualTo("Deputy District Judge Preferred Judge");

        JUDICIAL_REFERENCE_DATA.verify(1, postRequestedFor(urlEqualTo(JRD_USERS))
            .withRequestBody(equalToJson(judicialRequest(firstJudge))));
    }

    private static void stubJudicialProfile(Actor judge, String title, String appointment, String knownAs) {
        JUDICIAL_REFERENCE_DATA.stubFor(post(JRD_USERS)
            .withHeader("Authorization", equalTo("Bearer judicial-test-token"))
            .withHeader("Accept", equalTo("application/vnd.jrd.api+json;Version=2.0"))
            .withRequestBody(equalToJson(judicialRequest(judge)))
            .willReturn(okJson("""
                [{
                  "sidam_id": "%s",
                  "title": "%s",
                  "known_as": "%s",
                  "surname": "Judge",
                  "full_name": "Mr Full Name",
                  "active_flag": "true",
                  "deleted_flag": "null",
                  "appointments": [
                    {"appointment": "Retired title", "is_principal_appointment": "true", "end_date": "2001-01-01"},
                    {"appointment": "Other title", "is_principal_appointment": "false"},
                    {"appointment": "%s", "is_principal_appointment": "true", "start_date": "2001-01-01"}
                  ]
                }]
                """.formatted(judge.uid(), title, knownAs, appointment))
                .withHeader("Content-Type", "application/vnd.jrd.api+json;Version=2.0")));
    }

    private static String judicialRequest(Actor judge) {
        return "{\"sidam_ids\":[\"%s\"]}".formatted(judge.uid());
    }

    @Test
    @DisplayName("says whose counterclaims are issued")
    void saysWhoseCounterclaimsAreIssued() {
        assertThat(asFirstJudge.start().caseContext().counterclaimants()).isEmpty();

        cases.update(caseReference, pcsCase -> {
            PartyEntity defendant = pcsCase.getParties().stream()
                .filter(party -> party.getOrgName() == null).findFirst().orElseThrow();
            pcsCase.addCounterClaim(CounterClaimEntity.builder().party(defendant).status(PENDING_REVIEW).build());
        });
        assertThat(asFirstJudge.start().caseContext().counterclaimants()).isEmpty();

        cases.update(caseReference, pcsCase -> pcsCase.getCounterClaims().getFirst().setStatus(COUNTER_CLAIM_ISSUED));
        OrderStart.CaseContext context = asFirstJudge.start().caseContext();
        assertThat(context.counterclaimants()).extracting(UUID::toString)
            .containsExactly(context.defendants().getFirst().id());
    }

    @Test
    @DisplayName("names a defendant the claimant could not name as a person unknown")
    void namesAnUnnamedDefendantAsAPersonUnknown() {
        long caseReference = cases.issue(cases.claim(ENGLAND),
            PartyEntity.builder().nameKnown(VerticalYesNo.NO).build());

        var context = events.external(caseReference, MAKE_ORDER).as(firstJudge).start().caseContext();

        assertThat(context.defendants()).extracting(Party::name).containsExactly("Person unknown");
    }

    @Test
    @DisplayName("gives each judge their own draft on the same case")
    void eachJudgeKeepsTheirOwnDraft() {
        asFirstJudge.submitExpectingSuccess(startDraft("first judge's draft"));
        asSecondJudge.submitExpectingSuccess(startDraft("second judge's draft"));

        assertThat(workingDraft(asFirstJudge)).isEqualTo("first judge's draft");
        assertThat(workingDraft(asSecondJudge)).isEqualTo("second judge's draft");
    }

    @Test
    @DisplayName("does not let a judge change another judge's draft")
    void rejectsAChangeToAnotherJudgesDraft() {
        asFirstJudge.submitExpectingSuccess(startDraft("first judge's draft"));
        Order firstJudgesDraft = asFirstJudge.start().order();

        assertThat(asSecondJudge.submitExpectingRejection(change(SAVE_DRAFT, firstJudgesDraft, "overwritten")).errors())
            .containsExactly("The order draft does not exist for this case");
        assertThat(workingDraft(asFirstJudge)).isEqualTo("first judge's draft");
    }

    @Test
    @DisplayName("keeps the order type, form and document a judge saves as their working order")
    void savesADraft() {
        asFirstJudge.submitExpectingSuccess(startDraft("first version"));
        Order draft = asFirstJudge.start().order();
        var document = TextNode.valueOf("the order document");

        asFirstJudge.submitExpectingSuccess(new MakeOrderRequest(SAVE_DRAFT, new OrderChange(draft.id(),
            draft.version(), OrderType.SUSPENDED_POSSESSION, Map.of("notes", "second version"), document), null));

        Order saved = asFirstJudge.start().order();
        assertThat(saved.orderType()).isEqualTo(OrderType.SUSPENDED_POSSESSION);
        assertThat(saved.formData()).containsEntry("notes", "second version");
        assertThat(saved.docweaveSnapshot()).isEqualTo(document);
        verifyNoInteractions(camundaService);
    }

    @Test
    @DisplayName("lists the judge's draft on the orders tab, and starts it again when it is chosen")
    void listsTheDraftOnTheOrdersTab() {
        asFirstJudge.submitExpectingSuccess(startDraft("first version"));
        Order draft = asFirstJudge.start().order();

        assertThat(events.view(caseReference, secondJudge).getOrderListMarkdown())
            .contains("Outright possession", "Draft");

        assertThat(asFirstJudge.withClientContext(Map.of("orderId", draft.id().toString())).start().order().formData())
            .containsEntry("notes", "first version");
    }

    @Test
    @DisplayName("does not let an out-of-date copy of a draft overwrite a newer save")
    void rejectsAStaleChange() {
        asFirstJudge.submitExpectingSuccess(startDraft("first version"));
        Order staleCopy = asFirstJudge.start().order();
        asFirstJudge.submitExpectingSuccess(change(SAVE_DRAFT, staleCopy, "second version"));

        assertThat(asFirstJudge.submitExpectingRejection(change(SAVE_DRAFT, staleCopy, "stale version")).errors())
            .containsExactly("The order has been updated by another user. Reload it and try again");
        assertThat(workingDraft(asFirstJudge)).isEqualTo("second version");
    }

    @Test
    @DisplayName("submits the judge's draft for review, recording it in the case history as theirs")
    void submitsADraftForReview() {
        asFirstJudge.submitExpectingSuccess(startDraft("draft"));
        Order draft = asFirstJudge.start().order();

        var submission = asFirstJudge.submitExpectingSuccess(change(SUBMIT_FOR_REVIEW, draft, "final"));

        OrderRow submitted = submission.changed("orders", OrderRow.class);
        assertThat(submitted.id()).isEqualTo(draft.id());
        assertThat(submitted.state()).isEqualTo(SUBMITTED_FOR_REVIEW);
        assertThat(asFirstJudge.start().order().id()).as("no working draft after submission").isNull();
        assertThat(submission.audit().summary()).isEqualTo("Order submitted for review");
        assertThat(submission.audit().userId()).isEqualTo(firstJudge.uid());
        verify(camundaService).createTask(eq(caseReference), eq(TaskType.CONFIRM_ORDER_REVIEW),
            contains("has submitted an order for review"));
        // The submitted order is out of the judge's hands, and they can start their next one.
        assertThat(asFirstJudge.submitExpectingRejection(change(SAVE_DRAFT, draft, "changed")).errors())
            .containsExactly("The order draft does not exist for this case");
        asFirstJudge.submitExpectingSuccess(startDraft("next order"));
        assertThat(workingDraft(asFirstJudge)).isEqualTo("next order");
    }

    @Test
    @DisplayName("opens an order by its id only for its own judge, on its own case")
    void opensAnOrderOnlyForItsJudgeOnItsCase() {
        asFirstJudge.submitExpectingSuccess(startDraft("first judge's draft"));
        Map<String, Object> link = Map.of("orderId", asFirstJudge.start().order().id().toString());

        assertThat(asSecondJudge.withClientContext(link).startExpectingRejection())
            .containsExactly("The order is no longer waiting for you to change it");
        assertThat(events.external(cases.issue(), MAKE_ORDER).as(firstJudge).withClientContext(link)
            .startExpectingRejection()).containsExactly("The order is no longer waiting for you to change it");
    }

    @Test
    @DisplayName("rejects an unsupported action without changing the saved draft")
    void refusesUnsupportedAction() {
        asFirstJudge.submitExpectingSuccess(startDraft("saved wording"));
        Order draft = asFirstJudge.start().order();
        assertThat(asFirstJudge.submitExpectingRejection(new MakeOrderRequest(null,
            new OrderChange(draft.id(), draft.version(), OrderType.ADJOURNMENT, Map.of("notes", "changed"), WORDING),
            null)).errors()).containsExactly("Select whether to save the draft or send the order for review");
        assertThat(asFirstJudge.start().order()).isEqualTo(draft);
    }

    /** The note on the judge's working draft. */
    private static Object workingDraft(ExternalEvent<OrderStart, MakeOrderRequest> judge) {
        return judge.start().order().formData().get("notes");
    }
}
