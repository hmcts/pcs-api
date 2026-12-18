package uk.gov.hmcts.reform.pcs.config;

import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.TextNode;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport.Actor;
import uk.gov.hmcts.reform.pcs.camunda.CamundaService;
import uk.gov.hmcts.reform.pcs.camunda.TaskManagementApi;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.OrderChange;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart.Order;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderState;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderType;
import uk.gov.hmcts.reform.pcs.document.service.DocAssemblyService;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static uk.gov.hmcts.reform.pcs.ccd.domain.order.MakeOrderRequest.Action.SAVE_DRAFT;

/**
 * The order events' tests. No scheduler runs the jobs an event schedules; a test runs them itself, so it
 * knows when they ran.
 */
@PcsCcdEventTest
public abstract class OrderEventIT extends AbstractPostgresContainerIT {

    /** An order's wording, which an order sent for review or issued always has. */
    protected static final JsonNode WORDING = TextNode.valueOf("the order");

    @Autowired
    protected CamundaService camundaService;
    @Autowired
    protected TaskManagementApi taskManagementApi;
    @Autowired
    protected DocAssemblyService docAssemblyService;
    @Autowired
    protected JdbcTemplate jdbcTemplate;
    @Autowired
    protected FeatureToggleService featureToggleService;

    /** The jobs a test's events scheduled are its own, not the next test's. */
    @AfterEach
    void dropLeftoverJobs() {
        jdbcTemplate.update("DELETE FROM scheduled_tasks WHERE task_name = 'order-document-generation'");
    }

    /** Judicial Reference Data knows the judge as a District Judge, by the names they were registered with. */
    protected static void districtJudge(Actor judge, String knownAs, String surname) {
        JUDICIAL_REFERENCE_DATA.stubFor(post("/refdata/judicial/users")
            .withRequestBody(equalToJson("{\"sidam_ids\":[\"%s\"]}".formatted(judge.uid())))
            .willReturn(okJson("""
                [{"sidam_id": "%s", "title": "District Judge", "known_as": "%s", "surname": "%s",
                  "active_flag": "true", "appointments": []}]
                """.formatted(judge.uid(), knownAs, surname))
                .withHeader("Content-Type", "application/vnd.jrd.api+json;Version=2.0")));
    }

    /** A judge saves a first draft, which has no id yet. */
    protected static MakeOrderRequest startDraft(String notes) {
        return new MakeOrderRequest(SAVE_DRAFT,
            new OrderChange(null, 0, OrderType.OUTRIGHT_POSSESSION, Map.of("notes", notes), WORDING), null);
    }

    /** The judge acts on the order as they last saw it, with a new note. */
    protected static MakeOrderRequest change(MakeOrderRequest.Action action, Order order, String notes) {
        return change(action, order, notes, null);
    }

    /** The judge acts on the order as they last saw it, from the task they followed to it. */
    protected static MakeOrderRequest change(MakeOrderRequest.Action action, Order order, String notes,
                                             String taskId) {
        return new MakeOrderRequest(action, new OrderChange(
            order.id(), order.version(), order.orderType(), Map.of("notes", notes), order.docweaveSnapshot()),
            taskId);
    }

    /** The judge sends an order returned to them for review again, answering its query, with any reply. */
    protected static MakeOrderRequest answering(Order order, String notes, String answer, String reply,
                                                String taskId) {
        Map<String, Object> formData = new java.util.LinkedHashMap<>(Map.of("notes", notes, "query-answer", answer));
        if (reply != null) {
            formData.put("query-reply", reply);
        }
        return new MakeOrderRequest(MakeOrderRequest.Action.SUBMIT_FOR_REVIEW, new OrderChange(
            order.id(), order.version(), order.orderType(), formData, order.docweaveSnapshot()), taskId);
    }

    /** The orders row an event changed: where the order now is. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    protected record OrderRow(UUID id, OrderState state) {
    }
}
