package uk.gov.hmcts.reform.pcs.ccd.service.order;

import com.github.kagkarlsson.scheduler.ScheduledExecution;
import feign.FeignException;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.serializer.JacksonSerializer;
import org.springframework.beans.factory.annotation.Autowired;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport.Actor;
import uk.gov.hmcts.ccd.sdk.testing.ExternalEvent;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.DynamicList;
import uk.gov.hmcts.ccd.sdk.type.DynamicListElement;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.docassembly.domain.OutputType;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WelshTranslationUpload;
import uk.gov.hmcts.reform.pcs.ccd.domain.documentamend.DocumentAmendDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.documentupload.CaseworkerDocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.Issue;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.IssuedOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.OrderChange;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart.Order;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ClaimOutcome;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderType;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MoneyJudgment;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderCosts;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentAmendService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.model.OrderDocumentTaskData;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.OrderEventIT;
import uk.gov.hmcts.reform.pcs.document.model.order.OrderDocumentPayload;
import uk.gov.hmcts.reform.pcs.document.model.order.OrderDocumentPayload.OrderParty;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.serviceUnavailable;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.Action.ISSUE;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.Action.SAVE_DRAFT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.Action.SUBMIT_FOR_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderSeal.COUNTY_COURT;
import static uk.gov.hmcts.reform.pcs.ccd.event.order.ConfirmOrderReview.CONFIRM_ORDER_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.event.order.MakeOrder.MAKE_ORDER;
import static uk.gov.hmcts.reform.pcs.ccd.task.OrderDocumentGenerationComponent.ORDER_DOCUMENT_TASK_DESCRIPTOR;

/** An issued order's document: fixed as it is issued, rendered by the job its issue schedules, added to the case. */
@DisplayName("Issued order document")
class OrderDocumentIT extends OrderEventIT {

    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private IssuedCases cases;
    @Autowired
    private OrderDocumentService orderDocumentService;
    @Autowired
    private SchedulerClient schedulerClient;
    @Autowired
    private DocumentAmendService documentAmendService;

