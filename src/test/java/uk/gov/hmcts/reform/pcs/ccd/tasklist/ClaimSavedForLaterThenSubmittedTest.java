package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.google.common.collect.ImmutableSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.util.LinkedMultiValueMap;
import uk.gov.hmcts.ccd.sdk.ConfigBuilderImpl;
import uk.gov.hmcts.ccd.sdk.ResolvedCCDConfig;
import uk.gov.hmcts.ccd.sdk.ResolvedConfigRegistry;
import uk.gov.hmcts.ccd.sdk.api.AfterCommit;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.MidEvent;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.runtime.TaskListRuntime;
import uk.gov.hmcts.ccd.sdk.runtime.TaskListSession;
import uk.gov.hmcts.ccd.sdk.tasklist.SectionStatus;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListDraftChanges;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListDraftStore;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListHooks;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskStatus;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.CompletionNextStep;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.AgreementClaimantLegalRep;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.ClaimTaskListSections;
import uk.gov.hmcts.reform.pcs.ccd.event.ResumePossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.event.ResumePossessionClaimConfigurer;
import uk.gov.hmcts.reform.pcs.ccd.page.makeaclaim.StatementOfTruth;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClaimantInformationPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.CompletingYourClaim;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.service.AddressValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.PossessiveNameService;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeService;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.reference.dto.OrganisationDetailsResponse;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * A claim a legal representative fills in in one go, saves with "Save it for later", and submits later from the
 * "Check your answers and submit" section, through the claim's real pages and the task list's draft. Manage Case
 * sends back only the pages visited in the session, so the later submit brings none of the About you answers itself.
 */
@ExtendWith(MockitoExtension.class)
class ClaimSavedForLaterThenSubmittedTest {

    private static final long CASE_REFERENCE = 1798449807492932L;
    private static final String CASE_TYPE = "PCS";
    private static final String EVENT = "resumePossessionClaim";
    private static final String ORGANISATION_NAME = "Test Organisation";
    private static final String USER_EMAIL = "pcs-solicitor1@example.com";
    private static final AddressUK ORGANISATION_ADDRESS = AddressUK.builder()
        .addressLine1("10 Org Street").postTown("Cardiff").postCode("CF24 5JT").build();
    private static final String FORMATTED_ADDRESS = "10 Org Street<br>Cardiff<br>CF24 5JT";
    private static final AddressUK PROPERTY_ADDRESS = AddressUK.builder()
        .addressLine1("1 Rse Way").postTown("London").postCode("W3 7RX").build();
    private static final int LOCATION = 20262;
    private static final int REGION = 1;

    private final ObjectMapper mapper = new JacksonConfiguration().getMapper();
    private final AtomicReference<String> storedDraft = new AtomicReference<>();
    private final ResolvedCCDConfig<PCSCase, State, UserRole> config = config();

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private PartyService partyService;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private OrganisationService organisationService;
    @Mock
    private SchedulerClient schedulerClient;
    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private AddressFormatter addressFormatter;
    @Mock
    private FeeService feeService;
    @Mock
    private MoneyFormatter moneyFormatter;
    @Mock
    private NotificationService notificationService;
    @Mock
    private ClaimTaskListHooks taskListHooks;

    private ResumePossessionClaim resumePossessionClaim;

    @BeforeEach
    void setUp() {
        UserInfo user = mock(UserInfo.class);
        lenient().when(user.getSub()).thenReturn(USER_EMAIL);
        lenient().when(securityContextService.getCurrentUserDetails()).thenReturn(user);
        OrganisationDetailsResponse organisation = OrganisationDetailsResponse.builder()
            .name(ORGANISATION_NAME).build();
        lenient().when(organisationService.getOrganisationDetailsForCurrentUser()).thenReturn(organisation);
        lenient().when(organisationService.getOrganisationAddress(organisation)).thenReturn(ORGANISATION_ADDRESS);
        lenient().when(addressFormatter.formatMediumAddress(eq(ORGANISATION_ADDRESS), any()))
            .thenReturn(FORMATTED_ADDRESS);
        lenient().doAnswer(invocation -> {
            PCSCase caseData = invocation.getArgument(0);
            caseData.setCaseManagementLocationNumber(LOCATION);
            caseData.setRegionId(REGION);
            return null;
        }).when(pcsCaseService).allocateRegionId(any(PCSCase.class));
        lenient().when(taskListHooks.usesTaskList()).thenReturn(true);
        PcsCaseEntity caseEntity = mock(PcsCaseEntity.class);
        lenient().when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(caseEntity);
        lenient().when(partyService.getPrimaryClaimantPartyEntity(caseEntity)).thenReturn(new PartyEntity());
        lenient().when(feeService.getFee(FeeType.CASE_ISSUE_FEE))
            .thenReturn(FeeDetails.builder().feeAmount(new BigDecimal("415.00")).build());

        resumePossessionClaim = new ResumePossessionClaim(
            pcsCaseService, partyService, securityContextService, organisationService, schedulerClient,
            draftCaseDataService, addressFormatter, feeService, moneyFormatter,
            mock(ResumePossessionClaimConfigurer.class), notificationService, mock(FeatureFlagView.class),
            taskListHooks);
    }

