package uk.gov.hmcts.reform.pcs.ccd.event;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.google.common.collect.ImmutableSet;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.ccd.sdk.ConfigBuilderImpl;
import uk.gov.hmcts.ccd.sdk.ResolvedCCDConfig;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.MidEvent;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.AcceptReject;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.EnforcementDecision;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RejectionReason;
import uk.gov.hmcts.reform.pcs.ccd.event.caseworker.assigncase.AssignCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.BailiffDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.BailiffAllocationEntity;
import uk.gov.hmcts.reform.pcs.ccd.page.caseworker.assigncase.FindBailiff;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.BailiffAllocationRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.BailiffAssignmentService;
import uk.gov.hmcts.reform.pcs.ccd.type.StaffUser;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.reference.service.StaffProfileService;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.assignCase;

@PcsCcdEventTest
class AssignCaseIT extends AbstractPostgresContainerIT {

    private static final String ALEX = "11111111-1111-4111-8111-111111111111";
    private static final String SAM = "22222222-2222-4222-8222-222222222222";
    private static final String PATH = "/refdata/case-worker/users/fetchUsersById";
    private static final WireMockServer STAFF_RD = new WireMockServer(wireMockConfig().dynamicPort());

    static {
        STAFF_RD.start();
    }

    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private IssuedCases cases;
    @Autowired
    private EnforcementOrderRepository applications;
    @Autowired
    private BailiffAllocationRepository allocations;
    @Autowired
    private AssignCase assignCaseEvent;
    @Autowired
    private SecurityContextService securityContext;
    @Autowired
    private FeatureToggleService flags;
    @Autowired
    @Qualifier("systemUpdateUserTokenProvider")
    private IdamTokenProvider systemTokens;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @MockitoSpyBean
    private StaffProfileService staffProfiles;

    private long caseReference;
    private UUID applicationId;
    private Integer warrantId;
    private CcdEventTestSupport.Actor actor;

    @DynamicPropertySource
    static void staffApi(DynamicPropertyRegistry registry) {
        registry.add("rd-caseworker.api-url", STAFF_RD::baseUrl);
    }

    @AfterAll
    static void stopStaffRd() {
        STAFF_RD.stop();
    }

    @BeforeEach
    void setUp() {
        STAFF_RD.resetAll();
        doReturn(true).when(flags).isEnabled(FeatureFlag.BAILIFF_MANAGEMENT);
        doReturn("Bearer test-system-token").when(systemTokens).getAuthToken();
        caseReference = cases.issue();
        AtomicReference<UUID> id = new AtomicReference<>();
        cases.update(caseReference, pcsCase -> {
            EnforcementOrderEntity application = EnforcementOrderEntity.builder()
                .pcsCase(pcsCase).state(EnforcementState.AWAITING_BAILIFF_ALLOCATION)
                .enforcementOrder(EnforcementOrder.builder().build()).build();
            application.setWarrantDetails(WarrantEntity.builder().enfApplication(application).build());
            pcsCase.getEnforcementOrders().add(application);
            id.set(applications.saveAndFlush(application).getId());
            warrantId = application.getWarrantDetails().getId();
        });
        applicationId = id.get();
        actor = events.registerActor("Test", "Administrator", "caseworker-pcs", "bailiff-admin");
        staff(ALEX, "Alex", "alex.smith@example.test");
        staff(SAM, "Sam", "sam.patel@example.test");
    }

