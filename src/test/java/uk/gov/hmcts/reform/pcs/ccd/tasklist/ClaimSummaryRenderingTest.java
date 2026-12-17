package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskList;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListSummaryRenderer;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.common.TaskListSectionDeclaration;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.RentArrears;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.RentDetailsPage;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.TestClaimRoutingFlags;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.math.BigDecimal;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Renders the claim's real rent pages through the SDK's summary renderer and PCS's hooks, which shows that the SDK
 * flags these PCS fields as money and that PCS writes them in its own format.
 */
class ClaimSummaryRenderingTest extends BaseEventTest {

    private static final String EVENT = "makeClaim";

    private final ObjectMapper mapper = new JacksonConfiguration().draftCaseDataObjectMapper();
    private ClaimTaskListHooks hooks;

    @BeforeEach
    void setUp() {
        hooks = new ClaimTaskListHooks(
            mock(SecurityContextService.class), TestClaimRoutingFlags.create(), mock(FeatureFlagView.class),
            mock(DraftCaseDataService.class), mock(FeatureToggleService.class),
            new ClaimSummaryFormats(mapper, new AddressFormatter(), new MoneyFormatter()));
        setEventUnderTest(claimEvent(), EVENT);
    }

    @Test
    void shouldWriteMoneyOfUnwrappedAnswersInPcsFormat() {
        PCSCase data = PCSCase.builder()
            .rentDetails(RentDetails.builder().currentRent(new BigDecimal("1234.56")).build())
            .rentArrears(RentArrearsSection.builder().total(new BigDecimal("1200")).build())
            .build();

        String html = render(data);

        assertThat(html)
            .contains("<dd class=\"govuk-summary-list__value\">£1234.56</dd>")
            .contains("<dd class=\"govuk-summary-list__value\">£1200</dd>")
            .doesNotContain("1,234");
    }

    @SuppressWarnings("unchecked")
    private String render(PCSCase data) {
        TaskList<PCSCase> taskList = (TaskList<PCSCase>) configuredEvent.getTaskList();
        JsonNode answers = mapper.valueToTree(data);
        return new TaskListSummaryRenderer(mapper).render(taskList, data, answers, Set.of(), hooks::formatSummaryValue);
    }

    private CCDConfig<PCSCase, State, UserRole> claimEvent() {
        return new CCDConfig<>() {
            @Override
            public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
                EventBuilder<PCSCase, UserRole, State> event = configBuilder
                    .decentralisedEvent(EVENT, payload -> SubmitResponse.<State>defaultResponse(),
                                        payload -> payload.caseData())
                    .forStates(State.AWAITING_SUBMISSION_TO_HMCTS)
                    .name("Make a claim")
                    .grant(Permission.CRUD, UserRole.PCS_SOLICITOR)
                    .taskList(taskList -> taskList.tab("nextSteps").submitSection("checkAndSubmit"));

                PageBuilder pages = new PageBuilder(event);
                pages.section(new TaskListSectionDeclaration("rent", "Proof of rent",
                                                             section -> section.completedBy("rentArrears")));
                new RentDetailsPage(new MoneyFormatter()).addTo(pages);
                new RentArrears(mock(TextAreaValidationService.class), mock(FileUploadValidationService.class))
                    .addTo(pages);
                pages.section(new TaskListSectionDeclaration("checkAndSubmit", "Submit",
                                                             section -> section.completedBy("submit")));
                pages.page("submit").label("submit-label", "Submit");
            }
        };
    }
}
