package uk.gov.hmcts.reform.pcs.ccd.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.camunda.CamundaService;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.UploadedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.YesNoNotSure;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimType;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantContactDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantResponseStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantResponses;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.PossessionClaimResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.CaseDetailsTab;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.LegalRepPartySelectionService;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.StartEventHandler;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.SubmitEventHandler;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.strategy.CitizenStartEventStrategy;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.strategy.CitizenSubmissionEventStrategy;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.strategy.LegalRepStartEventStrategy;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.strategy.LegalRepSubmissionEventStrategy;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.strategy.SubmitResponseFactory;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.utils.ClaimantProvidedCaseFieldsHydrator;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.utils.DefendantOnlyDraftBuilder;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.utils.PossessionClaimDraftBuilder;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.utils.PossessionClaimMerger;
import uk.gov.hmcts.reform.pcs.ccd.page.respondpossessionclaim.page.RespondToPossessionDraftSavePage;
import uk.gov.hmcts.reform.pcs.ccd.repository.DefendantResponseRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.OrganisationRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.DefendantAccessValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.party.LegalRepForDefendantAccessValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.ClaimResponseService;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.CounterClaimFeeCalculator;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.CounterClaimService;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.CounterClaimSubmitConfirmationService;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.DefendantResponseService;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.PossessionClaimResponseMapper;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.RespondPossessionClaimSubmitService;
import uk.gov.hmcts.reform.pcs.ccd.service.workallocation.TaskDescriptionService;
import uk.gov.hmcts.reform.pcs.ccd.service.workallocation.TranslationWAService;
import uk.gov.hmcts.reform.pcs.ccd.util.SelectedPartyRetriever;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabView;
import uk.gov.hmcts.reform.pcs.ccd.view.NoticeOfPossessionView;
import uk.gov.hmcts.reform.pcs.ccd.view.RentArrearsView;
import uk.gov.hmcts.reform.pcs.ccd.view.RentDetailsView;
import uk.gov.hmcts.reform.pcs.ccd.view.TenancyLicenceView;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.NoticeDetailsBuilder;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeService;
import uk.gov.hmcts.reform.pcs.feesandpay.service.PaymentService;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.model.JourneyType;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mock.Strictness.LENIENT;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.respondPossessionClaim;

@ExtendWith(MockitoExtension.class)
class RespondPossessionClaimTest extends BaseEventTest {

    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private ClaimResponseService claimResponseService;
    @Mock(strictness = LENIENT)
    private PcsCaseService pcsCaseService;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private PossessionClaimResponseMapper responseMapper;
    @Mock
    private DefendantAccessValidator accessValidator;
    @Mock
    private DefendantResponseService defendantResponseService;
    @Mock
    private TranslationWAService translationWAService;
    @Mock
    private DefendantResponseRepository defendantResponseRepository;
    @Mock
    private RespondToPossessionDraftSavePage respondToPossessionDraftSavePage;
    @Mock
    private CounterClaimService counterClaimService;
    @Mock
    private PartyService partyService;
    @Mock
    private FeeService feeService;
    @Mock
    private PaymentService paymentService;
    @Mock
    private DocumentService documentService;
    @Mock
    private TaskDescriptionService taskDescriptionService;
    @Mock
    private CamundaService camundaService;
    @Mock
    private ObjectMapper objectMapper;
    @Mock
    private SelectedPartyRetriever selectedPartyRetriever;
    @Mock
    private PcsCaseEntity pcsCaseEntity;
    @Mock
    private UserInfo userInfo;

    @Mock
    private LegalRepForDefendantAccessValidator legalRepForDefendantAccessValidator;

    @Mock
    private PossessionClaimMerger possessionClaimMerger;

    @Mock
    private PossessionClaimDraftBuilder possessionClaimDraftBuilder;

    @Mock
    private DefendantOnlyDraftBuilder defendantOnlyDraftBuilder;

    @Mock
    private SubmitResponseFactory submitResponseFactory;
    @Mock
    private SchedulerClient schedulerClient;
    @Mock
    private CaseDetailsTabView caseDetailsTabView;
    @Mock
    private NoticeDetailsBuilder noticeDetailsBuilder;
    @Mock
    private TenancyLicenceView tenancyLicenceView;
    @Mock
    private NoticeOfPossessionView noticeOfPossessionView;
    @Mock
    private RentDetailsView rentDetailsView;

    @Mock
    private RentArrearsView rentArrearsView;
    @Mock
    private OrganisationService organisationService;
    @Mock
    private OrganisationRepository organisationRepository;
    @Mock
    private NotificationService notificationService;

    private StartEventHandler startEventHandler;
    private SubmitEventHandler submitEventHandler;

