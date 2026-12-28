package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableSet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import uk.gov.hmcts.ccd.sdk.ConfigBuilderImpl;
import uk.gov.hmcts.ccd.sdk.ResolvedCCDConfig;
import uk.gov.hmcts.ccd.sdk.ResolvedConfigRegistry;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.MidEvent;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.runtime.TaskListRuntime;
import uk.gov.hmcts.ccd.sdk.runtime.TaskListSession;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListDraftChanges;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListDraftStore;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListHooks;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.common.TaskListSectionDeclaration;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.GroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.MediationAndSettlement;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.RentArrearsGroundsForPossessionPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordAssuredAdditionalGroundsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordAssuredNoArrearsGroundsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.util.PossessionGroundsValidationUtil;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordTenancyAnswersCleaner;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.ground.PrivateLandlordClaimGroundService;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.AssuredTenancyRentSectionRoutingPolicy;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.RentSectionRoutingService;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The private landlord's assured grounds as the task list saves them to the draft, through the claim's real grounds
 * pages. A page whose show condition has just turned false is left out of the answers a mid-event sees, so what its
 * callback clears reaches the draft only as a value it writes.
 */
class PrivateLandlordAssuredGroundsDraftTest {

    private static final long CASE_REFERENCE = 1798447756911670L;
    private static final String CASE_TYPE = "PCS";
    private static final String EVENT = "resumePossessionClaim";

    private final ObjectMapper mapper = new JacksonConfiguration().getMapper();
    private final AtomicReference<String> storedDraft = new AtomicReference<>();
    private final ResolvedCCDConfig<PCSCase, State, UserRole> config = config();

    @Test
    void shouldDropTheRentArrearsGroundsWhenRentArrearsChangesToNo() {
        storedDraft.set("""
            {"claimantTypePrivateLandlord":"Yes",
            "tenancy_PrivateLandlordTypeOfTenancyLicence":"ASSURED_TENANCY",
            "claimDueToRentArrears":"Yes",
            "rentArrears_RentArrearsGrounds":["PERSISTENT_DELAY_GROUND11","SERIOUS_RENT_ARREARS_GROUND8"],
            "hasOtherAdditionalGrounds":"Yes",
            "plGrounds_AdditionalMandatoryGrounds":["GROUND_1"],
            "savedPageIds":["groundsForPossession","groundForPossessionRentArrears",
            "privateLandlordAssuredAdditionalGrounds"]}""");

        PCSCase payload = assuredCase();
        payload.setClaimDueToRentArrears(YesOrNo.NO);
        continueFrom("groundsForPossession", payload);

        JsonNode draft = draft();
        assertThat(draft.path("claimDueToRentArrears").asText()).isEqualTo("No");
        assertThat(draft.path("rentArrears_RentArrearsGrounds")).isEmpty();
        assertThat(draft.path("plGrounds_AdditionalMandatoryGrounds")).isEmpty();
    }

    @Test
    void shouldDropTheNoRentArrearsGroundsWhenRentArrearsChangesToYes() {
        storedDraft.set("""
            {"claimantTypePrivateLandlord":"Yes",
            "tenancy_PrivateLandlordTypeOfTenancyLicence":"ASSURED_TENANCY",
            "claimDueToRentArrears":"No",
            "plGrounds_NoArrearsMandatoryGrounds":["GROUND_6"],
            "plGrounds_NoArrearsDiscretionaryGrounds":["GROUND_9"],
            "savedPageIds":["groundsForPossession","privateLandlordAssuredNoArrearsGrounds"]}""");

        PCSCase payload = assuredCase();
        payload.setClaimDueToRentArrears(YesOrNo.YES);
        continueFrom("groundsForPossession", payload);

        JsonNode draft = draft();
        assertThat(draft.path("plGrounds_NoArrearsMandatoryGrounds")).isEmpty();
        assertThat(draft.path("plGrounds_NoArrearsDiscretionaryGrounds")).isEmpty();
    }