    @Test
    @DisplayName("renders the issued order's wording with the case, its parties and the judge, and adds it to the case")
    void rendersAndAttachesTheIssuedOrder() {
        long caseReference = cases.issue();
        Actor judge = events.registerActor("Sarah", "Hughes", "caseworker-pcs", "judiciary");
        Actor caseworker = events.registerActor("Tom", "Baker", "caseworker-pcs");
        ExternalEvent<OrderStart, MakeOrderRequest> asJudge = events.external(caseReference, MAKE_ORDER).as(judge);
        asJudge.submitExpectingSuccess(new MakeOrderRequest(SAVE_DRAFT,
            new OrderChange(null, 0, OrderType.OUTRIGHT_POSSESSION, Map.of(), WORDING), null));
        Order draft = asJudge.start().order();
        asJudge.submitExpectingSuccess(new MakeOrderRequest(SUBMIT_FOR_REVIEW, new OrderChange(
            draft.id(), draft.version(), draft.orderType(), draft.formData(), WORDING), null));
        var asCaseworker = events.external(caseReference, CONFIRM_ORDER_REVIEW).as(caseworker)
            .withClientContext(Map.of("orderId", draft.id().toString()));
        Order submitted = asCaseworker.start().order();
        // The judge sent it for review some days before court staff issue it.
        jdbcTemplate.update("UPDATE order_steps SET created_at = '2026-10-01T12:00:00Z' "
            + "WHERE order_id = ? AND state = 'SUBMITTED_FOR_REVIEW'", submitted.id());
        Document order = events.documents().store("Order for possession.pdf");
        when(docAssemblyService.generateDocument(any(), anyString(), any(), anyString())).thenReturn(order.getUrl());

        asCaseworker.submitExpectingSuccess(new ConfirmOrderReviewRequest(ISSUE, submitted.id(),
            submitted.version(), "staff-review", null,
            new Issue(
                new IssuedOrder(OrderType.OUTRIGHT_POSSESSION, Map.of(), WORDING, "the caseworker's wording"),
                List.of(), COUNTY_COURT, true, List.of(), true,
                ClaimOutcome.of(ClaimOutcome.Kind.OTHER))));
        OrderDocumentTaskData job = scheduledGeneration();
        assertThat(job).extracting(OrderDocumentTaskData::getOrderId, OrderDocumentTaskData::getCaseReference,
                OrderDocumentTaskData::getCaseworkerId, OrderDocumentTaskData::getCaseworkerFirstName,
                OrderDocumentTaskData::getCaseworkerLastName)
            .containsExactly(submitted.id(), caseReference, caseworker.uid(), "Tom", "Baker");
        OrderDocumentPayload issued = job.getPayload();
        assertThat(issued.getJudgeName()).isEqualTo("Sarah Hughes");
        // It bears the day it was made, not the day it was issued (CPR 40.2).
        assertThat(issued.getOrderDate()).isEqualTo("1 October 2026");
        assertThat(jdbcTemplate.queryForObject("SELECT made_on::text FROM orders WHERE id = ?", String.class,
            submitted.id())).isEqualTo("2026-10-01");
        assertThat(issued.isCountyCourtSeal()).isTrue();
        assertThat(issued.isHighCourtSeal()).isFalse();
        assertThat(issued.getOrderHtml()).isEqualTo("the caseworker's wording");
        assertThat(issued.getParties()).contains(new OrderParty(IssuedCases.DEFENDANT, "Defendant"));

        orderDocumentService.generateAndAttach(job);

        verify(docAssemblyService).generateDocument(
            issued, "CV-PCS-GOR-ENG-Order.docx", OutputType.PDF, "Order for possession");
        // It names the court managing the case, as location reference data has it when the document is made.
        assertThat(issued.getCourtName()).isEqualTo(COURT_NAME);
        assertThat(issued.getCourtAddress()).isEqualTo(COURT_ADDRESS + ", " + COURT_POSTCODE);
        assertThat(issued.getSealName()).isEqualTo(COURT_NAME);
        assertThat(documents(caseReference, caseworker))
            .extracting(Document::getUrl, Document::getFilename, Document::getCategoryId)
            .containsExactly(tuple(order.getUrl(), "Order for possession.pdf", "ordersAndNoticeOfHearings"));
        var history = events.history(caseReference).getLast();
        assertThat(history.eventId()).isEqualTo("orderDocumentGenerated");
        assertThat(history.userId()).isEqualTo(caseworker.uid());

        // A re-run, as a retried job is, renders nothing and adds no second document.
        orderDocumentService.generateAndAttach(job);
        verify(docAssemblyService).generateDocument(any(), anyString(), any(), anyString());
        assertThat(documents(caseReference, caseworker)).hasSize(1);
    }

    @Test
    @DisplayName("makes no document while the court cannot be looked up, leaving the job to retry, and makes it "
        + "with the court's name and address once it can")
    void waitsForTheCourtBeforeMakingTheDocument() {
        long caseReference = cases.issue();
        var review = submittedForReview(caseReference);
        Document stored = events.documents().store("Order.pdf");
        when(docAssemblyService.generateDocument(any(), anyString(), any(), anyString())).thenReturn(stored.getUrl());
        review.asCaseworker().submitExpectingSuccess(issue(review.order(), true, List.of()));
        LOCATION_REFERENCE_DATA.resetAll();
        LOCATION_REFERENCE_DATA.stubFor(get(urlPathEqualTo("/refdata/location/court-venues"))
            .willReturn(serviceUnavailable()));

        OrderDocumentTaskData job = scheduledGeneration();
        assertThatThrownBy(() -> orderDocumentService.generateAndAttach(job)).isInstanceOf(FeignException.class);
        assertThat(documentCount(caseReference)).isZero();
        assertThat(getScheduledExecutionsForOrderDocumentTask()).hasSize(1);

        courtIsKnown();
        orderDocumentService.generateAndAttach(job);

        assertThat(documentCount(caseReference)).isOne();
        verify(docAssemblyService).generateDocument(job.getPayload(), "CV-PCS-GOR-ENG-Order.docx", OutputType.PDF,
            job.getPayload().getOrderTitle());
        assertThat(job.getPayload().getCourtName()).isEqualTo(COURT_NAME);
        assertThat(job.getPayload().getCourtAddress()).isEqualTo(COURT_ADDRESS + ", " + COURT_POSTCODE);
    }