    @Test
    void shouldSubmitTheClaimantDetailsThatStartFilledInWhenTheClaimWasSavedForLater() {
        fillInAboutYouAndSaveForLater();

        PCSCase resumed = storedCase();
        resumed.setCompletionNextStep(CompletionNextStep.SUBMIT_AND_PAY_NOW);
        continueFrom("completingYourClaim", resumed);
        resumed.setStatementOfTruth(signedByTheLegalRepresentative());
        continueFrom("statementOfTruth", resumed);
        submit(resumed);

        ArgumentCaptor<PCSCase> submitted = ArgumentCaptor.forClass(PCSCase.class);
        verify(pcsCaseService).createMainClaimOnCase(anyLong(), submitted.capture());
        ClaimantInformation claimant = submitted.getValue().getClaimantInformation();
        assertThat(claimant.getOrgNameFound()).isEqualTo(YesOrNo.YES);
        assertThat(claimant.getClaimantName()).isEqualTo(ORGANISATION_NAME);
        assertThat(claimant.getIsClaimantNameCorrect()).isEqualTo(VerticalYesNo.YES);
        ClaimantContactPreferences contact = submitted.getValue().getClaimantContactPreferences();
        assertThat(contact.getClaimantContactEmail()).isEqualTo(USER_EMAIL);
        assertThat(contact.getIsCorrectClaimantContactEmail()).isEqualTo(VerticalYesNo.YES);
        assertThat(contact.getOrgAddressFound()).isEqualTo(YesOrNo.YES);
        assertThat(contact.getOrganisationAddress()).isEqualTo(ORGANISATION_ADDRESS);
        assertThat(contact.getIsCorrectClaimantContactAddress()).isEqualTo(VerticalYesNo.YES);
        assertThat(submitted.getValue().getCaseManagementLocationNumber()).isEqualTo(LOCATION);
        assertThat(submitted.getValue().getRegionId()).isEqualTo(REGION);
    }

    @Test
    void shouldSendTheSavedForLaterEmailToTheUserWhenTheClaimIsSavedFromALaterSection() {
        fillInAboutYouAndSaveForLater();

        PCSCase resumed = storedCase();
        resumed.setCompletionNextStep(CompletionNextStep.SAVE_IT_FOR_LATER);
        continueFrom("completingYourClaim", resumed);
        submit(resumed);

        ArgumentCaptor<PCSCase> saved = ArgumentCaptor.forClass(PCSCase.class);
        verify(notificationService, times(2))
            .sendClaimantDraftSavedForLaterEmailNotification(anyLong(), saved.capture());
        assertThat(saved.getAllValues().getLast().getClaimantContactPreferences().getClaimantContactEmail())
            .isEqualTo(USER_EMAIL);
    }

    @Test
    void shouldLeaveCheckYourAnswersAndSubmitInProgressAfterSaveItForLater() {
        fillInAboutYouAndSaveForLater();

        Map<String, TaskStatus> statuses = statuses();

        assertThat(statuses.get(ClaimTaskListSections.ABOUT_YOU)).isEqualTo(TaskStatus.DONE);
        assertThat(statuses.get(ClaimTaskListSections.CHECK_AND_SUBMIT)).isEqualTo(TaskStatus.IN_PROGRESS);
    }