    @ParameterizedTest
    @EnumSource(AcceptReject.class)
    void warrantDecisionControlsWhetherTheCaseCanBeAssigned(AcceptReject decision) {
        cases.update(caseReference, pcsCase -> pcsCase.getEnforcementOrders().stream()
            .filter(order -> order.getId().equals(applicationId)).findFirst().orElseThrow()
            .setState(EnforcementState.CASE_PROGRESSION));
        var caseworker = events.registerActor("Test", "Caseworker", "caseworker-pcs", "hearing-centre-admin");
        events.start(caseReference, EventId.decideEnforcement.name()).as(caseworker).startExpectingSuccess()
            .edit(data -> data.setEnforcementDecision(EnforcementDecision.builder()
                .warrantId(warrantId).acceptReject(decision).rejectionReason(RejectionReason.OTHER)
                .otherRejectionDetails("Test rejection").build()))
            .submitExpectingSuccess();
        String expectedState = decision == AcceptReject.ACCEPT ? "AWAITING_BAILIFF_ALLOCATION" : "CLOSED";
        assertThat(jdbc.queryForObject("SELECT state FROM enf_application WHERE id = ?", String.class, applicationId))
            .isEqualTo(expectedState);
        if (decision == AcceptReject.ACCEPT) {
            events.event(caseReference, assignCase.name(), input(ALEX)).as(actor).submitExpectingSuccess();
            assertThat(savedId()).isEqualTo(ALEX);
            assertThat(jdbc.queryForObject("SELECT state FROM enf_application WHERE id = ?",
                String.class, applicationId)).isEqualTo("AWAITING_SCHEDULING");
        } else {
            assertThat(savedId()).isNull();
            assertThat(applications.findById(applicationId).orElseThrow().getState())
                .isEqualTo(EnforcementState.CLOSED);
        }
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"BAILIFF_ADMIN", "HEARING_CENTRE_ADMIN", "HEARING_CENTRE_TEAM_LEADER"})
    void permittedStaffCanAllocateTheSelectedPersonWithoutChangingTheMainCaseState(UserRole role) {
        actor = events.registerActor("Test", "Staff", "caseworker-pcs", role.getRole());
        var started = events.start(caseReference, assignCase.name()).as(actor).startExpectingSuccess();
        assertThat(started.caseData().getBailiffAssignmentApplicationId()).isEqualTo(applicationId);
        assertThat(started.caseData().getBailiffDetails().getName()).isNull();
        var accepted = started.edit(data -> data.setBailiffDetails(new BailiffDetails(new StaffUser(ALEX),
            "client-supplied-address@example.test"))).submitExpectingSuccess();
        assertThat(accepted.confirmationBody())
            .contains("Case assigned to Alex Smith", String.valueOf(caseReference))
            .doesNotContain("Warrant number", "Warrant Number", "warrant number");
        assertThat(accepted.state()).isEqualTo(State.CASE_ISSUED);
        assertThat(jdbc.queryForObject("SELECT state FROM enf_application WHERE id = ?", String.class, applicationId))
            .isEqualTo("AWAITING_SCHEDULING");
        assertThat(savedId()).isEqualTo(ALEX);
        assertThat(accepted.rawData().has("bailiffDetails")).isFalse();
        STAFF_RD.verify(postRequestedFor(urlEqualTo(PATH))
            .withHeader("Authorization", equalTo("Bearer test-system-token"))
            .withRequestBody(equalToJson("{\"userIds\":[\"" + ALEX + "\"]}")));
    }

    @Test
    void continueAndChangingTheBailiffDoNotWriteAnAllocationUntilSubmission() {
        var data = events.start(caseReference, assignCase.name()).as(actor).startExpectingSuccess().caseData();
        data.setBailiffDetails(new BailiffDetails(new StaffUser(ALEX), null));
        continueSelection(data);
        assertThat(data.getBailiffDetails().getEmail()).isEqualTo("alex.smith@example.test");
        assertThat(savedId()).isNull();
        data.getBailiffDetails().setName(new StaffUser(SAM));
        continueSelection(data);
        assertThat(data.getBailiffDetails().getEmail()).isEqualTo("sam.patel@example.test");
        assertThat(savedId()).isNull();
        events.event(caseReference, assignCase.name(), data).as(actor).submitExpectingSuccess();
        assertThat(savedId()).isEqualTo(SAM);
        var restart = events.start(caseReference, assignCase.name()).as(actor).startExpectingSuccess().caseData();
        assertThat(restart.getBailiffDetails().getName().getIdamId()).isEqualTo(SAM);
        assertThat(restart.getBailiffDetails().getEmail()).isNull();
        staff(SAM, "Sam", "sam.new-address@example.test");
        continueSelection(restart);
        assertThat(restart.getBailiffDetails().getEmail()).isEqualTo("sam.new-address@example.test");
    }

    @Test
    void missingEmailUsesNotProvidedAndStillSavesTheAllocation() {
        staff(ALEX, "Alex", null);
        var data = input(ALEX);
        continueSelection(data);
        assertThat(data.getBailiffDetails().getEmail()).isEqualTo("Not provided");
        events.event(caseReference, assignCase.name(), data).as(actor).submitExpectingSuccess();
        assertThat(savedId()).isEqualTo(ALEX);
    }

    @Test
    void failedLookupPreventsSubmissionAndLeavesTheExistingAllocationUntouched() {
        events.event(caseReference, assignCase.name(), input(ALEX)).as(actor).submitExpectingSuccess();
        STAFF_RD.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(503)));
        var rejected = events.event(caseReference, assignCase.name(), input(SAM)).as(actor).submitExpectingErrors();
        assertThat(rejected.errors()).containsExactly(FindBailiff.LOOKUP_FAILED);
        assertThat(savedId()).isEqualTo(ALEX);
    }

    @Test
    void claimantCannotAllocateAnEnforcementApplication() {
        var claimant = events.registerActor("Test", "Claimant", "caseworker-pcs-solicitor");
        var rejected = events.event(caseReference, assignCase.name(), input(ALEX))
            .as(claimant).submitExpectingErrors();
        assertThat(rejected.errors()).containsExactly(BailiffAssignmentService.NOT_AUTHORISED);
        assertThat(savedId()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"bailiff", "bailiff-manager"})
    void deferredBailiffRolesCannotAssignCases(String role) {
        PCSCase data = input(ALEX);
        var deferredActor = events.registerActor("Test", "Deferred", "caseworker-pcs", role);
        var rejected = events.event(caseReference, assignCase.name(), data)
            .as(deferredActor).submitExpectingErrors();
        assertThat(rejected.errors()).containsExactly(BailiffAssignmentService.NOT_AUTHORISED);
        assertThat(savedId()).isNull();
    }

    @Test
    void missingSelectionIsRejectedWithoutSavingAnAllocation() {
        var rejected = events.event(caseReference, assignCase.name(), input(null)).as(actor).submitExpectingErrors();
        assertThat(rejected.errors()).containsExactly("Select a bailiff");
        assertThat(savedId()).isNull();
    }

    @Test
    void firstAllocationCreatesAnActiveRecordBeforeAnEvictionIsScheduled() {
        events.event(caseReference, assignCase.name(), input(ALEX)).as(actor).submitExpectingSuccess();
        var allocation = allocations.findByEnfWarrantIdAndEndDateIsNull(warrantId).orElseThrow();
        assertThat(allocation.getAllocatedBailiff()).isEqualTo(ALEX);
        assertThat(allocation.getStartDate()).isNotNull();
        assertThat(allocation.getEndDate()).isNull();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM bailiff_allocation WHERE enf_warrant_id = ?",
            Integer.class, warrantId)).isEqualTo(1);
    }

    @Test
    void allocationUsesOnlyTheFiveApprovedColumnsAndDoesNotCreateASchedulingTable() {
        var columns = jdbc.queryForList("""
            SELECT column_name FROM information_schema.columns
            WHERE table_schema = 'public' AND table_name = 'bailiff_allocation'
            ORDER BY ordinal_position
            """, String.class);
        assertThat(columns).containsExactly("id", "enf_warrant_id", "allocated_bailiff", "start_date", "end_date");
        assertThat(jdbc.queryForObject("""
            SELECT data_type FROM information_schema.columns
            WHERE table_schema = 'public' AND table_name = 'bailiff_allocation' AND column_name = 'allocated_bailiff'
            """, String.class)).isEqualTo("text");
        assertThat(jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.tables
            WHERE table_schema = 'public' AND table_name = 'scheduled_eviction'
            """, Integer.class)).isZero();
    }

    @Test
    void legacyNumericIdCanBePersistedAndSelectedAgain() {
        staff("1245", "Alex", "alex@example.test");
        events.event(caseReference, assignCase.name(), input("1245")).as(actor).submitExpectingSuccess();
        assertThat(savedId()).isEqualTo("1245");
        var restart = events.start(caseReference, assignCase.name()).as(actor).startExpectingSuccess().caseData();
        assertThat(restart.getBailiffDetails().getName().getIdamId()).isEqualTo("1245");
    }

    @Test
    void reassignmentEndsThePreviousAllocationAndKeepsOnlyTheNewBailiffActive() {
        events.event(caseReference, assignCase.name(), input(ALEX)).as(actor).submitExpectingSuccess();
        var previous = allocations.findByEnfWarrantIdAndEndDateIsNull(warrantId).orElseThrow();
        cases.update(caseReference, pcsCase -> pcsCase.getEnforcementOrders().stream()
            .filter(order -> order.getId().equals(applicationId)).findFirst().orElseThrow()
            .setState(EnforcementState.AWAITING_PROPERTY_VISIT));
        events.event(caseReference, assignCase.name(), input(SAM)).as(actor).submitExpectingSuccess();
        var current = allocations.findByEnfWarrantIdAndEndDateIsNull(warrantId).orElseThrow();
        var ended = allocations.findById(previous.getId()).orElseThrow();
        assertThat(current.getId()).isNotEqualTo(previous.getId());
        assertThat(current.getAllocatedBailiff()).isEqualTo(SAM);
        assertThat(ended.getAllocatedBailiff()).isEqualTo(ALEX);
        assertThat(ended.getStartDate()).isEqualTo(previous.getStartDate());
        assertThat(ended.getEndDate()).isEqualTo(current.getStartDate());
        assertThat(jdbc.queryForObject("SELECT state FROM enf_application WHERE id = ?", String.class, applicationId))
            .isEqualTo("AWAITING_PROPERTY_VISIT");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM bailiff_allocation WHERE enf_warrant_id = ?",
            Integer.class, warrantId)).isEqualTo(2);
    }

    @Test
    void selectingTheCurrentBailiffDoesNotCreateDuplicateAllocationsOrResetTheStartDate() {
        events.event(caseReference, assignCase.name(), input(ALEX)).as(actor).submitExpectingSuccess();
        var previous = allocations.findByEnfWarrantIdAndEndDateIsNull(warrantId).orElseThrow();
        events.event(caseReference, assignCase.name(), input(ALEX)).as(actor).submitExpectingSuccess();
        var current = allocations.findByEnfWarrantIdAndEndDateIsNull(warrantId).orElseThrow();
        assertThat(current.getId()).isEqualTo(previous.getId());
        assertThat(current.getStartDate()).isEqualTo(previous.getStartDate());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM bailiff_allocation WHERE enf_warrant_id = ?",
            Integer.class, warrantId)).isEqualTo(1);
    }

    @Test
    void closedAllocationsAreNotRestoredAsTheCurrentSelection() {
        events.event(caseReference, assignCase.name(), input(ALEX)).as(actor).submitExpectingSuccess();
        jdbc.update("UPDATE bailiff_allocation SET end_date = start_date WHERE enf_warrant_id = ?", warrantId);
        assertThat(savedId()).isNull();
        var restarted = events.start(caseReference, assignCase.name()).as(actor).startExpectingSuccess().caseData();
        assertThat(restarted.getBailiffDetails().getName()).isNull();
    }

    @Test
    void databaseRejectsTwoActiveAllocationsForTheSameWarrant() {
        events.event(caseReference, assignCase.name(), input(ALEX)).as(actor).submitExpectingSuccess();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update("""
            INSERT INTO bailiff_allocation (enf_warrant_id, allocated_bailiff, start_date)
            VALUES (?, ?, CURRENT_TIMESTAMP)
            """, warrantId, SAM)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(savedId()).isEqualTo(ALEX);
    }

    @Test
    void enforcementStateColumnAcceptsTheLongestPermittedState() {
        jdbc.update("UPDATE enf_application SET state = ? WHERE id = ?",
            "PREPARE_FOR_HEARING_CONDUCT_HEARING", applicationId);
        events.event(caseReference, assignCase.name(), input(ALEX)).as(actor).submitExpectingSuccess();
        assertThat(savedId()).isEqualTo(ALEX);
        assertThat(jdbc.queryForObject("SELECT state FROM enf_application WHERE id = ?", String.class, applicationId))
            .isEqualTo("PREPARE_FOR_HEARING_CONDUCT_HEARING");
    }

    @ParameterizedTest
    @EnumSource(value = EnforcementState.class, names = {"CASE_PROGRESSION", "AWAITING_PROPERTY_VISIT"})
    void stateChangesDuringTheStaffLookupAreRecheckedUnderTheApplicationLock(EnforcementState changedState) {
        PCSCase data = input(ALEX);
        doAnswer(invocation -> {
            Object profile = invocation.callRealMethod();
            var concurrentChange = new TransactionTemplate(transactionManager);
            concurrentChange.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            concurrentChange.executeWithoutResult(status -> jdbc.update(
                "UPDATE enf_application SET state = ? WHERE id = ?", changedState.name(), applicationId));
            return profile;
        }).when(staffProfiles).findByIdamId(ALEX);
        var submission = events.event(caseReference, assignCase.name(), data).as(actor);
        if (changedState == EnforcementState.CASE_PROGRESSION) {
            assertThat(submission.submitExpectingErrors().errors())
                .containsExactly(BailiffAssignmentService.UNAVAILABLE_APPLICATION);
            assertThat(savedId()).isNull();
        } else {
            submission.submitExpectingSuccess();
            assertThat(savedId()).isEqualTo(ALEX);
        }
        assertThat(jdbc.queryForObject("SELECT state FROM enf_application WHERE id = ?", String.class, applicationId))
            .isEqualTo(changedState.name());
    }

    @Test
    void disabledFeaturePreventsAllocationEvenWhenTheEventIsSubmittedDirectly() {
        var data = input(ALEX);
        doReturn(false).when(flags).isEnabled(FeatureFlag.BAILIFF_MANAGEMENT);
        var rejected = events.event(caseReference, assignCase.name(), data).as(actor).submitExpectingErrors();
        assertThat(rejected.errors()).containsExactly(BailiffAssignmentService.NOT_AVAILABLE);
        assertThat(savedId()).isNull();
    }

    @SuppressWarnings("unchecked")
    private void continueSelection(PCSCase data) {
        doReturn(UserInfo.builder().uid(actor.uid()).roles(List.copyOf(actor.details().roles())).build())
            .when(securityContext).getCurrentUserDetails();
        doReturn(actor.authorisation()).when(securityContext).getCurrentUserAuthToken();
        var builder = new ConfigBuilderImpl<PCSCase, State, UserRole>(
            new ResolvedCCDConfig<>(PCSCase.class, State.class, UserRole.class, Map.of(), ImmutableSet.of()));
        assignCaseEvent.configureDecentralised(builder);
        MidEvent<PCSCase, State> callback = builder.build().getEvents().get(assignCase.name())
            .getFields().getPagesToMidEvent().get("findBailiff");
        try {
            var response = callback.handle(CaseDetails.<PCSCase, State>builder()
                .id(caseReference).data(data).build(), null);
            assertThat(response.getErrors()).isNullOrEmpty();
        } finally {
            reset(securityContext);
        }
    }

    private PCSCase input(String id) {
        PCSCase data = events.start(caseReference, assignCase.name()).as(actor).startExpectingSuccess().caseData();
        data.setBailiffAssignmentApplicationId(applicationId);
        data.setBailiffDetails(new BailiffDetails(new StaffUser(id), null));
        return data;
    }

    private String savedId() {
        return allocations.findByEnfWarrantIdAndEndDateIsNull(warrantId)
            .map(BailiffAllocationEntity::getAllocatedBailiff).orElse(null);
    }

    private static void staff(String id, String firstName, String email) {
        String emailJson = email == null ? "null" : "\"" + email + "\"";
        STAFF_RD.stubFor(post(urlEqualTo(PATH)).withRequestBody(equalToJson("{\"userIds\":[\"" + id + "\"]}"))
            .willReturn(okJson("""
                [{"id":"%s","first_name":"%s","last_name":"Smith","email_id":%s,
                  "suspended":"false","work_area":[{"service_code":"AAA3"}]}]
                """.formatted(id, firstName, emailJson))));
    }
}
