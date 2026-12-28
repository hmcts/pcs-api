package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.google.common.collect.ImmutableSet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import uk.gov.hmcts.ccd.sdk.ConfigBuilderImpl;
import uk.gov.hmcts.ccd.sdk.ResolvedCCDConfig;
import uk.gov.hmcts.ccd.sdk.ResolvedConfigRegistry;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.runtime.TaskListRuntime;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListDraftChanges;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListDraftStore;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListHooks;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.common.TaskListSectionDeclaration;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.ClaimTaskListSections;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClaimantCircumstancesPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.DefendantCircumstancesPage;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Where "Circumstances" opens from the task list, from the claim's real circumstances pages and a draft as the legal
 * rep leaves it partway through.
 */
class ClaimCircumstancesEntryPageTest {

    private static final long CASE_REFERENCE = 1797581040453064L;
    private static final String CASE_TYPE = "PCS";
    private static final String EVENT = "resumePossessionClaim";

    @Test
    void shouldReopenAtTheFirstPageWhenPartAnswered() {
        String draft = """
            {"claimantCircumstancesSelect":"NO",
            "savedPageIds":["contactPreferences","claimantCircumstances"]}""";

        assertThat(circumstancesEntryPage(draft)).isEqualTo("claimantCircumstances");
    }

    @Test
    void shouldOpenAtTheFirstPageWhenNothingIsAnswered() {
        assertThat(circumstancesEntryPage("""
            {"savedPageIds":["contactPreferences"]}""")).isEqualTo("claimantCircumstances");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private String circumstancesEntryPage(String draft) {
        var beans = new DefaultListableBeanFactory();
        beans.registerSingleton("store", new FixedDraftStore(draft));
        var runtime = new TaskListRuntime(new ResolvedConfigRegistry(List.of(config())),
            new JacksonConfiguration().getMapper(),
            (ObjectProvider) beans.getBeanProvider(TaskListDraftStore.class),
            (ObjectProvider) beans.getBeanProvider(TaskListHooks.class));
        Map<String, String> view = runtime.open(CASE_TYPE, EVENT, CASE_REFERENCE,
                State.AWAITING_SUBMISSION_TO_HMCTS.name())
            .orElseThrow()
            .viewValues(new JacksonConfiguration().getMapper().createObjectNode());
        return view.get("circumstancesEntryPage");
    }

    private ResolvedCCDConfig<PCSCase, State, UserRole> config() {
        var builder = new ConfigBuilderImpl<>(new ResolvedCCDConfig<>(
            PCSCase.class, State.class, UserRole.class, Map.of(), ImmutableSet.copyOf(State.values())));
        builder.caseType(CASE_TYPE, "Possessions", "Possessions");
        builder.jurisdiction("PCS", "Possessions", "Possessions");
        EventBuilder<PCSCase, UserRole, State> event = builder
            .decentralisedEvent(EVENT, payload -> SubmitResponse.<State>defaultResponse(),
                                payload -> payload.caseData())
            .forStates(State.AWAITING_SUBMISSION_TO_HMCTS)
            .name("Make a claim")
            .grant(Permission.CRUD, UserRole.PCS_SOLICITOR)
            .taskList(taskList -> taskList.tab("nextSteps"));

        PageBuilder pages = new PageBuilder(event);
        pages.section(new TaskListSectionDeclaration("about-you", "About you",
                                                     section -> section.completedBy("contactPreferences")));
        pages.page("contactPreferences").label("contactPreferences-label", "Contact preferences");
        pages.section(ClaimTaskListSections.circumstances());
        TextAreaValidationService textAreaValidationService = mock(TextAreaValidationService.class);
        new ClaimantCircumstancesPage(textAreaValidationService).addTo(pages);
        new DefendantCircumstancesPage(textAreaValidationService).addTo(pages);
        // The section's possible completing pages must be among its pages; their questions do not matter here.
        List.of("additionalReasonsForPossession", "underlesseeMortgageeEntitledToClaimRelief",
                "underlesseeMortgageeDetails")
            .forEach(page -> pages.page(page).label(page + "-label", page));
        return builder.build();
    }

    private record FixedDraftStore(String draft) implements TaskListDraftStore {

        @Override
        public Optional<String> load(long caseReference, String eventId) {
            return Optional.of(draft);
        }

        @Override
        public void patch(long caseReference, String eventId, TaskListDraftChanges changes) {
            throw new UnsupportedOperationException("the entry page is only read");
        }

        @Override
        public void reset(long caseReference, String eventId) {
            throw new UnsupportedOperationException("the entry page is only read");
        }
    }
}