    @BeforeEach
    void setUp() {
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        lenient().when(caseDetailsTabView.buildCaseDetailsTab(
            any(PCSCase.class), any(PcsCaseEntity.class), anyBoolean()
        )).thenReturn(new CaseDetailsTab());

        // Create handlers with real dependencies
        ClaimantProvidedCaseFieldsHydrator hydrator =
            new ClaimantProvidedCaseFieldsHydrator(
            tenancyLicenceView, noticeOfPossessionView, rentDetailsView, rentArrearsView);

        startEventHandler = new StartEventHandler(
            securityContextService,
            List.of(new CitizenStartEventStrategy(pcsCaseService,
                                                  securityContextService,
                                                  accessValidator,
                                                  responseMapper,
                                                  draftCaseDataService,
                                                  possessionClaimMerger,
                                                  possessionClaimDraftBuilder,
                                                  defendantOnlyDraftBuilder,
                                                  defendantResponseRepository,
                                                  caseDetailsTabView,
                                                  hydrator),
                    new LegalRepStartEventStrategy(pcsCaseService,
                                                            legalRepForDefendantAccessValidator,
                                                   new LegalRepPartySelectionService(
                                                       selectedPartyRetriever,
                                                       defendantResponseRepository,
                                                       draftCaseDataService,
                                                       responseMapper,
                                                       possessionClaimMerger,
                                                       legalRepForDefendantAccessValidator,
                                                       pcsCaseService),
                                                   organisationService,
                                                   hydrator,
                                                   noticeDetailsBuilder)
            )
        );

        CounterClaimFeeCalculator feeCalculator = new CounterClaimFeeCalculator(feeService);
        RespondPossessionClaimSubmitService submitService = new RespondPossessionClaimSubmitService(
            claimResponseService,
            defendantResponseService,
            counterClaimService,
            feeCalculator,
            documentService,
            draftCaseDataService,
            schedulerClient,
            taskDescriptionService,
            camundaService,
            translationWAService,
            organisationService
        );

        lenient().when(defendantResponseService.saveDefendantResponse(anyLong(), any(), any(), any()))
            .thenReturn(DefendantResponseEntity.builder().languageUsed(LanguageUsed.ENGLISH).build());

        CounterClaimSubmitConfirmationService confirmationService = new CounterClaimSubmitConfirmationService(
            partyService,
            paymentService,
            objectMapper
        );

        submitEventHandler = new SubmitEventHandler(
            List.of(
                new CitizenSubmissionEventStrategy(
                    draftCaseDataService,
                    submitResponseFactory,
                    submitService,
                    confirmationService,
                    partyService,
                    securityContextService
                ),
                new LegalRepSubmissionEventStrategy(
                    draftCaseDataService,
                    selectedPartyRetriever,
                    submitResponseFactory,
                    partyService,
                    organisationRepository,
                    pcsCaseService,
                    submitService,
                    confirmationService,
                    securityContextService,
                    organisationService,
                    notificationService
                )
            ),
            securityContextService
        );

        setEventUnderTest(new RespondPossessionClaim(
            startEventHandler,
            submitEventHandler,
            respondToPossessionDraftSavePage
        ));

        // Mock existing draft with claimantProvided for save operations
        setupDefaultExistingDraft();
    }

    @Test
    void shouldBeConfiguredForEventStates() {
        assertConfiguredForStates(EventStates.respondPossessionClaim());
    }

    @Test
    void shouldBeConfiguredAsNeverShow() {
        assertConfiguredAsNeverShow();
    }

    private void setupDefaultExistingDraft() {
        PossessionClaimResponse defaultResponse = PossessionClaimResponse.builder()
            .defendantContactDetails(DefendantContactDetails.builder().build())
            .defendantResponses(DefendantResponses.builder().build())
            .build();

        PCSCase defaultExistingDraft = PCSCase.builder()
            .possessionClaimResponse(defaultResponse)
            .build();

        lenient().when(draftCaseDataService.getUnsubmittedCaseData(
                eq(TEST_CASE_REFERENCE), eq(EventId.respondPossessionClaim)))
            .thenReturn(Optional.of(defaultExistingDraft));
    }