    @Test
    @DisplayName("issues an order served on all parties as an order every party sees")
    void servesAnOrderOnAllParties() {
        long caseReference = cases.issue();
        issueAndAttach(caseReference, true, List.of());

        assertThat(documentType(caseReference)).isEqualTo("ORDER");
        assertThat(documents(caseReference, party(caseReference, IssuedCases.CLAIMANT))).hasSize(1);
        assertThat(documents(caseReference, party(caseReference, "Jane"))).hasSize(1);
    }

    @Test
    @DisplayName("refers an order issued on a case needing Welsh to the Welsh Language Unit, which only court staff "
        + "and judges see until the unit uploads its Welsh version")
    void refersAnOrderOnAWelshCaseToTheWelshLanguageUnit() {
        long caseReference = cases.issue();
        cases.update(caseReference, pcsCase -> pcsCase.getMainClaim().setLanguageUsed(LanguageUsed.WELSH));
        var review = submittedForReview(caseReference);
        assertThat(review.asCaseworker().start().caseContext().referToWelshLanguageUnit()).isTrue();
        when(docAssemblyService.generateDocument(any(), anyString(), any(), anyString()))
            .thenReturn(events.documents().store("Order.pdf").getUrl());

        var outcome = review.asCaseworker().submitExpectingSuccess(issue(review.order(), true, List.of()));
        orderDocumentService.generateAndAttach(scheduledGeneration());

        assertThat(outcome.audit().summary()).isEqualTo("Order referred to the Welsh Language Unit");
        verify(camundaService, times(1)).createTaskInCategory(eq(caseReference), eq(TaskType.TRANSLATE_ORDER),
            contains("free form order"), eq("welsh_order_" + review.order().id()));
        assertThat(documentType(caseReference)).isEqualTo("ORDER");
        assertThat(welshTranslation(caseReference)).isEqualTo("AWAITING");
        Actor claimant = party(caseReference, IssuedCases.CLAIMANT);
        Actor defendant = party(caseReference, "Jane");
        Actor courtStaff = events.registerActor("Court", "Staff", "hearing-centre-admin");
        assertThat(documents(caseReference, claimant)).isEmpty();
        assertThat(documents(caseReference, defendant)).isEmpty();
        assertThat(documents(caseReference, courtStaff)).hasSize(1);
        assertThat(events.view(caseReference, courtStaff).getOrderListMarkdown())
            .contains("Issued, with the Welsh Language Unit");

        uploadWelshVersion(caseReference);

        assertThat(welshTranslation(caseReference)).isEqualTo("RELEASED");
        assertThat(documents(caseReference, claimant)).extracting(Document::getFilename)
            .containsExactlyInAnyOrder("Order.pdf", "Gorchymyn.pdf");
        assertThat(documents(caseReference, defendant)).hasSize(2);
        verify(camundaService).cancelTaskInCategory(caseReference, TaskType.TRANSLATE_ORDER,
            "welsh_order_" + review.order().id());
        assertThat(events.view(caseReference, courtStaff).getOrderListMarkdown())
            .doesNotContain("Welsh Language Unit");
    }