    @Test
    void shouldKeepTheGroundsAsChosenUntilTheUserMovesOnFromTheGroundsPage() {
        storedDraft.set("""
            {"claimantTypePrivateLandlord":"Yes",
            "tenancy_PrivateLandlordTypeOfTenancyLicence":"ASSURED_TENANCY",
            "claimDueToRentArrears":"No",
            "savedPageIds":["groundsForPossession"]}""");

        PCSCase payload = assuredCase();
        payload.setPrivateLandlordClaim(PrivateLandlordClaim.builder()
            .groundsForPossession(PrivateLandlordGroundsForPossession.builder()
                .noArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround.GROUND_1,
                                                  PrivateLandlordAssuredMandatoryGround.GROUND_8))
                .build())
            .build());
        continueFrom(PrivateLandlordAssuredNoArrearsGroundsPage.PAGE_ID, payload);

        JsonNode draft = draft();
        assertThat(draft.path("claimDueToRentArrears").asText()).isEqualTo("No");
        assertThat(draft.path("plGrounds_NoArrearsMandatoryGrounds")).extracting(JsonNode::asText)
            .containsExactlyInAnyOrder("GROUND_1", "GROUND_8");
        assertThat(draft.path("plGrounds_ShowAssuredReasonsPage").asText()).isEqualTo("Yes");
    }

    @Test
    void shouldMakeTheClaimOneForRentArrearsWhenARentArrearsGroundIsChosenWithoutRentArrears() {
        storedDraft.set("""
            {"claimantTypePrivateLandlord":"Yes",
            "tenancy_PrivateLandlordTypeOfTenancyLicence":"ASSURED_TENANCY",
            "claimDueToRentArrears":"No",
            "savedPageIds":["groundsForPossession"]}""");

        PCSCase payload = assuredCase();
        payload.setPrivateLandlordClaim(PrivateLandlordClaim.builder()
            .groundsForPossession(PrivateLandlordGroundsForPossession.builder()
                .noArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround.GROUND_1,
                                                  PrivateLandlordAssuredMandatoryGround.GROUND_8))
                .build())
            .build());
        continueFrom(PrivateLandlordAssuredNoArrearsGroundsPage.PAGE_ID, payload);
        continueFrom("mediationAndSettlement", assuredCase());

        JsonNode draft = draft();
        assertThat(draft.path("claimDueToRentArrears").asText()).isEqualTo("Yes");
        assertThat(draft.path("rentArrears_RentArrearsGrounds")).extracting(JsonNode::asText)
            .containsExactly("SERIOUS_RENT_ARREARS_GROUND8");
        assertThat(draft.path("hasOtherAdditionalGrounds").asText()).isEqualTo("Yes");
        assertThat(draft.path("plGrounds_AdditionalMandatoryGrounds")).extracting(JsonNode::asText)
            .containsExactly("GROUND_1");
        assertThat(draft.path("plGrounds_ShowAssuredReasonsPage").asText()).isEqualTo("Yes");
        assertThat(draft.path("plGrounds_NoArrearsMandatoryGrounds")).isEmpty();
        assertThat(draft.path("savedPageIds")).extracting(JsonNode::asText)
            .contains("groundsForPossession", "mediationAndSettlement");

        PCSCase saved = savedCase();
        assertThat(rentSectionRouting().shouldShowRentSection(saved)).isEqualTo(YesOrNo.YES);
        assertThat(new PrivateLandlordClaimGroundService().assuredGrounds(saved))
            .extracting(ClaimGroundEntity::getCode)
            .containsExactlyInAnyOrder("GROUND_1", "GROUND_8");
    }

    @Test
    void shouldAskForNoAdditionalGroundsWhenOnlyRentArrearsGroundsAreChosenWithoutRentArrears() {
        storedDraft.set("""
            {"claimantTypePrivateLandlord":"Yes",
            "tenancy_PrivateLandlordTypeOfTenancyLicence":"ASSURED_TENANCY",
            "claimDueToRentArrears":"No",
            "savedPageIds":["groundsForPossession"]}""");

        PCSCase payload = assuredCase();
        payload.setPrivateLandlordClaim(PrivateLandlordClaim.builder()
            .groundsForPossession(PrivateLandlordGroundsForPossession.builder()
                .noArrearsDiscretionaryGrounds(Set.of(PrivateLandlordAssuredDiscretionaryGround.GROUND_10,
                                                      PrivateLandlordAssuredDiscretionaryGround.GROUND_11))
                .build())
            .build());
        continueFrom(PrivateLandlordAssuredNoArrearsGroundsPage.PAGE_ID, payload);
        continueFrom("mediationAndSettlement", assuredCase());

        JsonNode draft = draft();
        assertThat(draft.path("claimDueToRentArrears").asText()).isEqualTo("Yes");
        assertThat(draft.path("rentArrears_RentArrearsGrounds")).extracting(JsonNode::asText)
            .containsExactlyInAnyOrder("RENT_ARREARS_GROUND10", "PERSISTENT_DELAY_GROUND11");
        assertThat(draft.path("hasOtherAdditionalGrounds").asText()).isEqualTo("No");
        assertThat(draft.path("plGrounds_AdditionalDiscretionaryGrounds")).isEmpty();
        assertThat(draft.path("plGrounds_NoArrearsDiscretionaryGrounds")).isEmpty();
    }

    private void continueFrom(String pageId, PCSCase payload) {
        CaseDetails<PCSCase, State> details = CaseDetails.<PCSCase, State>builder()
            .id(CASE_REFERENCE)
            .state(State.AWAITING_SUBMISSION_TO_HMCTS)
            .data(payload)
            .build();
        session().midEvent(pageId, details, details, midEventOf(pageId));
    }

    private static PCSCase assuredCase() {
        return PCSCase.builder()
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                .privateLandlordTypeOfTenancyLicence(
                    PrivateLandlordTenancyLicenceType.ASSURED_TENANCY)
                .build())
            .build();
    }

    private PCSCase savedCase() {
        try {
            PCSCase saved = mapper.treeToValue(draft(), PCSCase.class);
            saved.setLegislativeCountry(LegislativeCountry.ENGLAND);
            return saved;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static RentSectionRoutingService rentSectionRouting() {
        return new RentSectionRoutingService(List.of(new AssuredTenancyRentSectionRoutingPolicy()));
    }

    private JsonNode draft() {
        try {
            return mapper.readTree(storedDraft.get());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private TaskListSession session() {
        var beans = new DefaultListableBeanFactory();
        beans.registerSingleton("store", new RecordingDraftStore(storedDraft, mapper));
        var runtime = new TaskListRuntime(new ResolvedConfigRegistry(List.of(config)), mapper,
            (ObjectProvider) beans.getBeanProvider(TaskListDraftStore.class),
            (ObjectProvider) beans.getBeanProvider(TaskListHooks.class));
        return runtime.open(CASE_TYPE, EVENT, CASE_REFERENCE, State.AWAITING_SUBMISSION_TO_HMCTS.name())
            .orElseThrow();
    }

    @SuppressWarnings("rawtypes")
    private MidEvent midEventOf(String pageId) {
        Event<PCSCase, UserRole, State> event = config.getEvents().get(EVENT);
        return event.getFields().getPagesToMidEvent().get(pageId);
    }

    private static ResolvedCCDConfig<PCSCase, State, UserRole> config() {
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
        pages.section(new TaskListSectionDeclaration("about-the-tenancy", "About the tenancy",
                                                     section -> section.completedBy("mediationAndSettlement")));
        pages.page("tenancy")
            .optional(PCSCase::getClaimantTypePrivateLandlord)
            .complex(PCSCase::getTenancyLicenceDetails)
                .optional(TenancyLicenceDetails::getPrivateLandlordTypeOfTenancyLicence)
            .done();
        PossessionGroundsValidationUtil validation =
            new PossessionGroundsValidationUtil(new TextAreaValidationService());
        new GroundsForPossession(new PrivateLandlordTenancyAnswersCleaner()).addTo(pages);
        new RentArrearsGroundsForPossessionPage().addTo(pages);
        new PrivateLandlordAssuredAdditionalGroundsPage(validation).addTo(pages);
        new PrivateLandlordAssuredNoArrearsGroundsPage(validation).addTo(pages);
        new MediationAndSettlement().addTo(pages);
        return builder.build();
    }

    private record RecordingDraftStore(AtomicReference<String> draft, ObjectMapper mapper)
        implements TaskListDraftStore {

        @Override
        public Optional<String> load(long caseReference, String eventId) {
            return Optional.ofNullable(draft.get());
        }

        @Override
        public void patch(long caseReference, String eventId, TaskListDraftChanges changes) {
            try {
                JsonNode current = draft.get() == null ? mapper.createObjectNode() : mapper.readTree(draft.get());
                draft.set(mapper.writeValueAsString(changes.applyTo(current)));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public void reset(long caseReference, String eventId) {
            draft.set("{}");
        }
    }
}
