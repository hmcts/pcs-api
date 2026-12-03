package uk.gov.hmcts.reform.pcs.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.TextNode;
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

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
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

    protected static final String COURT_NAME = "Central London County Court";
    protected static final String COURT_ADDRESS = "Thomas More Building, Royal Courts of Justice, Strand, London";
    protected static final String COURT_POSTCODE = "WC2A 2LL";

    /** Location reference data knows the court managing the case, as an order's document names it. */
    @BeforeEach
    protected void courtIsKnown() {
        LOCATION_REFERENCE_DATA.resetAll();
        LOCATION_REFERENCE_DATA.stubFor(get(urlPathEqualTo("/refdata/location/court-venues"))
            .withQueryParam("epimms_id", equalTo(String.valueOf(IssuedCases.COURT_EPIMMS_ID)))
            .willReturn(okJson("""
                [{"epimms_id": "%d", "court_name": "%s", "court_address": "%s", "postcode": "%s"}]
                """.formatted(IssuedCases.COURT_EPIMMS_ID, COURT_NAME, COURT_ADDRESS, COURT_POSTCODE))));
    }

    /** The jobs a test's events scheduled are its own, not the next test's. */
    @AfterEach
    void dropLeftoverJobs() {
        jdbcTemplate.update("DELETE FROM scheduled_tasks WHERE task_name = 'order-document-generation'");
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

    /** The orders row an event changed: where the order now is. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    protected record OrderRow(UUID id, OrderState state) {
    }
}