    @Test
    void shouldPopulatePossessionClaimResponseWhenUserIsMatchingDefendant_ForCitizenUser() {
        String defendantUserId = UUID.randomUUID().toString();

        AddressUK expectedAddress = AddressUK.builder()
            .addressLine1("123 Test Street")
            .postTown("London")
            .postCode("SW1A 1AA")
            .build();

        AddressEntity addressEntity = AddressEntity.builder()
            .addressLine1("123 Test Street")
            .postTown("London")
            .postcode("SW1A 1AA")
            .build();

        PartyEntity matchingDefendant = PartyEntity.builder()
            .id(UUID.randomUUID())
            .idamId(defendantUserId)
            .firstName("John")
            .lastName("Doe")
            .address(addressEntity)
            .build();

        ClaimEntity claimEntity = ClaimEntity.builder()
            .build();

        ClaimPartyEntity claimPartyEntity = ClaimPartyEntity.builder()
            .party(matchingDefendant)
            .role(PartyRole.DEFENDANT)
            .build();
        claimEntity.getClaimParties().add(claimPartyEntity);

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .build();
        pcsCaseEntity.getClaims().add(claimEntity);
        pcsCaseEntity.getParties().add(matchingDefendant);

        PossessionClaimResponse mockResponse = PossessionClaimResponse.builder()
            .defendantContactDetails(DefendantContactDetails.builder()
                                         .party(Party.builder()
                                                    .firstName("John")
                                                    .lastName("Doe")
                                                    .address(expectedAddress)
                                                    .build())
                                         .build())
            .build();

        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.CITIZEN.getRole()));
        when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId))
            .thenReturn(matchingDefendant);
        when(responseMapper.mapFrom(any(PCSCase.class), eq(matchingDefendant))).thenReturn(mockResponse);
        when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, EventId.respondPossessionClaim))
            .thenReturn(false); // No draft exists yet - should seed
        doNothing().when(tenancyLicenceView).setCaseFields(any(PCSCase.class), any(PcsCaseEntity.class));
        doNothing().when(rentArrearsView).setCaseFields(any(PCSCase.class), any(PcsCaseEntity.class));
        when(caseDetailsTabView.buildCaseDetailsTab(any(PCSCase.class), any(PcsCaseEntity.class), any(Boolean.class)))
            .thenReturn(new CaseDetailsTab());

        PCSCase caseData = PCSCase.builder().build();

        PCSCase result = callStartHandler(caseData);

        assertThat(result.getPossessionClaimResponse()).isNotNull();
        DefendantContactDetails contactDetails = result.getPossessionClaimResponse().getDefendantContactDetails();
        assertThat(contactDetails.getParty()).isNotNull();
        assertThat(contactDetails.getParty().getFirstName()).isEqualTo("John");
        assertThat(contactDetails.getParty().getLastName()).isEqualTo("Doe");
        assertThat(contactDetails.getParty().getAddress()).isEqualTo(expectedAddress);

        verify(draftCaseDataService).hasUnsubmittedCaseData(TEST_CASE_REFERENCE, EventId.respondPossessionClaim);

        verify(draftCaseDataService).patchUnsubmittedEventData(
            eq(TEST_CASE_REFERENCE),
            any(PCSCase.class),
            eq(EventId.respondPossessionClaim)
        );
        verify(defendantOnlyDraftBuilder).createDefendantOnlyDraft(mockResponse);
        verify(defendantResponseRepository).existsByClaimPcsCaseCaseReferenceAndPartyIdamId(
            TEST_CASE_REFERENCE, defendantUserId);
    }

    @Test
    void shouldThrowCaseAccessExceptionWhenNoDefendantsFound_ForCitizenUser() {
        String defendantUserId = UUID.randomUUID().toString();
        ClaimEntity claimEntity = ClaimEntity.builder()
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .build();
        pcsCaseEntity.getClaims().add(claimEntity);

        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.CITIZEN.getRole()));
        when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId))
            .thenThrow(new CaseAccessException("No defendants associated with this case"));

        PCSCase caseData = PCSCase.builder().build();

        assertThatThrownBy(() -> callStartHandler(caseData))
            .isInstanceOf(CaseAccessException.class)
            .hasMessage("No defendants associated with this case");
    }

    @Test
    void shouldThrowCaseAccessExceptionWhenNoClaimExists_ForCitizenUser() {
        String defendantUserId = UUID.randomUUID().toString();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .claims(Collections.emptyList())
            .build();

        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.CITIZEN.getRole()));
        when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId))
            .thenThrow(new CaseAccessException("No claim found for this case"));

        PCSCase caseData = PCSCase.builder().build();

        assertThatThrownBy(() -> callStartHandler(caseData))
            .isInstanceOf(CaseAccessException.class)
            .hasMessage("No claim found for this case");
    }

    @Test
    void shouldThrowCaseAccessExceptionWhenUserIsNotDefendant_ForCitizenUser() {
        String defendantUserId = UUID.randomUUID().toString();
        String differentUserId = UUID.randomUUID().toString();

        PartyEntity matchingDefendant = PartyEntity.builder()
            .idamId(defendantUserId)
            .firstName("John")
            .lastName("Doe")
            .build();

        ClaimEntity claimEntity = ClaimEntity.builder()
            .build();

        ClaimPartyEntity claimPartyEntity = ClaimPartyEntity.builder()
            .party(matchingDefendant)
            .role(PartyRole.DEFENDANT)
            .build();
        claimEntity.getClaimParties().add(claimPartyEntity);

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .build();
        pcsCaseEntity.getClaims().add(claimEntity);
        pcsCaseEntity.getParties().add(matchingDefendant);

        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.CITIZEN.getRole()));
        when(securityContextService.getCurrentUserId()).thenReturn(differentUserId);
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, differentUserId))
            .thenThrow(new CaseAccessException("User is not linked as a defendant on this case"));

        PCSCase caseData = PCSCase.builder().build();

        assertThatThrownBy(() -> callStartHandler(caseData))
            .isInstanceOf(CaseAccessException.class)
            .hasMessage("User is not linked as a defendant on this case");
    }

    @Test
    void shouldNotSaveDraftWhenPossessionClaimResponseIsNull_ForCitizenUser() {
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.getCurrentUserId()).thenReturn(UUID.randomUUID().toString());
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.CITIZEN.getRole()));
        when(defendantResponseService.saveDefendantResponse(anyLong(), any(), any(), any()))
            .thenReturn(new DefendantResponseEntity());
        PartyEntity defendant = PartyEntity.builder()
            .id(UUID.randomUUID())
            .pcsCase(PcsCaseEntity.builder().claims(List.of(ClaimEntity.builder().build())).build())
            .build();
        when(partyService.getPartyEntityByIdamId(anyString(), eq(TEST_CASE_REFERENCE))).thenReturn(defendant);

        PCSCase caseData = PCSCase.builder()
            .possessionClaimResponse(null)
            .build();
        callSubmitHandler(caseData);

        verify(draftCaseDataService, never()).patchUnsubmittedEventData(
            eq(TEST_CASE_REFERENCE),
            any(),
            eq(EventId.respondPossessionClaim)
        );
    }


    @Test
    void shouldUsePropertyAddressWhenAddressSameAsPropertyIsYes_ForCitizenUser() {
        String defendantUserId = UUID.randomUUID().toString();

        AddressUK propertyAddress = AddressUK.builder()
            .addressLine1("456 Property Street")
            .postTown("Manchester")
            .postCode("M1 1AA")
            .build();

        PartyEntity matchingDefendant = PartyEntity.builder()
            .idamId(defendantUserId)
            .firstName("Jane")
            .lastName("Smith")
            .address(null)
            .addressSameAsProperty(VerticalYesNo.YES)
            .build();

        ClaimEntity claimEntity = ClaimEntity.builder()
            .build();

        ClaimPartyEntity claimPartyEntity = ClaimPartyEntity.builder()
            .party(matchingDefendant)
            .role(PartyRole.DEFENDANT)
            .build();
        claimEntity.getClaimParties().add(claimPartyEntity);

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .build();
        pcsCaseEntity.getClaims().add(claimEntity);
        pcsCaseEntity.getParties().add(matchingDefendant);

        PossessionClaimResponse mockResponse = PossessionClaimResponse.builder()
            .defendantContactDetails(DefendantContactDetails.builder()
                                         .party(Party.builder()
                                                    .firstName("Jane")
                                                    .lastName("Smith")
                                                    .address(propertyAddress)
                                                    .build())
                                         .build())
            .build();

        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.CITIZEN.getRole()));
        when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId))
            .thenReturn(matchingDefendant);
        when(responseMapper.mapFrom(any(PCSCase.class), eq(matchingDefendant))).thenReturn(mockResponse);
        when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, EventId.respondPossessionClaim))
            .thenReturn(false); // No draft exists yet - should seed
        doNothing().when(tenancyLicenceView).setCaseFields(any(PCSCase.class), any(PcsCaseEntity.class));
        doNothing().when(rentArrearsView).setCaseFields(any(PCSCase.class), any(PcsCaseEntity.class));
        when(caseDetailsTabView.buildCaseDetailsTab(any(PCSCase.class), any(PcsCaseEntity.class), any(Boolean.class)))
            .thenReturn(new CaseDetailsTab());

        PCSCase caseData = PCSCase.builder().build();

        PCSCase result = callStartHandler(caseData);

        assertThat(result.getPossessionClaimResponse()).isNotNull();
        DefendantContactDetails contactDetails = result.getPossessionClaimResponse().getDefendantContactDetails();
        assertThat(contactDetails.getParty()).isNotNull();
        assertThat(contactDetails.getParty().getFirstName()).isEqualTo("Jane");
        assertThat(contactDetails.getParty().getLastName()).isEqualTo("Smith");
        assertThat(contactDetails.getParty().getAddress()).isEqualTo(propertyAddress);
        verify(defendantOnlyDraftBuilder).createDefendantOnlyDraft(mockResponse);
        verify(draftCaseDataService).hasUnsubmittedCaseData(TEST_CASE_REFERENCE, EventId.respondPossessionClaim);
        verify(defendantOnlyDraftBuilder).createDefendantOnlyDraft(mockResponse);
    }

    @Test
    void shouldCreatePartyObjectEvenWhenDefendantHasNoData_ForCitizenUser() {
        String defendantUserId = UUID.randomUUID().toString();

        PartyEntity matchingDefendant = PartyEntity.builder()
            .idamId(defendantUserId)
            .firstName(null)
            .lastName(null)
            .address(null)
            .build();

        ClaimEntity claimEntity = ClaimEntity.builder()
            .build();

        ClaimPartyEntity claimPartyEntity = ClaimPartyEntity.builder()
            .party(matchingDefendant)
            .role(PartyRole.DEFENDANT)
            .build();
        claimEntity.getClaimParties().add(claimPartyEntity);

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .build();
        pcsCaseEntity.getClaims().add(claimEntity);
        pcsCaseEntity.getParties().add(matchingDefendant);

        AddressUK emptyAddress = AddressUK.builder()
            .addressLine1(null)
            .addressLine2(null)
            .addressLine3(null)
            .postTown(null)
            .county(null)
            .postCode(null)
            .country(null)
            .build();

        PossessionClaimResponse mockResponse = PossessionClaimResponse.builder()
            .defendantContactDetails(DefendantContactDetails.builder()
                                         .party(Party.builder().address(emptyAddress).build())
                                         .build())
            .build();

        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.CITIZEN.getRole()));
        when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId))
            .thenReturn(matchingDefendant);
        when(responseMapper.mapFrom(any(PCSCase.class), eq(matchingDefendant))).thenReturn(mockResponse);
        when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, EventId.respondPossessionClaim))
            .thenReturn(false); // No draft exists yet - should seed
        doNothing().when(tenancyLicenceView).setCaseFields(any(PCSCase.class), any(PcsCaseEntity.class));
        doNothing().when(rentArrearsView).setCaseFields(any(PCSCase.class), any(PcsCaseEntity.class));
        when(caseDetailsTabView.buildCaseDetailsTab(any(PCSCase.class), any(PcsCaseEntity.class), any(Boolean.class)))
            .thenReturn(new CaseDetailsTab());

        PCSCase caseData = PCSCase.builder().build();

        PCSCase result = callStartHandler(caseData);

        // Party object should be created even when defendant has no data (firstName/lastName are null)
        // This is important for CCD event token validation
        assertThat(result.getPossessionClaimResponse()).isNotNull();
        DefendantContactDetails contactDetails = result.getPossessionClaimResponse().getDefendantContactDetails();
        assertThat(contactDetails.getParty()).isNotNull();
        assertThat(contactDetails.getParty().getFirstName()).isNull();
        assertThat(contactDetails.getParty().getLastName()).isNull();
        assertThat(contactDetails.getParty().getAddress()).isEqualTo(emptyAddress);

        verify(draftCaseDataService).hasUnsubmittedCaseData(TEST_CASE_REFERENCE, EventId.respondPossessionClaim);

        verify(draftCaseDataService).patchUnsubmittedEventData(
            eq(TEST_CASE_REFERENCE),
            any(PCSCase.class),
            eq(EventId.respondPossessionClaim)
        );
        verify(defendantOnlyDraftBuilder).createDefendantOnlyDraft(mockResponse);

    }

    @Test
    void shouldNotOverwriteDraftWhenDraftAlreadyExists_ForCitizenUser() {
        String defendantUserId = UUID.randomUUID().toString();
        UUID defendantId = UUID.randomUUID();

        AddressEntity addressEntity = AddressEntity.builder()
            .addressLine1("123 Test Street")
            .postTown("London")
            .postcode("SW1A 1AA")
            .build();

        PartyEntity matchingDefendant = PartyEntity.builder()
            .idamId(defendantUserId)
            .id(defendantId)
            .firstName("John")
            .lastName("Doe")
            .address(addressEntity)
            .build();

        ClaimEntity claimEntity = ClaimEntity.builder()
            .build();

        ClaimPartyEntity claimPartyEntity = ClaimPartyEntity.builder()
            .party(matchingDefendant)
            .role(PartyRole.DEFENDANT)
            .build();
        claimEntity.getClaimParties().add(claimPartyEntity);

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .build();
        pcsCaseEntity.getClaims().add(claimEntity);
        pcsCaseEntity.getParties().add(matchingDefendant);

        // Mock draft data that user has already saved
        Party draftParty = Party.builder()
            .firstName("SavedFirstName")
            .lastName("SavedLastName")
            .emailAddress("saved@example.com")
            .build();

        PossessionClaimResponse draftResponse = PossessionClaimResponse.builder()
            .defendantContactDetails(DefendantContactDetails.builder()
                                         .party(draftParty)
                                         .build())
            .build();

        PCSCase draftData = PCSCase.builder()
            .possessionClaimResponse(draftResponse)
            .build();

        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.CITIZEN.getRole()));
        lenient().when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, EventId.respondPossessionClaim))
            .thenReturn(true); // Draft already exists - should NOT seed
        when(draftCaseDataService.getUnsubmittedCaseData(TEST_CASE_REFERENCE, EventId.respondPossessionClaim))
            .thenReturn(Optional.of(draftData)); // Return saved draft data
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId)).thenReturn(matchingDefendant);
        when(responseMapper.buildPartyFromEntity(eq(matchingDefendant), any(PCSCase.class)))
            .thenReturn(Party.builder().build());

        PCSCase caseData = PCSCase.builder().build();
        when(possessionClaimMerger.mergeLatestCaseData(caseData, draftResponse, defendantId)).thenReturn(draftResponse);
        when(possessionClaimDraftBuilder.buildCaseWithDraft(eq(caseData), any(PossessionClaimResponse.class)))
            .thenReturn(PCSCase.builder()
                            .possessionClaimResponse(draftResponse)
                            .build());
        doNothing().when(tenancyLicenceView).setCaseFields(any(PCSCase.class), any(PcsCaseEntity.class));
        doNothing().when(rentArrearsView).setCaseFields(any(PCSCase.class), any(PcsCaseEntity.class));
        when(caseDetailsTabView.buildCaseDetailsTab(any(PCSCase.class), any(PcsCaseEntity.class), any(Boolean.class)))
            .thenReturn(new CaseDetailsTab());

        callStartHandler(caseData);

        verify(possessionClaimDraftBuilder).buildCaseWithDraft(eq(caseData), any(PossessionClaimResponse.class));
        verify(draftCaseDataService).hasUnsubmittedCaseData(TEST_CASE_REFERENCE, EventId.respondPossessionClaim);
        verify(draftCaseDataService).getUnsubmittedCaseData(TEST_CASE_REFERENCE, EventId.respondPossessionClaim);

        // Should NOT call patchUnsubmittedEventData when draft already exists
        verify(draftCaseDataService, never()).patchUnsubmittedEventData(
            eq(TEST_CASE_REFERENCE),
            any(PCSCase.class),
            eq(EventId.respondPossessionClaim)
        );
    }

    @Test
    void shouldReturnErrorWhenPossessionClaimResponseIsNull_ForCitizenUser() {
        PossessionClaimResponse possessionClaimResponse = PossessionClaimResponse.builder()
            .defendantResponses(null)
            .build();
        PCSCase caseData = PCSCase.builder()
            .possessionClaimResponse(possessionClaimResponse)
            .build();

        when(securityContextService.getCurrentUserId()).thenReturn(UUID.randomUUID().toString());
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.CITIZEN.getRole()));
        when(draftCaseDataService.getUnsubmittedCaseData(TEST_CASE_REFERENCE, EventId.respondPossessionClaim))
            .thenReturn(Optional.of(caseData));
        SubmitResponse<State> submitResponse = SubmitResponse.<State>builder()
            .errors(List.of("Invalid submission: missing response data"))
            .build();

        when(submitResponseFactory.validate(possessionClaimResponse, TEST_CASE_REFERENCE))
            .thenReturn(Optional.of(submitResponse));

        var response = callSubmitHandler(caseData);

        assertThat(response.getErrors()).isNotNull();
        assertThat(response.getErrors()).hasSize(1);
        assertThat(response.getErrors().getFirst()).isEqualTo("Invalid submission: missing response data");

        verify(draftCaseDataService).getUnsubmittedCaseData(TEST_CASE_REFERENCE, EventId.respondPossessionClaim);

        verify(draftCaseDataService, never()).patchUnsubmittedEventData(
            eq(TEST_CASE_REFERENCE),
            any(),
            eq(EventId.respondPossessionClaim)
        );
    }

    @Test
    void shouldReturnErrorWhenDefendantResponseIsNull_ForCitizenUser() {
        PossessionClaimResponse possessionClaimResponse = PossessionClaimResponse.builder()
            .defendantResponses(null)
            .build();
        PCSCase caseData = PCSCase.builder()
            .possessionClaimResponse(possessionClaimResponse)
            .build();

        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.getCurrentUserId()).thenReturn(UUID.randomUUID().toString());
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.CITIZEN.getRole()));
        when(draftCaseDataService.getUnsubmittedCaseData(TEST_CASE_REFERENCE, EventId.respondPossessionClaim))
            .thenReturn(Optional.of(caseData));
        SubmitResponse<State> submitResponse = SubmitResponse.<State>builder()
            .errors(List.of("Invalid submission: missing defendant response data"))
            .build();

        when(submitResponseFactory.validate(possessionClaimResponse, TEST_CASE_REFERENCE))
            .thenReturn(Optional.of(submitResponse));

        var response = callSubmitHandler(caseData);

        assertThat(response.getErrors()).isNotNull();
        assertThat(response.getErrors()).hasSize(1);
        assertThat(response.getErrors().getFirst())
            .isEqualTo("Invalid submission: missing defendant response data");

        verify(draftCaseDataService).getUnsubmittedCaseData(TEST_CASE_REFERENCE, EventId.respondPossessionClaim);

        verify(draftCaseDataService, never()).patchUnsubmittedEventData(
            eq(TEST_CASE_REFERENCE),
            any(),
            eq(EventId.respondPossessionClaim)
        );
    }

    @Test
    void shouldReturnRepresentedPartiesOnlyWhenNoPartyContextProvided_ForLegalRepresentativeUser() {
        // given
        UUID representedPartyId = UUID.randomUUID();
        UUID differentPartyId = UUID.randomUUID();

        PCSCase caseData = PCSCase.builder().build();
        PcsCaseEntity caseEntity = PcsCaseEntity.builder().build();
        PartyEntity representedParty = PartyEntity.builder()
            .id(representedPartyId)
            .firstName("Sam")
            .lastName("Defendant")
            .build();

        PartyEntity representedParty2 = PartyEntity.builder()
            .id(differentPartyId)
            .build();

        String orgId = "org";
        String legalRepOrgId = UUID.randomUUID().toString();

        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(orgId);
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(caseEntity);
        when(legalRepForDefendantAccessValidator.validateAndGetDefendants(caseEntity, orgId))
            .thenReturn(List.of(representedParty, representedParty2));
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.DEFENDANT_SOLICITOR.getRole()));

        // when
        PCSCase result = callStartHandler(caseData);

        // then
        assertThat(result.getPossessionClaimResponse()).isNull();
        assertThat(result.getParties()).hasSize(2);
        Party returnedParty = result.getParties().getFirst().getValue();
        assertThat(result.getParties().getFirst().getId()).isEqualTo(representedPartyId.toString());
        assertThat(returnedParty.getFirstName()).isEqualTo("Sam");
        assertThat(returnedParty.getLastName()).isEqualTo("Defendant");
        verify(draftCaseDataService, never()).hasUnsubmittedCaseData(TEST_CASE_REFERENCE, respondPossessionClaim,
                                                                     representedPartyId, legalRepOrgId);
    }

    @Test
    void shouldInitializeDraftForSelectedRepresentedPartyWhenNoDraftExists_ForLegalRepresentativeUser() {
        // given
        UUID representedPartyId = UUID.randomUUID();

        PCSCase caseData = PCSCase.builder().build();
        PossessionClaimResponse response = PossessionClaimResponse.builder().build();
        PartyEntity representedParty = PartyEntity.builder().id(representedPartyId).build();
        PcsCaseEntity caseEntity = PcsCaseEntity.builder().build();
        String orgId = "org";
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(orgId);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.DEFENDANT_SOLICITOR.getRole()));
        when(selectedPartyRetriever.getSelectedPartyId(caseData)).thenReturn(Optional.of(representedPartyId));
        when(responseMapper.mapFrom(caseData, representedParty)).thenReturn(response);
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(caseEntity);
        when(legalRepForDefendantAccessValidator.validateAndGetDefendants(caseEntity, orgId))
            .thenReturn(List.of(representedParty, PartyEntity.builder().id(UUID.randomUUID()).build()));
        when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, respondPossessionClaim,
                                                         representedPartyId, orgId))
            .thenReturn(false);

        // when
        PCSCase result = callStartHandler(caseData);

        // then
        assertThat(result.getPossessionClaimResponse()).isEqualTo(response);
        verify(draftCaseDataService).patchUnsubmittedEventData(
            eq(TEST_CASE_REFERENCE), any(PCSCase.class), eq(respondPossessionClaim), eq(representedPartyId),
            eq(orgId)
        );
    }

    @Test
    void shouldLoadDraftForSelectedRepresentedPartyWhenDraftExists_ForLegalRepresentativeUser() {
        // given
        UUID representedPartyId = UUID.randomUUID();
        UUID differentPartyId = UUID.randomUUID();

        Party party = Party.builder()
            .build();
        Party party2 = Party.builder()
            .build();

        List<ListValue<Party>> defendantList = new ArrayList<>();
        defendantList.add(ListValue.<Party>builder().value(party).id(differentPartyId.toString()).build());
        defendantList.add(ListValue.<Party>builder().value(party2).id(representedPartyId.toString()).build());

        PCSCase caseData = PCSCase.builder()
            .allDefendants(defendantList)
            .build();
        PartyEntity representedParty = PartyEntity.builder().id(representedPartyId).build();
        PartyEntity representedParty2 = PartyEntity.builder().id(differentPartyId).build();
        PcsCaseEntity caseEntity = PcsCaseEntity.builder().build();
        PossessionClaimResponse savedResponse = PossessionClaimResponse.builder().build();
        PCSCase savedDraft = PCSCase.builder()
            .possessionClaimResponse(savedResponse)
            .hasUnsubmittedCaseData(YesOrNo.YES)
            .build();
        String orgId = "org";
        String legalRepOrgId = UUID.randomUUID().toString();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.DEFENDANT_SOLICITOR.getRole()));
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(orgId);
        when(selectedPartyRetriever.getSelectedPartyId(caseData)).thenReturn(Optional.of(representedPartyId));
        when(draftCaseDataService.getUnsubmittedCaseData(TEST_CASE_REFERENCE, respondPossessionClaim,
                                                         representedPartyId, orgId))
            .thenReturn(Optional.of(savedDraft));
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(caseEntity);
        when(legalRepForDefendantAccessValidator.validateAndGetDefendants(caseEntity, orgId))
            .thenReturn(List.of(representedParty, representedParty2));
        when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, respondPossessionClaim,
                                                         representedPartyId, orgId))
            .thenReturn(true);
        when(draftCaseDataService.getUnsubmittedCaseData(TEST_CASE_REFERENCE, respondPossessionClaim,
                                                         representedPartyId, orgId))
            .thenReturn(Optional.of(savedDraft));
        when(responseMapper.buildPartyFromEntity(representedParty, caseData))
            .thenReturn(uk.gov.hmcts.reform.pcs.ccd.domain.Party.builder().build());
        when(possessionClaimMerger.mergeLatestCaseData(caseData, savedResponse, representedPartyId))
            .thenReturn(savedResponse);

        // when
        PCSCase result = callStartHandler(caseData);

        // then
        assertThat(result.getHasUnsubmittedCaseData()).isEqualTo(YesOrNo.YES);
        verify(draftCaseDataService, never()).patchUnsubmittedEventData(
            eq(TEST_CASE_REFERENCE), any(PCSCase.class), eq(respondPossessionClaim), eq(representedPartyId),
            eq(legalRepOrgId)
        );
    }

    @Test
    void shouldRejectPartyOutsideRepresentedDefendants_ForLegalRepresentativeUser() {
        // given
        UUID representedPartyId = UUID.randomUUID();
        UUID differentPartyId = UUID.randomUUID();
        UUID thirdPartyId = UUID.randomUUID();

        PcsCaseEntity caseEntity = PcsCaseEntity.builder().build();
        PartyEntity representedParty = PartyEntity.builder().id(representedPartyId).build();
        PartyEntity representedParty2 = PartyEntity.builder().id(thirdPartyId).build();
        String orgId = "org";
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.DEFENDANT_SOLICITOR.getRole()));
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(orgId);
        PCSCase caseData = PCSCase.builder()
            .build();
        when(selectedPartyRetriever.getSelectedPartyId(caseData)).thenReturn(Optional.of(differentPartyId));
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(caseEntity);
        when(legalRepForDefendantAccessValidator.validateAndGetDefendants(caseEntity, orgId))
            .thenReturn(List.of(representedParty, representedParty2));

        // when / then
        assertThatThrownBy(() -> callStartHandler(caseData))
            .isInstanceOf(CaseAccessException.class)
            .hasMessage("User is not linked as a defendant on this case");
    }

    @Test
    void shouldInitializeDraftForSingleRepresentedPartyWhenNoDraftExists_ForLegalRepresentativeUser() {
        // given
        UUID representedPartyId = UUID.randomUUID();

        PCSCase caseData = PCSCase.builder().build();
        PossessionClaimResponse response = PossessionClaimResponse.builder().build();
        PartyEntity representedParty = PartyEntity.builder().id(representedPartyId).build();
        PcsCaseEntity caseEntity = PcsCaseEntity.builder().build();
        String orgId = "org";
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.DEFENDANT_SOLICITOR.getRole()));
        when(responseMapper.mapFrom(caseData, representedParty)).thenReturn(response);
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(orgId);
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(caseEntity);
        when(legalRepForDefendantAccessValidator.validateAndGetDefendants(caseEntity, orgId))
            .thenReturn(List.of(representedParty));
        when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, respondPossessionClaim,
                                                         representedPartyId, orgId))
            .thenReturn(false);

        // when
        PCSCase result = callStartHandler(caseData);

        // then
        assertThat(result.getPossessionClaimResponse()).isEqualTo(response);
        verify(draftCaseDataService).patchUnsubmittedEventData(
            eq(TEST_CASE_REFERENCE), any(PCSCase.class), eq(respondPossessionClaim), eq(representedPartyId),
            eq(orgId)
        );
        verify(selectedPartyRetriever, times(1)).getRequiredPartyId();
    }

    @Test
    void shouldSubmitLegalRepresentativeDraftForSelectedParty_ForLegalRepresentativeUser() {
        // given
        String legalRepUserId = UUID.randomUUID().toString();
        UUID representedPartyId = UUID.randomUUID();
        PartyEntity representedParty = PartyEntity.builder().id(representedPartyId).build();
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(ClaimEntity.builder().build()));

        UploadedDocument uploadedDocument = UploadedDocument.builder()
            .document(Document.builder().filename("evidence.pdf").build())
            .build();
        List<ListValue<UploadedDocument>> counterClaimDocuments = List.of(
            ListValue.<UploadedDocument>builder().id("doc-1").value(uploadedDocument).build()
        );

        when(securityContextService.getCurrentUserId()).thenReturn(legalRepUserId);
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.DEFENDANT_SOLICITOR.getRole()));
        DefendantResponses responses = DefendantResponses.builder()
            .tenancyTypeConfirmation(YesNoNotSure.YES)
            .counterClaim(CounterClaim.builder()
                .claimType(CounterClaimType.SOMETHING_ELSE)
                .counterClaimFor("For")
                .needHelpWithFees(VerticalYesNo.NO)
                .counterClaimReasons("reasons")
                .otherOrderRequestFacts("Other facts")
                .otherOrderRequestDetails("Other details")
                .hwfReferenceNumber("1234567890")
                .build()
            )
            .counterClaimDocuments(counterClaimDocuments)
            .build();
        when(organisationRepository.findByPartyLinkedToOrganisationAndCaseAndActive(representedPartyId,
                                                                                    TEST_CASE_REFERENCE))
            .thenReturn(
                Optional.of(new OrganisationEntity())
            );

        PossessionClaimResponse possessionClaimResponse = PossessionClaimResponse.builder()
            .defendantResponses(responses)
            .build();

        PCSCase caseData = PCSCase.builder()
            .possessionClaimResponse(possessionClaimResponse)
            .build();
        String orgId = "org";
        UUID counterClaimId = UUID.randomUUID();
        CounterClaimEntity counterClaimEntity = CounterClaimEntity.builder()
            .id(counterClaimId)
            .party(representedParty)
            .pcsCase(pcsCaseEntity)
            .build();

        when(selectedPartyRetriever.getCurrentRepresentedPartyId(caseData))
            .thenReturn(Optional.of(representedPartyId));
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(orgId);
        when(draftCaseDataService.getUnsubmittedCaseData(TEST_CASE_REFERENCE, respondPossessionClaim,
                                                         representedPartyId, orgId))
            .thenReturn(Optional.of(caseData));
        when(partyService.getPartyEntityById(representedPartyId, TEST_CASE_REFERENCE)).thenReturn(representedParty);

        when(counterClaimService.saveCounterClaim(TEST_CASE_REFERENCE, responses.getCounterClaim(), representedParty))
            .thenReturn(Optional.of(counterClaimEntity));
        when(defendantResponseService.saveDefendantResponse(anyLong(), any(), any(), any()))
            .thenReturn(DefendantResponseEntity.builder().status(DefendantResponseStatus.SUBMITTED).build());
        when(taskDescriptionService.createReviewResponseAndCounterClaimDescription(
            eq(TEST_CASE_REFERENCE),
            eq(counterClaimEntity),
            nullable(FeeDetails.class))
        ).thenReturn("task description");

        // when
        callSubmitHandler(caseData);

        // then
        verify(claimResponseService).saveDraftDataForParty(
            possessionClaimResponse, representedParty, 1234L, JourneyType.LEGAL_REPRESENTATIVE);
        verify(defendantResponseService).saveDefendantResponse(
            TEST_CASE_REFERENCE, possessionClaimResponse, representedParty, JourneyType.LEGAL_REPRESENTATIVE);
        verify(draftCaseDataService).deleteUnsubmittedCaseData(TEST_CASE_REFERENCE, respondPossessionClaim,
                                                               representedPartyId, orgId);
        verify(draftCaseDataService, never()).getUnsubmittedCaseData(TEST_CASE_REFERENCE, respondPossessionClaim);
        verify(schedulerClient).scheduleIfNotExists(any());

        // counterclaim
        verify(counterClaimService).saveCounterClaim(
            TEST_CASE_REFERENCE, responses.getCounterClaim(), representedParty);
        verify(documentService, times(1)).createCounterClaimUploadedDocuments(
            counterClaimDocuments,
            counterClaimEntity,
            counterClaimEntity.getPcsCase(),
            counterClaimEntity.getParty()
        );

        verify(camundaService).createTask(
            TEST_CASE_REFERENCE,
            TaskType.REVIEW_DEFENDANT_RESPONSE_AND_COUNTERCLAIM,
            "task description",
            Map.of("counterClaimId", counterClaimId)
        );
    }

    @Test
    void shouldThrowExceptionForNoSelectedParty_ForLegalRepresentativeUser() {
        // given
        String legalRepUserId = UUID.randomUUID().toString();
        PCSCase caseData = PCSCase.builder()
            .possessionClaimResponse(null)
            .build();

        when(securityContextService.getCurrentUserId()).thenReturn(legalRepUserId);
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.DEFENDANT_SOLICITOR.getRole()));
        when(selectedPartyRetriever.getCurrentRepresentedPartyId(caseData)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> callSubmitHandler(caseData))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("No selected responding party id for respond to claim");
    }
}
