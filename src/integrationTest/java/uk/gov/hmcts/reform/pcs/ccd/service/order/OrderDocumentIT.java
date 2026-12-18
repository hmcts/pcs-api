package uk.gov.hmcts.reform.pcs.ccd.service.order;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.ScheduledExecution;
import com.github.kagkarlsson.scheduler.task.helper.CustomTask;
import com.github.kagkarlsson.scheduler.testhelper.ManualScheduler;
import com.github.kagkarlsson.scheduler.testhelper.SettableClock;
import com.github.kagkarlsson.scheduler.testhelper.TestHelper;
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
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.documentamend.DocumentAmendDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.documentupload.CaseworkerDocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.Issue;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.IssuedOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.HearingChange;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.OrderChange;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart.Order;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.ClaimOutcome;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderType;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MoneyJudgment;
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
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import javax.sql.DataSource;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.serviceUnavailable;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.ConfirmOrderReviewRequest.Action.ISSUE;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.Action.SAVE_DRAFT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.Action.SUBMIT_FOR_REVIEW;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderSeal.COUNTY_COURT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderSeal.HIGH_COURT;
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
    @Autowired
    private CustomTask<OrderDocumentTaskData> orderDocumentGenerationTask;
    @Autowired
    private DataSource dataSource;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("renders the issued order's wording with the case, its parties and the judge, and adds it to the case")
    void rendersAndAttachesTheIssuedOrder() {
        long caseReference = cases.issue();
        Actor judge = events.registerActor("Sarah", "Hughes", "caseworker-pcs", "judiciary");
        districtJudge(judge, "Sarah", "Hughes");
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
        // It bears the day it was made, not the day it was issued (CPR 40.2).
        assertThat(issued.getOrderDate()).isEqualTo("1 October 2026");
        assertThat(jdbcTemplate.queryForObject("SELECT made_on::text FROM orders WHERE id = ?", String.class,
            submitted.id())).isEqualTo("2026-10-01");
        assertThat(issued.isCountyCourtSeal()).isTrue();
        assertThat(issued.isHighCourtSeal()).isFalse();
        assertThat(issued.getOrderHtml()).isEqualTo("the caseworker's wording");
        assertThat(issued.getParties()).contains(new OrderParty(IssuedCases.DEFENDANT, "Defendant"));
        // An outright possession order ends with the guidance notes for outright possession, and no others.
        assertThat(issued).extracting(OrderDocumentPayload::isOutrightPossessionNotes,
                OrderDocumentPayload::isSuspendedPossessionNotes, OrderDocumentPayload::isGeneralNotes)
            .containsExactly(true, false, false);

        orderDocumentService.generateAndAttach(job);

        verify(docAssemblyService).generateDocument(
            issued, "CV-PCS-GOR-ENG-Order.docx", OutputType.PDF, "Order for possession");
        // It names the judge by their judicial title and name, as Judicial Reference Data has them when it is made.
        assertThat(issued.getJudgeName()).isEqualTo("District Judge Sarah Hughes");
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
    @DisplayName("gives the next judge the issued order's document under the hearing it was made at")
    void linksTheDocumentUnderItsHearing() {
        long caseReference = cases.issue();
        int hearingId = cases.hearing(caseReference, LocalDateTime.of(2026, 9, 1, 10, 0), false);
        Actor judge = events.registerActor("Sarah", "Hughes", "caseworker-pcs", "judiciary");
        districtJudge(judge, "Sarah", "Hughes");
        ExternalEvent<OrderStart, MakeOrderRequest> asJudge = events.external(caseReference, MAKE_ORDER).as(judge);
        asJudge.submitExpectingSuccess(new MakeOrderRequest(SUBMIT_FOR_REVIEW,
            new OrderChange(null, 0, OrderType.OUTRIGHT_POSSESSION, Map.of(), WORDING), null,
            new HearingChange(hearingId, null, null, null)));
        UUID orderId = asJudge.start().caseContext().hearings().getFirst().orders().getFirst().id();
        var asCaseworker = events.external(caseReference, CONFIRM_ORDER_REVIEW)
            .as(events.registerActor("Tom", "Baker", "caseworker-pcs"))
            .withClientContext(Map.of("orderId", orderId.toString()));
        Order submitted = asCaseworker.start().order();
        Document stored = events.documents().store("Order for possession.pdf");
        when(docAssemblyService.generateDocument(any(), anyString(), any(), anyString())).thenReturn(stored.getUrl());
        asCaseworker.submitExpectingSuccess(issue(submitted, true, List.of()));

        orderDocumentService.generateAndAttach(scheduledGeneration());

        assertThat(asJudge.start().caseContext().hearings().getFirst().orders()).singleElement()
            .satisfies(made -> assertThat(made.documentId().toString()).isEqualTo(
                stored.getUrl().substring(stored.getUrl().lastIndexOf('/') + 1)));
    }

    @Test
    @DisplayName("gives the next judge the case's last issued order once its document is on the case, though it was "
        + "made without a hearing")
    void givesTheLastIssuedOrder() {
        long caseReference = cases.issue();
        var review = submittedForReview(caseReference);
        Document stored = events.documents().store("Order.pdf");
        when(docAssemblyService.generateDocument(any(), anyString(), any(), anyString())).thenReturn(stored.getUrl());
        review.asCaseworker().submitExpectingSuccess(issue(review.order(), true, List.of()));
        Actor judge = events.registerActor("Anna", "Price", "caseworker-pcs", "judiciary");
        districtJudge(judge, "Anna", "Price");
        var asJudge = events.external(caseReference, MAKE_ORDER).as(judge);
        assertThat(asJudge.start().caseContext().lastOrder()).as("its document is not made yet").isNull();

        orderDocumentService.generateAndAttach(scheduledGeneration());

        assertThat(asJudge.start().caseContext().lastOrder()).satisfies(last -> {
            assertThat(last.orderType()).isEqualTo(OrderType.FREE_FORM);
            assertThat(last.state()).isEqualTo(OrderState.ISSUED);
            assertThat(last.documentId().toString())
                .isEqualTo(stored.getUrl().substring(stored.getUrl().lastIndexOf('/') + 1));
        });
    }

    @Test
    @DisplayName("keeps retrying an issued order's document past its first attempts, then adds it once the renderer "
        + "is back")
    void keepsAnIssuedOrdersDocumentJobUntilItIsGenerated() {
        long caseReference = cases.issue();
        var review = submittedForReview(caseReference);
        when(docAssemblyService.generateDocument(any(), anyString(), any(), anyString()))
            .thenThrow(new IllegalStateException("Doc Assembly is down"));
        review.asCaseworker().submitExpectingSuccess(issue(review.order(), true, List.of()));
        ManualScheduler scheduler = (ManualScheduler) TestHelper
            .createManualScheduler(dataSource, orderDocumentGenerationTask)
            .clock(new SettableClock())
            .serializer(new JacksonSerializer(objectMapper))
            .build();
        ScheduledExecution<Object> job = scheduledGenerationRow();
        final byte[] payload = job.getRawData();
        // Just after the job is due, in whole milliseconds, which the database stores exactly, so a retry due an
        // hour on is due after an hour's tick.
        scheduler.setTime(job.getExecutionTime().truncatedTo(ChronoUnit.MILLIS).plusMillis(1));

        for (int attempt = 1; attempt <= 8; attempt++) {
            runUntilTried(scheduler, attempt);
            scheduler.tick(Duration.ofHours(1));
        }
        Actor caseworker = events.registerActor("Tom", "Baker", "caseworker-pcs");

        // The job and the payload the order was issued with are kept.
        assertThat(documentJobFailures()).isEqualTo(8);
        assertThat(scheduledGenerationRow().getRawData()).isEqualTo(payload);
        assertThat(documents(caseReference, caseworker)).isEmpty();

        doReturn(events.documents().store("Order.pdf").getUrl())
            .when(docAssemblyService).generateDocument(any(), anyString(), any(), anyString());
        scheduler.runAnyDueExecutions();
        scheduler.tick(Duration.ofHours(1));
        scheduler.runAnyDueExecutions();

        assertThat(documents(caseReference, caseworker)).hasSize(1);
        assertThat(getScheduledExecutionsForOrderDocumentTask()).isEmpty();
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
    @DisplayName("seals an order under the High Court seal as the High Court, still naming the court managing the case")
    void sealsAHighCourtOrderAsTheHighCourt() {
        long caseReference = cases.issue();
        var review = submittedForReview(caseReference);
        when(docAssemblyService.generateDocument(any(), anyString(), any(), anyString()))
            .thenReturn(events.documents().store("Order.pdf").getUrl());
        Order order = review.order();
        review.asCaseworker().submitExpectingSuccess(new ConfirmOrderReviewRequest(ISSUE, order.id(),
            order.version(), null, null, new Issue(
                new IssuedOrder(order.orderType(), order.formData(), WORDING, "the order"), List.of(), HIGH_COURT,
                true, List.of(), true, ClaimOutcome.of(ClaimOutcome.Kind.OTHER))));
        OrderDocumentTaskData job = scheduledGeneration();
        assertThat(job.getPayload().isHighCourtSeal()).isTrue();
        // Any order other than for possession ends with the general guidance notes.
        assertThat(job.getPayload().isGeneralNotes()).isTrue();

        orderDocumentService.generateAndAttach(job);

        assertThat(job.getPayload().getSealName()).isEqualTo("High Court of Justice King's Bench Division");
        assertThat(job.getPayload().getCourtName()).isEqualTo(COURT_NAME);
    }

    @Test
    @DisplayName("makes no document while Judicial Reference Data cannot name the order's judge, so the job is retried")
    void waitsForTheJudgesNameBeforeMakingTheDocument() {
        long caseReference = cases.issue();
        Actor judge = events.registerActor("Unlisted", "Judge", "caseworker-pcs", "judiciary");
        Actor caseworker = events.registerActor("Tom", "Baker", "caseworker-pcs");
        events.external(caseReference, MAKE_ORDER).as(judge).submitExpectingSuccess(new MakeOrderRequest(
            SUBMIT_FOR_REVIEW, new OrderChange(null, 0, OrderType.FREE_FORM, Map.of(), WORDING), null));
        UUID orderId = jdbcTemplate.queryForObject("SELECT o.id FROM orders o JOIN pcs_case c ON c.id = o.case_id "
            + "WHERE c.case_reference = ?", UUID.class, caseReference);
        var asCaseworker = events.external(caseReference, CONFIRM_ORDER_REVIEW).as(caseworker)
            .withClientContext(Map.of("orderId", orderId.toString()));
        asCaseworker.submitExpectingSuccess(issue(asCaseworker.start().order(), true, List.of()));
        OrderDocumentTaskData job = scheduledGeneration();

        assertThatThrownBy(() -> orderDocumentService.generateAndAttach(job))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Judicial Reference Data");
        verify(docAssemblyService, never()).generateDocument(any(), anyString(), any(), anyString());
        assertThat(documents(caseReference, caseworker)).isEmpty();
    }

    @Test
    @DisplayName("ends a suspended order with its own guidance notes")
    void endsASuspendedOrderWithItsOwnGuidanceNotes() {
        long caseReference = cases.issue();
        Actor judge = events.registerActor("Sarah", "Hughes", "caseworker-pcs", "judiciary");
        Actor caseworker = events.registerActor("Tom", "Baker", "caseworker-pcs");
        districtJudge(judge, "Sarah", "Hughes");
        events.external(caseReference, MAKE_ORDER).as(judge).submitExpectingSuccess(new MakeOrderRequest(
            SUBMIT_FOR_REVIEW, new OrderChange(null, 0, OrderType.SUSPENDED_POSSESSION, Map.of(), WORDING), null));
        UUID orderId = jdbcTemplate.queryForObject("SELECT o.id FROM orders o JOIN pcs_case c ON c.id = o.case_id "
            + "WHERE c.case_reference = ?", UUID.class, caseReference);
        var asCaseworker = events.external(caseReference, CONFIRM_ORDER_REVIEW).as(caseworker)
            .withClientContext(Map.of("orderId", orderId.toString()));
        Order order = asCaseworker.start().order();

        asCaseworker.submitExpectingSuccess(issue(order, true, List.of()));
        when(docAssemblyService.generateDocument(any(), anyString(), any(), anyString()))
            .thenReturn(events.documents().store("Order.pdf").getUrl());
        OrderDocumentTaskData job = scheduledGeneration();

        orderDocumentService.generateAndAttach(job);

        OrderDocumentPayload issued = job.getPayload();
        assertThat(issued.getJudgeName()).isEqualTo("District Judge Sarah Hughes");
        assertThat(issued).extracting(OrderDocumentPayload::isOutrightPossessionNotes,
                OrderDocumentPayload::isSuspendedPossessionNotes, OrderDocumentPayload::isGeneralNotes)
            .containsExactly(false, true, false);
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
        var arrears = new MoneyJudgment(new BigDecimal("355.00"), null, null, null, null, null, null, null,
            false, debtors, creditors);
        return new ConfirmOrderReviewRequest(ISSUE, order.id(), order.version(), null, null, new Issue(
            new IssuedOrder(order.orderType(), order.formData(), WORDING, "the order"), List.of(), COUNTY_COURT,
            true, List.of(), true, ClaimOutcome.of(ClaimOutcome.Kind.OTHER), List.of(arrears), true));
    }

    /** A judge's order sent for review, as the caseworker reviewing it has it. */
    private Review submittedForReview(long caseReference) {
        Actor judge = events.registerActor("Sarah", "Hughes", "caseworker-pcs", "judiciary");
        districtJudge(judge, "Sarah", "Hughes");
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

    private String documentType(long caseReference) {
        return jdbcTemplate.queryForObject("SELECT type FROM document WHERE case_id = (SELECT id FROM pcs_case "
            + "WHERE case_reference = ?)", String.class, caseReference);
    }

    /** The document generation the issuing event left for the scheduler. */
    private OrderDocumentTaskData scheduledGeneration() {
        return new JacksonSerializer().deserialize(OrderDocumentTaskData.class, scheduledGenerationRow().getRawData());
    }

    /**
     * Runs what is due until the document job has been tried {@code attempts} times. Jobs other tests left behind,
     * which this scheduler cannot run, are due earlier and can fill a pass before it reaches the document job; it
     * skips them once it has seen them. The clock does not move, so a pass never tries the job twice.
     */
    private void runUntilTried(ManualScheduler scheduler, int attempts) {
        for (int pass = 0; pass < 10 && documentJobFailures() < attempts; pass++) {
            scheduler.runAnyDueExecutions();
        }
    }

    private int documentJobFailures() {
        return jdbcTemplate.queryForObject("SELECT COALESCE(consecutive_failures, 0) FROM scheduled_tasks "
            + "WHERE task_name = 'order-document-generation'", Integer.class);
    }

    private ScheduledExecution<Object> scheduledGenerationRow() {
        Awaitility.await()
            .atMost(Duration.ofSeconds(20))
            .pollInterval(Duration.ofMillis(500))
            .ignoreExceptions()
            .until(() -> !getScheduledExecutionsForOrderDocumentTask().isEmpty());
        return getScheduledExecutionsForOrderDocumentTask().getFirst();
    }

    private List<ScheduledExecution<Object>> getScheduledExecutionsForOrderDocumentTask() {
        return schedulerClient.getScheduledExecutionsForTask(ORDER_DOCUMENT_TASK_DESCRIPTOR.getTaskName());
    }

    /** The documents on the case, as the case file view lists them. */
    private List<Document> documents(long caseReference, Actor viewer) {
        return events.view(caseReference, viewer).getAllDocuments().stream().map(ListValue::getValue).toList();
    }
}