    @Test
    @DisplayName("refuses a Welsh version for an order no longer held, so nothing is sent twice")
    void refusesASecondWelshVersion() {
        long caseReference = cases.issue();
        cases.update(caseReference, pcsCase -> pcsCase.getMainClaim().setLanguageUsed(LanguageUsed.WELSH));
        issueAndAttach(caseReference, true, List.of());
        UUID held = jdbcTemplate.queryForObject("SELECT d.id FROM document d JOIN pcs_case c ON c.id = d.case_id "
            + "WHERE c.case_reference = ? AND d.welsh_translation = 'AWAITING'", UUID.class, caseReference);
        uploadWelshVersion(caseReference);

        var form = PCSCase.builder().welshTranslationUpload(WelshTranslationUpload.builder()
            .original(DynamicStringList.builder().value(new DynamicStringListElement(held.toString(), "Order.pdf"))
                .build())
            .translation(events.documents().store("Gorchymyn eto.pdf")).build()).build();
        assertThat(events.event(caseReference, "uploadWelshTranslation", form)
            .as(events.registerActor("Welsh", "Translator", "caseworker-pcs")).submitExpectingErrors().errors())
            .containsExactly("That document is no longer waiting for a Welsh translation. Choose another");
    }

    @Test
    @DisplayName("issues an order on a case not needing Welsh without referring it to the Welsh Language Unit")
    void issuesAnOrderWithoutReferringIt() {
        long caseReference = cases.issue();

        issueAndAttach(caseReference, true, List.of());

        verify(camundaService, never()).createTaskInCategory(eq(caseReference), eq(TaskType.TRANSLATE_ORDER),
            anyString(), anyString());
        assertThat(welshTranslation(caseReference)).isNull();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    @DisplayName("issues an order served on some parties without notice as a without notice order only they and "
        + "court staff see")
    void servesAnOrderOnSomePartiesWithoutNotice(boolean makeOrderEnabled) {
        long caseReference = cases.issue();
        cases.update(caseReference, pcsCase -> pcsCase.addParty(
            PartyEntity.builder().firstName("John").lastName("Smith").build()));
        issueAndAttach(caseReference, false,
            List.of(partyId(caseReference, IssuedCases.CLAIMANT), partyId(caseReference, "Jane")));

        doReturn(makeOrderEnabled).when(featureToggleService).isEnabled(FeatureFlag.MAKE_ORDER);
        assertThat(documentType(caseReference)).isEqualTo("WITHOUT_NOTICE_ORDER");
        assertThat(documents(caseReference, party(caseReference, IssuedCases.CLAIMANT))).hasSize(1);
        assertThat(documents(caseReference, party(caseReference, "Jane"))).hasSize(1);
        assertThat(documents(caseReference, events.registerActor("Court", "Staff", "hearing-centre-admin")))
            .hasSize(1);
        assertThat(documents(caseReference, party(caseReference, "John"))).isEmpty();
    }

    @Test
    @DisplayName("an uploaded without-notice order follows its amended party with making orders disabled")
    void uploadedOrderFollowsItsAmendedParty() {
        doReturn(false).when(featureToggleService).isEnabled(FeatureFlag.MAKE_ORDER);
        long caseReference = cases.issue();
        Actor claimant = party(caseReference, IssuedCases.CLAIMANT);
        Actor defendant = party(caseReference, "Jane");
        Document stored = events.documents().store("Uploaded order.pdf");
        cases.update(caseReference, pcsCase -> pcsCase.addDocument(DocumentEntity.builder()
            .fileName("Uploaded order.pdf").url(stored.getUrl()).binaryUrl(stored.getBinaryUrl())
            .type(DocumentType.WITHOUT_NOTICE_ORDER).party(partyOf(pcsCase, IssuedCases.CLAIMANT))
            .build()));
        assertThat(documents(caseReference, claimant)).hasSize(1);
        assertThat(documents(caseReference, defendant)).isEmpty();

        cases.update(caseReference, pcsCase -> documentAmendService.amendDocument(PCSCase.builder()
            .documentAmendDetails(DocumentAmendDetails.builder()
                .selectedDocumentId(pcsCase.getDocuments().getFirst().getId().toString())
                .amendedFileName("Uploaded order")
                .relatedParty(DynamicList.builder().value(DynamicListElement.builder()
                    .code(partyOf(pcsCase, "Jane").getId()).build()).build())
                .showRelatedSubmissionsList(VerticalYesNo.NO)
                .standaloneDocumentType(DynamicStringList.builder().value(DynamicStringListElement.builder()
                    .code(CaseworkerDocumentType.WITHOUT_NOTICE_ORDER.name()).build()).build())
                .build()).build(), caseReference));

        assertThat(documents(caseReference, claimant)).isEmpty();
        assertThat(documents(caseReference, defendant)).hasSize(1);
    }

    @Test
    @DisplayName("refuses to issue an order served without notice on no one, or on someone not a party to the case")
    void refusesToServeAnOrderOnNoParty() {
        long caseReference = cases.issue();
        var review = submittedForReview(caseReference);

        assertThat(review.asCaseworker().submitExpectingRejection(issue(review.order(), false, List.of())).errors())
            .containsExactly("Select who to serve the order on");
        assertThat(review.asCaseworker().submitExpectingRejection(issue(review.order(), false,
            List.of(partyId(caseReference, "Jane"), UUID.randomUUID()))).errors())
            .containsExactly("Select who to serve the order on");
    }

    @Test
    @DisplayName("leaves a defendant removed before the order was made out of its parties, judgments, service and "
        + "caption")
    void leavesOutAPartyRemovedBeforeTheOrder() {
        long caseReference = cases.issue();
        addDefendant(caseReference, "John");
        removeParty(caseReference, "John");
        UUID claimant = partyId(caseReference, IssuedCases.CLAIMANT);
        UUID john = partyId(caseReference, "John");

        Actor judge = events.registerActor("Sarah", "Hughes", "caseworker-pcs", "judiciary");
        assertThat(events.external(caseReference, MAKE_ORDER).as(judge).start().caseContext().defendants())
            .extracting(OrderStart.Party::name).containsExactly(IssuedCases.DEFENDANT);
        var review = submittedForReview(caseReference);
        assertThat(review.asCaseworker().start().caseContext().defendants())
            .extracting(OrderStart.Party::name).containsExactly(IssuedCases.DEFENDANT);

        assertThat(review.asCaseworker().submitExpectingRejection(issue(review.order(), false, List.of(john)))
            .errors()).containsExactly(REMOVED_PARTY);
        assertThat(review.asCaseworker().submitExpectingRejection(issueWithJudgment(review.order(),
            List.of(partyId(caseReference, "Jane"), john), List.of(claimant))).errors())
            .containsExactly(REMOVED_PARTY);
        assertThat(review.asCaseworker().submitExpectingRejection(issueWithJudgment(review.order(),
            List.of(claimant), List.of(john))).errors())
            .containsExactly(REMOVED_PARTY);

        review.asCaseworker().submitExpectingSuccess(issue(review.order(), true, List.of()));
        assertThat(scheduledGeneration().getPayload().getParties()).containsExactly(
            new OrderParty(IssuedCases.CLAIMANT, "Claimant"), new OrderParty(IssuedCases.DEFENDANT, "Defendant"));
    }

    @Test
    @DisplayName("refuses to issue a judgment against a defendant removed after the judge sent the order for review")
    void refusesAJudgmentAgainstAPartyRemovedDuringReview() {
        long caseReference = cases.issue();
        addDefendant(caseReference, "John");
        var review = submittedForReview(caseReference);
        assertThat(review.asCaseworker().start().caseContext().defendants())
            .extracting(OrderStart.Party::name).containsExactly(IssuedCases.DEFENDANT, "John Smith");
        List<UUID> defendants = List.of(partyId(caseReference, "Jane"), partyId(caseReference, "John"));

        removeParty(caseReference, "John");

        assertThat(review.asCaseworker().submitExpectingRejection(issueWithJudgment(review.order(), defendants,
            List.of(partyId(caseReference, IssuedCases.CLAIMANT)))).errors()).containsExactly(REMOVED_PARTY);
        assertThat(jdbcTemplate.queryForObject("SELECT state FROM orders WHERE id = ?", String.class,
            review.order().id())).isEqualTo("SUBMITTED_FOR_REVIEW");
    }

    private void addDefendant(long caseReference, String firstName) {
        cases.update(caseReference, pcsCase -> {
            PartyEntity defendant = PartyEntity.builder().firstName(firstName).lastName("Smith").build();
            pcsCase.addParty(defendant);
            pcsCase.getClaims().getFirst().addParty(defendant, PartyRole.DEFENDANT);
        });
    }

    /** Removes the party from the case, as court staff managing its parties would. */
    private void removeParty(long caseReference, String name) {
        cases.update(caseReference, pcsCase -> partyOf(pcsCase, name).setRemoved(true));
    }

    private static ConfirmOrderReviewRequest issueWithJudgment(Order order, List<UUID> debtors,
                                                               List<UUID> creditors) {
        var costs = new MoneyJudgment(null, null, new BigDecimal("355.00"), null, null, null, null, null, null,
            false, debtors, creditors);
        return new ConfirmOrderReviewRequest(ISSUE, order.id(), order.version(), null, null, new Issue(
            new IssuedOrder(order.orderType(), order.formData(), WORDING, "the order"), List.of(), COUNTY_COURT,
            true, List.of(), true, ClaimOutcome.of(ClaimOutcome.Kind.OTHER), OrderCosts.CLAIMANT_PAYS_SUMMARY,
            List.of(costs), true));
    }

    /** A judge's order sent for review, as the caseworker reviewing it has it. */
    private Review submittedForReview(long caseReference) {
        Actor judge = events.registerActor("Sarah", "Hughes", "caseworker-pcs", "judiciary");
        Actor caseworker = events.registerActor("Tom", "Baker", "caseworker-pcs");
        var asJudge = events.external(caseReference, MAKE_ORDER).as(judge);
        asJudge.submitExpectingSuccess(new MakeOrderRequest(SUBMIT_FOR_REVIEW,
            new OrderChange(null, 0, OrderType.FREE_FORM, Map.of(), WORDING), null));
        UUID orderId = jdbcTemplate.queryForObject("SELECT o.id FROM orders o JOIN pcs_case c ON c.id = o.case_id "
            + "WHERE c.case_reference = ?", UUID.class, caseReference);
        var asCaseworker = events.external(caseReference, CONFIRM_ORDER_REVIEW).as(caseworker)
            .withClientContext(Map.of("orderId", orderId.toString()));
        return new Review(asCaseworker, asCaseworker.start().order());
    }

    private static final String REMOVED_PARTY =
        "A party the order names has been removed from the case. Return the order to the judge to reconsider it";

    private record Review(ExternalEvent<OrderStart, ConfirmOrderReviewRequest> asCaseworker, Order order) {
    }

    private static ConfirmOrderReviewRequest issue(Order order, boolean serveAllParties, List<UUID> partiesToServe) {
        return new ConfirmOrderReviewRequest(ISSUE, order.id(), order.version(), null, null, new Issue(
            new IssuedOrder(order.orderType(), order.formData(), WORDING, "the order"), List.of(), COUNTY_COURT,
            serveAllParties, partiesToServe, true, ClaimOutcome.of(ClaimOutcome.Kind.OTHER)));
    }

    /** Issues the case's order, served as court staff chose, and runs the job that adds its document. */
    private void issueAndAttach(long caseReference, boolean serveAllParties, List<UUID> partiesToServe) {
        var review = submittedForReview(caseReference);
        when(docAssemblyService.generateDocument(any(), anyString(), any(), anyString()))
            .thenReturn(events.documents().store("Order.pdf").getUrl());
        review.asCaseworker().submitExpectingSuccess(issue(review.order(), serveAllParties, partiesToServe));
        orderDocumentService.generateAndAttach(scheduledGeneration());
    }

    /** A citizen signed in as the party on the case with that organisation or first name. */
    private Actor party(long caseReference, String name) {
        Actor actor = events.registerActor(name, "Citizen", "citizen");
        cases.update(caseReference, pcsCase -> partyOf(pcsCase, name).setIdamId(actor.uid()));
        return actor;
    }

    private UUID partyId(long caseReference, String name) {
        UUID[] id = new UUID[1];
        cases.update(caseReference, pcsCase -> id[0] = partyOf(pcsCase, name).getId());
        return id[0];
    }

    private static PartyEntity partyOf(PcsCaseEntity pcsCase, String name) {
        return pcsCase.getParties().stream()
            .filter(party -> name.equals(party.getOrgName()) || name.equals(party.getFirstName()))
            .findFirst().orElseThrow();
    }

    private int documentCount(long caseReference) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM document WHERE case_id = (SELECT id FROM pcs_case "
            + "WHERE case_reference = ?)", Integer.class, caseReference);
    }