    @Test
    void shouldLeaveCheckYourAnswersAndSubmitInProgressUntilTheClaimIsSubmitted() {
        fillInAboutYouAndSaveForLater();
        PCSCase resumed = storedCase();
        resumed.setCompletionNextStep(CompletionNextStep.SUBMIT_AND_PAY_NOW);
        continueFrom("completingYourClaim", resumed);
        resumed.setStatementOfTruth(signedByTheLegalRepresentative());
        continueFrom("statementOfTruth", resumed);

        assertThat(statuses().get(ClaimTaskListSections.CHECK_AND_SUBMIT)).isEqualTo(TaskStatus.IN_PROGRESS);
    }

    /**
     * Every page in one session, with the values start filled in on the read-only fields of the pages visited, as
     * Manage Case sends them back, then "Save it for later" and "Save claim".
     */
    private void fillInAboutYouAndSaveForLater() {
        PCSCase session = storedCase();
        session.setClaimantInformation(ClaimantInformation.builder()
            .orgNameFound(YesOrNo.YES)
            .claimantName(ORGANISATION_NAME)
            .isClaimantNameCorrect(VerticalYesNo.YES)
            .build());
        continueFrom("claimantInformation", session);
        session.setClaimantContactPreferences(ClaimantContactPreferences.builder()
            .claimantContactEmail(USER_EMAIL)
            .isCorrectClaimantContactEmail(VerticalYesNo.YES)
            .orgAddressFound(YesOrNo.YES)
            .organisationAddress(ORGANISATION_ADDRESS)
            .formattedClaimantContactAddress(FORMATTED_ADDRESS)
            .isCorrectClaimantContactAddress(VerticalYesNo.YES)
            .claimantProvidePhoneNumber(VerticalYesNo.NO)
            .build());
        continueFrom("contactPreferences", session);
        session.setCompletionNextStep(CompletionNextStep.SAVE_IT_FOR_LATER);
        continueFrom("completingYourClaim", session);
        submit(session);
    }

    private static StatementOfTruthDetails signedByTheLegalRepresentative() {
        return StatementOfTruthDetails.builder()
            .completedBy(StatementOfTruthCompletedBy.LEGAL_REPRESENTATIVE)
            .agreementClaimantLegalRep(List.of(AgreementClaimantLegalRep.AGREED))
            .fullNameLegalRep("Alex Example")
            .firmNameLegalRep("Example Solicitors LLP")
            .positionLegalRep("Solicitor")
            .build();
    }

    /** The case as Manage Case holds it for a new session: what is stored on the case, without the draft. */
    private static PCSCase storedCase() {
        return PCSCase.builder()
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .propertyAddress(PROPERTY_ADDRESS)
            .claimantCircumstances(ClaimantCircumstances.builder().build())
            .build();
    }

    private void continueFrom(String pageId, PCSCase payload) {
        CaseDetails<PCSCase, State> details = CaseDetails.<PCSCase, State>builder()
            .id(CASE_REFERENCE)
            .state(State.AWAITING_SUBMISSION_TO_HMCTS)
            .data(payload)
            .build();
        session().midEvent(pageId, details, details, midEventOf(pageId));
    }

    private void submit(PCSCase payload) {
        PCSCase merged = (PCSCase) session().mergeForSubmit(payload);
        SubmitResponse<State> response = resumePossessionClaim.submit(new EventPayload<>(
            CASE_REFERENCE, merged, new LinkedMultiValueMap<>(), new AfterCommit(), null,
            State.AWAITING_SUBMISSION_TO_HMCTS));
        assertThat(response.getErrors()).isNullOrEmpty();
    }

    private Map<String, TaskStatus> statuses() {
        TaskListSession session = session();
        JsonNode viewed = session.snapshot(session.mergeForSubmit(storedCase()));
        Map<String, TaskStatus> statuses = new HashMap<>();
        for (SectionStatus<Object> status : session.sectionStatuses(viewed)) {
            statuses.put(status.section().getId(), status.status());
        }
        return statuses;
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
            .taskList(taskList -> taskList.tab(ClaimTaskListSections.TAB_ID)
                .submitSection(ClaimTaskListSections.CHECK_AND_SUBMIT));

        PageBuilder pages = new PageBuilder(event);
        pages.section(ClaimTaskListSections.aboutYou());
        new ClaimantInformationPage(new PossessiveNameService()).addTo(pages);
        new ContactPreferences(mock(AddressValidator.class), new TextAreaValidationService()).addTo(pages);
        pages.section(ClaimTaskListSections.checkYourAnswersAndSubmit());
        new CompletingYourClaim().addTo(pages);
        new StatementOfTruth().addTo(pages);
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