    private String welshTranslation(long caseReference) {
        return jdbcTemplate.queryForObject("SELECT welsh_translation FROM document WHERE translation_of IS NULL "
            + "AND case_id = (SELECT id FROM pcs_case WHERE case_reference = ?)", String.class, caseReference);
    }

    /** The Welsh Language Unit uploads the Welsh version of the case's held order. */
    private void uploadWelshVersion(long caseReference) {
        Actor unit = events.registerActor("Welsh", "Translator", "caseworker-pcs");
        DynamicStringList held = events.start(caseReference, "uploadWelshTranslation").as(unit)
            .startExpectingSuccess().caseData().getWelshTranslationUpload().getOriginal();
        var form = PCSCase.builder().welshTranslationUpload(WelshTranslationUpload.builder()
            .original(DynamicStringList.builder().value(held.getListItems().getFirst())
                .listItems(held.getListItems()).build())
            .translation(events.documents().store("Gorchymyn.pdf")).build()).build();
        events.event(caseReference, "uploadWelshTranslation", form).as(unit).submitExpectingSuccess();
    }

    private String documentType(long caseReference) {
        return jdbcTemplate.queryForObject("SELECT type FROM document WHERE translation_of IS NULL "
            + "AND case_id = (SELECT id FROM pcs_case "
            + "WHERE case_reference = ?)", String.class, caseReference);
    }

    /** The document generation the issuing event left for the scheduler. */
    private OrderDocumentTaskData scheduledGeneration() {
        Awaitility.await()
            .atMost(Duration.ofSeconds(20))
            .pollInterval(Duration.ofMillis(500))
            .ignoreExceptions()
            .until(() -> !getScheduledExecutionsForOrderDocumentTask().isEmpty());

        byte[] data = getScheduledExecutionsForOrderDocumentTask()
            .getFirst().getRawData();
        return new JacksonSerializer().deserialize(OrderDocumentTaskData.class, data);
    }

    private List<ScheduledExecution<Object>> getScheduledExecutionsForOrderDocumentTask() {
        return schedulerClient.getScheduledExecutionsForTask(ORDER_DOCUMENT_TASK_DESCRIPTOR.getTaskName());
    }

    /** The documents on the case, as the case file view lists them. */
    private List<Document> documents(long caseReference, Actor viewer) {
        return events.view(caseReference, viewer).getAllDocuments().stream().map(ListValue::getValue).toList();
    }
}
