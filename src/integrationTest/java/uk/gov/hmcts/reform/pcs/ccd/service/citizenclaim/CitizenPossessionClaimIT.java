package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractMandatoryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractGroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsReasonsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DocumentServiceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WelshCompliance;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.ScheduledExecution;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.serializer.JacksonSerializer;
import jakarta.persistence.EntityManager;
import com.google.common.collect.ImmutableSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.ConfigBuilderImpl;
import uk.gov.hmcts.ccd.sdk.ResolvedCCDConfig;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.callback.MidEvent;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.payments.response.PaymentServiceResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPeriodEntry;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWhoIsClaiming;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.CitizenCreatePossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.utils.ClaimantOrgNameListCreator;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterType;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.PackRecipientResolver;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.ResolvedRecipient;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormPayloadBuilder;
import uk.gov.hmcts.reform.pcs.document.model.claimform.ClaimFormGround;
import uk.gov.hmcts.reform.pcs.document.model.claimform.ClaimFormPayload;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.repository.citizenclaim.CitizenClaimSubmissionRepository;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseListView;
import uk.gov.hmcts.reform.pcs.ccd.view.PartiesView;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.ClaimantInformationTabDetailsBuilder;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.exception.DraftVersionConflictException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeService;
import uk.gov.hmcts.reform.pcs.feesandpay.service.PaymentService;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.location.model.CourtVenue;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;
import uk.gov.hmcts.reform.pcs.notify.model.SendEmailTaskData;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationPersonalisationFactory;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@PcsCcdEventTest
@Transactional
@DisplayName("Citizen private landlord claim: create, draft, submit")
class CitizenPossessionClaimIT extends AbstractPostgresContainerIT {

    private static final String USER_ID = UUID.randomUUID().toString();
    private static final String LONGEST_EMAIL = "x".repeat(244) + "@test.test";
    private static final String COMPLETE_CLAIM_JSON = "/citizenclaim/complete-citizen-possession-claim.json";
    private static final AddressUK PROPERTY_ADDRESS = AddressUK.builder()
        .addressLine1("1 Test Street").postTown("London").postCode("SW1A 1AA").build();
    private static final AddressUK ENGLISH_PROPERTY = address("BD10 0JB");

    @Autowired
    private CitizenPossessionClaimCaseService caseService;
    @Autowired
    private PcsCaseService pcsCaseService;
    @Autowired
    private CitizenPossessionClaimSubmitService submitService;
    @Autowired
    private CitizenPossessionClaimApplicableAnswers applicableAnswers;
    @Autowired
    private CitizenPossessionClaimValidator validator;
    @Autowired
    private ClaimFormPayloadBuilder claimFormPayloadBuilder;
    @Autowired
    private PcsCaseRepository pcsCaseRepository;
    @Autowired
    private DraftCaseDataService draftCaseDataService;
    @Autowired
    private CitizenClaimSubmissionRepository submissionRepository;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PartiesView partiesView;
    @Autowired
    private CaseListView caseListView;
    @Autowired
    private ClaimantInformationTabDetailsBuilder claimantInformationTabDetailsBuilder;
    @Autowired
    private ClaimantOrgNameListCreator claimantOrgNameListCreator;
    @Autowired
    private PackRecipientResolver packRecipientResolver;
    @Autowired
    @Qualifier("draftCaseDataObjectMapper")
    private ObjectMapper draftObjectMapper;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private SchedulerClient schedulerClient;

    @Autowired
    private SecurityContextService securityContextService;
    @Autowired
    private FeeService feeService;
    @Autowired
    private PaymentService paymentService;
    @Autowired
    private LocationReferenceService locationReferenceService;
    @Autowired
    private FeatureToggleService featureToggleService;
    @Autowired
    private CitizenMakePossessionClaim citizenMakePossessionClaim;
    @Autowired
    private CitizenCreatePossessionClaim citizenCreatePossessionClaim;

    @BeforeEach
    void setUp() {
        UserInfo citizen = UserInfo.builder().uid(USER_ID).roles(List.of("citizen")).build();
        doReturn(citizen).when(securityContextService).getCurrentUserDetails();
        doReturn(USER_ID).when(securityContextService).getCurrentUserId();
        doAnswer(invocation -> invocation.getArgument(0)).when(securityContextService).toUserId(anyString());
        doReturn(FeeDetails.builder().code("FEE0412").version(1).feeAmount(new BigDecimal("404.00")).build())
            .when(feeService).getFee(FeeType.CASE_ISSUE_FEE);
        PaymentServiceResponse serviceRequest = new PaymentServiceResponse();
        serviceRequest.setServiceRequestReference("2026-1762441234567");
        doReturn(serviceRequest).when(paymentService).createServiceRequest(any());
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM);
    }

    @Test
    @DisplayName("An unversioned draft save echoes the version it stored, and a submit echoing it is accepted")
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldAcceptASubmitEchoingTheVersionAnUnversionedSaveReturned() {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        caseService.createCase(caseReference, PROPERTY_ADDRESS, CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD).build(), LegislativeCountry.ENGLAND, null);
        Event<PCSCase, UserRole, State> event = configuredEvent();

        CitizenPossessionClaim answers = completeClaimOrThrow();
        answers.setDraftVersion(null);
        CaseDetails<PCSCase, State> details = CaseDetails.<PCSCase, State>builder()
            .id(caseReference)
            .data(PCSCase.builder().citizenPossessionClaim(answers).build())
            .build();
        MidEvent midEvent = event.getFields().getPagesToMidEvent().values().iterator().next();
        AboutToStartOrSubmitResponse<PCSCase, State> saved =
            (AboutToStartOrSubmitResponse<PCSCase, State>) midEvent.handle(details, null);
        assertThat(saved.getErrors()).isNullOrEmpty();
        Long echoedVersion = saved.getData().getCitizenPossessionClaim().getDraftVersion();
        assertThat(echoedVersion)
            .isEqualTo(caseService.loadDraft(caseReference).orElseThrow().getDraftVersion());

        PCSCase reviewed = PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaim.builder().draftVersion(echoedVersion).build())
            .build();
        SubmitResponse<State> submitted = event.getSubmitHandler()
            .submit(new EventPayload<>(caseReference, reviewed, null));

        assertThat(submitted.getErrors()).isNullOrEmpty();
        assertThat(submitted.getState()).isEqualTo(State.PENDING_CASE_ISSUED);
    }

    @Test
    @DisplayName("A submit with a Help with Fees reference makes no service request, keeps it and issues the claim")
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldIssueAClaimWhoseFeeIsCoveredByHelpWithFeesWithoutAServiceRequest() throws Exception {
        long caseReference = newDraftCase();
        Event<PCSCase, UserRole, State> event = configuredEvent();
        CitizenPossessionClaim answers = completeClaim();
        answers.setDraftVersion(startedVersion(caseReference));
        answers.setHelpWithFees(CitizenClaimHelpWithFees.builder()
                                    .needHwf(VerticalYesNo.YES)
                                    .appliedForHwf(VerticalYesNo.YES)
                                    .hwfReference("HWF-A1B-23C")
                                    .build());
        MidEvent midEvent = event.getFields().getPagesToMidEvent().values().iterator().next();
        AboutToStartOrSubmitResponse<PCSCase, State> saved =
            (AboutToStartOrSubmitResponse<PCSCase, State>) midEvent.handle(
                draftSaveDetails(caseReference, answers), null);
        assertThat(saved.getErrors()).isNullOrEmpty();
        PCSCase reviewed = PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaim.builder()
                                        .draftVersion(saved.getData().getCitizenPossessionClaim().getDraftVersion())
                                        .build())
            .build();

        SubmitResponse<State> submitted = event.getSubmitHandler()
            .submit(new EventPayload<>(caseReference, reviewed, null));
        entityManager.flush();
        entityManager.clear();

        assertThat(submitted.getErrors()).isNullOrEmpty();
        assertThat(submitted.getState()).isEqualTo(State.CASE_ISSUED);
        JsonNode body = objectMapper.readTree(submitted.getConfirmationBody());
        assertThat(body.get("paymentRequired").asBoolean()).isFalse();
        assertThat(body.hasNonNull("serviceRequestReference")).isFalse();
        verify(paymentService, never()).createServiceRequest(any());
        verifyNoInteractions(feeService);

        PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
        ClaimEntity claim = pcsCase.getClaims().getFirst();
        assertThat(claim.getClaimIssuedDate()).isNotNull();
        assertThat(claim.getFeePayments()).singleElement().satisfies(payment -> {
            assertThat(payment.getServiceRequestReference()).isNull();
            assertThat(payment.getHelpWithFees().getHwfReference()).isEqualTo("HWF-A1B-23C");
        });
        assertThat(jdbcTemplate.queryForList(
            "select hwf_reference from help_with_fees where id in (select hwf_id from fee_payment "
                + "where possession_claim_id = ?)", String.class, claim.getId()))
            .containsExactly("HWF-A1B-23C");
        assertThat(submissionRepository.findByClaimId(claim.getId())).hasValueSatisfying(
            row -> assertThat(row.getSubmittedClaim()).contains("HWF-A1B-23C"));
    }

    @Test
    @DisplayName("The Help with Fees answers given before the claim existed are in its first draft")
    void shouldKeepTheHelpWithFeesAnswersGivenBeforeTheClaimInItsFirstDraft() {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        CitizenClaimHelpWithFees helpWithFees = CitizenClaimHelpWithFees.builder()
            .needHwf(VerticalYesNo.YES)
            .appliedForHwf(VerticalYesNo.YES)
            .hwfReference("HWF-A1B-23C")
            .build();

        caseService.createCase(caseReference, PROPERTY_ADDRESS, CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD).build(), LegislativeCountry.ENGLAND, helpWithFees);

        assertThat(caseService.loadOrInitialiseDraft(pcsCaseService.loadCase(caseReference)).getHelpWithFees())
            .isEqualTo(helpWithFees);
    }

    @Test
    @DisplayName("A submit with a Help with Fees reference not in the Help with Fees format is refused")
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldRefuseASubmitWithAHelpWithFeesReferenceNotInTheHelpWithFeesFormat() {
        long caseReference = newDraftCase();
        Event<PCSCase, UserRole, State> event = configuredEvent();
        CitizenPossessionClaim answers = completeClaimOrThrow();
        answers.setDraftVersion(startedVersion(caseReference));
        answers.setHelpWithFees(CitizenClaimHelpWithFees.builder()
                                    .needHwf(VerticalYesNo.YES)
                                    .appliedForHwf(VerticalYesNo.YES)
                                    .hwfReference("12345")
                                    .build());
        MidEvent midEvent = event.getFields().getPagesToMidEvent().values().iterator().next();
        AboutToStartOrSubmitResponse<PCSCase, State> saved =
            (AboutToStartOrSubmitResponse<PCSCase, State>) midEvent.handle(
                draftSaveDetails(caseReference, answers), null);
        assertThat(saved.getErrors()).isNullOrEmpty();
        PCSCase reviewed = PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaim.builder()
                                        .draftVersion(saved.getData().getCitizenPossessionClaim().getDraftVersion())
                                        .build())
            .build();

        SubmitResponse<State> submitted = event.getSubmitHandler()
            .submit(new EventPayload<>(caseReference, reviewed, null));

        assertThat(submitted.getErrors()).containsExactly("INVALID_FORMAT:helpWithFees.hwfReference");
        verify(paymentService, never()).createServiceRequest(any());
    }

    @Test
    @DisplayName("Confirmed sections survive a draft save and reload, and an emptied set saves as empty")
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldRoundTripConfirmedSectionsThroughTheDraftSave() {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        caseService.createCase(caseReference, PROPERTY_ADDRESS, CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD).build(), LegislativeCountry.ENGLAND, null);
        MidEvent midEvent = configuredEvent().getFields().getPagesToMidEvent().values().iterator().next();

        CitizenPossessionClaim started = caseService.loadOrInitialiseDraft(pcsCaseService.loadCase(caseReference));
        CitizenPossessionClaim confirmed = completeClaimOrThrow();
        confirmed.setDraftVersion(started.getDraftVersion());
        confirmed.setConfirmedSections(Set.of(CitizenClaimSection.CLAIMANT, CitizenClaimSection.TENANCY));
        AboutToStartOrSubmitResponse<PCSCase, State> saved = (AboutToStartOrSubmitResponse<PCSCase, State>)
            midEvent.handle(draftSaveDetails(caseReference, confirmed), null);

        assertThat(saved.getErrors()).isNullOrEmpty();
        assertThat(saved.getData().getCitizenPossessionClaim().getConfirmedSections())
            .containsExactlyInAnyOrder(CitizenClaimSection.CLAIMANT, CitizenClaimSection.TENANCY);
        CitizenPossessionClaim reloaded = caseService.loadOrInitialiseDraft(pcsCaseService.loadCase(caseReference));
        assertThat(reloaded.getConfirmedSections())
            .containsExactlyInAnyOrder(CitizenClaimSection.CLAIMANT, CitizenClaimSection.TENANCY);
        assertThat(draftJson(caseReference).at("/citizenPossessionClaim/confirmedSections"))
            .extracting(JsonNode::asText)
            .containsExactlyInAnyOrder("claimant-cya", "tenancy-cya");

        CitizenPossessionClaim emptied = reloaded.toBuilder().confirmedSections(Set.of()).build();
        AboutToStartOrSubmitResponse<PCSCase, State> cleared = (AboutToStartOrSubmitResponse<PCSCase, State>)
            midEvent.handle(draftSaveDetails(caseReference, emptied), null);

        assertThat(cleared.getErrors()).isNullOrEmpty();
        assertThat(caseService.loadDraft(caseReference).orElseThrow().getConfirmedSections()).isEmpty();
        assertThat(draftJson(caseReference).at("/citizenPossessionClaim/confirmedSections").isArray()).isTrue();
    }

    @Test
    @DisplayName("saves the other documents, other reasons and general application answers, and reads them back")
    void shouldSaveTheOtherInformationAndReadItBack() {
        long caseReference = newDraftCase();
        CitizenPossessionClaim withOther = CitizenPossessionClaim.builder()
            .draftVersion(startedVersion(caseReference))
            .otherDocuments(List.of(ListValue.<Document>builder().id("doc-1").value(
                Document.builder().url("http://dm-store/documents/3")
                    .binaryUrl("http://dm-store/documents/3/binary").filename("letters.pdf").build()).build()))
            .additionalReasonsForPossession(AdditionalReasons.builder()
                                                .hasReasons(VerticalYesNo.YES)
                                                .reasons("The tenant has refused access for repairs.")
                                                .build())
            .applicationWithClaim(VerticalYesNo.NO)
            .build();

        assertThat(saveDraft(caseReference, withOther).getErrors()).isNullOrEmpty();

        CitizenPossessionClaim other = caseService.loadDraft(caseReference).orElseThrow();
        assertThat(other.getOtherDocuments().getFirst().getValue().getFilename()).isEqualTo("letters.pdf");
        assertThat(other.getAdditionalReasonsForPossession().getHasReasons()).isEqualTo(VerticalYesNo.YES);
        assertThat(other.getAdditionalReasonsForPossession().getReasons())
            .isEqualTo("The tenant has refused access for repairs.");
        assertThat(other.getApplicationWithClaim()).isEqualTo(VerticalYesNo.NO);
    }

    @Test
    @DisplayName("A draft patch leaves confirmed sections it does not mention alone and clears them when sent empty")
    void shouldPatchConfirmedSectionsOnlyWhenSent() {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        caseService.createCase(caseReference, PROPERTY_ADDRESS, CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD).build(), LegislativeCountry.ENGLAND, null);

        draftCaseDataService.patchUnsubmittedEventData(caseReference, draftWithSections(
            Set.of(CitizenClaimSection.CLAIMANT)), EventId.citizenMakePossessionClaim);
        draftCaseDataService.patchUnsubmittedEventData(caseReference, draftWithSections(null),
                                                       EventId.citizenMakePossessionClaim);
        assertThat(caseService.loadDraft(caseReference).orElseThrow().getConfirmedSections())
            .containsExactly(CitizenClaimSection.CLAIMANT);

        draftCaseDataService.patchUnsubmittedEventData(caseReference, draftWithSections(Set.of()),
                                                       EventId.citizenMakePossessionClaim);
        assertThat(caseService.loadDraft(caseReference).orElseThrow().getConfirmedSections()).isEmpty();
    }

    @Test
    @DisplayName("Save for later schedules one email to the claimant, and the flag is neither stored nor returned")
    void shouldEmailTheClaimantOnSaveForLater() {
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.RELEASE_1_DOT_4);
        long caseReference = newDraftCase();
        final String email = signedInCitizenEmail(caseReference);
        CitizenPossessionClaim savedForLater = completeClaimOrThrow();
        savedForLater.setDraftVersion(startedVersion(caseReference));
        savedForLater.setSaveForLater(VerticalYesNo.YES);

        AboutToStartOrSubmitResponse<PCSCase, State> saved = saveDraft(caseReference, savedForLater);

        assertThat(saved.getErrors()).isNullOrEmpty();
        assertThat(saved.getData().getCitizenPossessionClaim().getSaveForLater()).isNull();
        assertThat(draftJson(caseReference).at("/citizenPossessionClaim/saveForLater").isMissingNode()).isTrue();
        assertThat(emailsTo(email)).singleElement().satisfies(sent -> {
            assertThat(sent.getTemplateId()).isEqualTo("477919e2-30c3-41fb-9b05-e6f11a43e407");
            assertThat(sent.getPersonalisation()).containsOnly(
                Map.entry("toLineClaimantName", "Jane Landlord"),
                Map.entry("caseNumber", NotificationPersonalisationFactory.formatCaseReference(
                    Long.toString(caseReference))),
                Map.entry("caseName", "Jane Landlord vs Tom Tenant and Persons unknown"));
        });
    }

    @Test
    @DisplayName("Save and continue sends no saved for later email")
    void shouldNotEmailTheClaimantOnSaveAndContinue() {
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.RELEASE_1_DOT_4);
        long caseReference = newDraftCase();
        final String email = signedInCitizenEmail(caseReference);
        CitizenPossessionClaim continued = completeClaimOrThrow();
        continued.setDraftVersion(startedVersion(caseReference));

        assertThat(saveDraft(caseReference, continued).getErrors()).isNullOrEmpty();

        assertThat(emailsTo(email)).isEmpty();
    }

    @Test
    @DisplayName("A Save for later refused as stale sends no email")
    void shouldNotEmailTheClaimantWhenAStaleSaveForLaterIsRefused() {
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.RELEASE_1_DOT_4);
        long caseReference = newDraftCase();
        final String email = signedInCitizenEmail(caseReference);
        Long shownVersion = startedVersion(caseReference);
        CitizenPossessionClaim otherTab = completeClaimOrThrow();
        otherTab.setDraftVersion(shownVersion);
        assertThat(saveDraft(caseReference, otherTab).getErrors()).isNullOrEmpty();

        CitizenPossessionClaim stale = completeClaimOrThrow();
        stale.setDraftVersion(shownVersion);
        stale.setSaveForLater(VerticalYesNo.YES);
        AboutToStartOrSubmitResponse<PCSCase, State> refused = saveDraft(caseReference, stale);

        assertThat(refused.getErrors()).containsExactly(CitizenMakePossessionClaim.DRAFT_CHANGED);
        assertThat(emailsTo(email)).isEmpty();
    }

    @Test
    @DisplayName("The claim does not start for another citizen")
    void doesNotStartForAnotherCitizen() {
        long caseReference = newDraftCase();
        signInAnotherCitizen();

        AboutToStartOrSubmitResponse<PCSCase, State> refused = configuredEvent().getAboutToStartCallback()
            .handle(draftSaveDetails(caseReference, CitizenPossessionClaim.builder().build()));

        assertThat(refused.getErrors()).containsExactly(CitizenMakePossessionClaim.CASE_ACCESS_DENIED);
    }

    @Test
    @DisplayName("The claim does not start while the journey is switched off")
    void doesNotStartWhileTheJourneyIsOff() {
        long caseReference = newDraftCase();
        doReturn(false).when(featureToggleService).isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM);

        AboutToStartOrSubmitResponse<PCSCase, State> refused = configuredEvent().getAboutToStartCallback()
            .handle(draftSaveDetails(caseReference, CitizenPossessionClaim.builder().build()));

        assertThat(refused.getErrors()).containsExactly(CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE);
    }

    @Test
    @DisplayName("The draft is not saved for another citizen")
    void doesNotSaveForAnotherCitizen() {
        long caseReference = newDraftCase();
        Long shownVersion = startedVersion(caseReference);
        CitizenPossessionClaim answers = completeClaimOrThrow();
        answers.setDraftVersion(shownVersion);
        signInAnotherCitizen();

        AboutToStartOrSubmitResponse<PCSCase, State> refused = saveDraft(caseReference, answers);

        assertThat(refused.getErrors()).containsExactly(CitizenMakePossessionClaim.CASE_ACCESS_DENIED);
        signInTheClaimant();
        assertThat(caseService.loadDraft(caseReference).orElseThrow().getDraftVersion()).isEqualTo(shownVersion);
        assertThat(caseService.loadDraft(caseReference).orElseThrow().getClaimant()).isNull();
    }

    @Test
    @DisplayName("A save from a page shown before another save is refused, and the answers of the first are kept")
    void refusesASaveFromAStaleVersion() {
        long caseReference = newDraftCase();
        Long shownVersion = startedVersion(caseReference);
        CitizenPossessionClaim first = completeClaimOrThrow();
        first.setDraftVersion(shownVersion);
        first.getClaimant().setFirstName("Billy");
        assertThat(saveDraft(caseReference, first).getErrors()).isNullOrEmpty();

        CitizenPossessionClaim stale = completeClaimOrThrow();
        stale.setDraftVersion(shownVersion);
        stale.getClaimant().setFirstName("Bill");
        AboutToStartOrSubmitResponse<PCSCase, State> refused = saveDraft(caseReference, stale);

        assertThat(refused.getErrors()).containsExactly(CitizenMakePossessionClaim.DRAFT_CHANGED);
        assertThat(caseService.loadDraft(caseReference).orElseThrow().getClaimant().getFirstName())
            .isEqualTo("Billy");
    }

    @Test
    @DisplayName("A submit by another citizen is refused and makes no service request")
    void refusesASubmitByAnotherCitizen() {
        long caseReference = newDraftCase();
        CitizenPossessionClaim answers = completeClaimOrThrow();
        answers.setDraftVersion(startedVersion(caseReference));
        Long savedVersion = saveDraft(caseReference, answers).getData().getCitizenPossessionClaim().getDraftVersion();
        signInAnotherCitizen();

        SubmitResponse<State> refused = configuredEvent().getSubmitHandler()
            .submit(new EventPayload<>(caseReference, reviewed(savedVersion), null));

        assertThat(refused.getErrors()).containsExactly(CitizenMakePossessionClaim.CASE_ACCESS_DENIED);
        verify(paymentService, never()).createServiceRequest(any());
        signInTheClaimant();
        assertThat(caseService.loadDraft(caseReference)).isPresent();
        assertThat(pcsCaseService.loadCase(caseReference).getClaims()).isEmpty();
    }

    @Test
    @DisplayName("A submit of a version other than the stored draft's is refused and makes no service request")
    void refusesASubmitOfAStaleReviewedVersion() {
        long caseReference = newDraftCase();
        CitizenPossessionClaim answers = completeClaimOrThrow();
        answers.setDraftVersion(startedVersion(caseReference));
        Long savedVersion = saveDraft(caseReference, answers).getData().getCitizenPossessionClaim().getDraftVersion();

        SubmitResponse<State> refused = configuredEvent().getSubmitHandler()
            .submit(new EventPayload<>(caseReference, reviewed(savedVersion - 1), null));

        assertThat(refused.getErrors()).containsExactly(CitizenMakePossessionClaim.DRAFT_CHANGED);
        verify(paymentService, never()).createServiceRequest(any());
        assertThat(caseService.loadDraft(caseReference)).isPresent();
    }

    @Test
    @DisplayName("Creating a claim makes the case for the landlord, in the property's country, with their answers as "
        + "its first draft")
    void createsTheCaseForTheLandlord() {
        long caseReference = newCaseReference();

        assertThat(createClaim(caseReference, ENGLISH_PROPERTY, createEligibility(null)).getErrors()).isNullOrEmpty();

        PcsCaseEntity created = pcsCaseService.loadCase(caseReference);
        assertThat(created.getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
        assertThat(created.getParties()).singleElement().satisfies(party -> {
            assertThat(party.getIdamId()).isEqualTo(USER_ID);
            assertThat(party.isClaimCreator()).isTrue();
            assertThat(party.getOrganisationId()).isNull();
        });
        JsonNode draft = draftJson(caseReference).path("citizenPossessionClaim");
        assertThat(draft.path("propertyAddress").path("PostCode").asText()).isEqualTo("BD10 0JB");
        assertThat(draft.path("eligibility").path("claimantType").asText()).isEqualTo("PRIVATE_LANDLORD");
        assertThat(draft.path("eligibility").path("isTrespass").asText()).isEqualTo("NO");
        assertThat(draft.path("eligibility").path("whoIsClaiming").asText()).isEqualTo("MYSELF");
        assertThat(draft.path("eligibility").path("legislativeCountry").asText()).isEqualTo("England");
    }

    @Test
    @DisplayName("Creating a claim is refused while the journey is switched off")
    void refusesToCreateAClaimWhileTheJourneyIsOff() {
        doReturn(false).when(featureToggleService).isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM);

        assertThat(createClaim(ENGLISH_PROPERTY, createEligibility(null)).getErrors())
            .containsExactly(CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE);
    }

    @Test
    @DisplayName("Creating a claim makes a new case each time, however many claims the landlord has started")
    void createsANewCaseEachTime() {
        long first = newCaseReference();
        long second = newCaseReference();

        assertThat(createClaim(first, ENGLISH_PROPERTY, createEligibility(null)).getErrors()).isNullOrEmpty();
        assertThat(createClaim(second, ENGLISH_PROPERTY, createEligibility(null)).getErrors()).isNullOrEmpty();

        assertThat(List.of(pcsCaseService.loadCase(first), pcsCaseService.loadCase(second)))
            .allSatisfy(created -> assertThat(created.getParties()).singleElement()
                .satisfies(party -> assertThat(party.getIdamId()).isEqualTo(USER_ID)))
            .extracting(PcsCaseEntity::getId)
            .doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("Creating a claim for a cross-border property makes its case in the country the landlord chose")
    void createsACrossBorderCaseInTheChosenCountry() {
        long caseReference = newCaseReference();

        assertThat(createClaim(caseReference, address("SY13 2LH"), createEligibility(LegislativeCountry.WALES))
                       .getErrors()).isNullOrEmpty();

        assertThat(pcsCaseService.loadCase(caseReference).getLegislativeCountry())
            .isEqualTo(LegislativeCountry.WALES);
    }

    @Test
    @DisplayName("Creating a claim refuses answers that do not make the claimant eligible")
    void refusesIneligibleAnswers() {
        CitizenClaimEligibility ineligible = createEligibility(null).toBuilder()
            .isTrespass(VerticalYesNo.YES)
            .whoIsClaiming(CitizenClaimWhoIsClaiming.AGENT)
            .build();

        assertThat(createClaim(ENGLISH_PROPERTY, ineligible).getErrors()).containsExactly(
            CitizenPossessionClaimValidator.CLAIM_AGAINST_TRESPASSERS_NOT_ELIGIBLE,
            CitizenPossessionClaimValidator.WHO_IS_CLAIMING_NOT_ELIGIBLE);
    }

    @Test
    @DisplayName("Creating a claim refuses a property whose postcode has no court")
    void refusesAPropertyWithNoCourt() {
        assertThat(createClaim(address("SW1A 1AA"), createEligibility(null)).getErrors())
            .containsExactly(CitizenPropertyCheckService.POSTCODE_NOT_ASSIGNED_TO_COURT);
    }

    @Test
    @DisplayName("Creating a claim asks for the country of a cross-border property")
    void refusesACrossBorderPropertyWithoutACountry() {
        assertThat(createClaim(address("SY13 2LH"), createEligibility(null)).getErrors())
            .containsExactly(CitizenPropertyCheckService.LEGISLATIVE_COUNTRY_REQUIRED);
    }

    private void signInAnotherCitizen() {
        String otherCitizen = UUID.randomUUID().toString();
        doReturn(UserInfo.builder().uid(otherCitizen).roles(List.of("citizen")).build())
            .when(securityContextService).getCurrentUserDetails();
        doReturn(otherCitizen).when(securityContextService).getCurrentUserId();
    }

    private void signInTheClaimant() {
        doReturn(UserInfo.builder().uid(USER_ID).roles(List.of("citizen")).build())
            .when(securityContextService).getCurrentUserDetails();
        doReturn(USER_ID).when(securityContextService).getCurrentUserId();
    }

    private static PCSCase reviewed(Long draftVersion) {
        return PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaim.builder().draftVersion(draftVersion).build())
            .build();
    }

    private SubmitResponse<State> createClaim(AddressUK propertyAddress, CitizenClaimEligibility eligibility) {
        return createClaim(newCaseReference(), propertyAddress, eligibility);
    }

    private SubmitResponse<State> createClaim(long caseReference, AddressUK propertyAddress,
                                              CitizenClaimEligibility eligibility) {
        ConfigBuilderImpl<PCSCase, State, UserRole> configBuilder = new ConfigBuilderImpl<>(
            new ResolvedCCDConfig<>(PCSCase.class, State.class, UserRole.class, Map.of(), ImmutableSet.of()));
        citizenCreatePossessionClaim.configureDecentralised(configBuilder);
        Event<PCSCase, UserRole, State> event =
            configBuilder.build().getEvents().get(EventId.citizenCreatePossessionClaim.name());
        PCSCase data = PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaim.builder()
                                        .propertyAddress(propertyAddress)
                                        .eligibility(eligibility)
                                        .build())
            .build();
        return event.getSubmitHandler().submit(new EventPayload<>(caseReference, data, null));
    }

    private static long newCaseReference() {
        return 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
    }

    private static CitizenClaimEligibility createEligibility(LegislativeCountry chosenCountry) {
        return CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD)
            .isTrespass(VerticalYesNo.NO)
            .whoIsClaiming(CitizenClaimWhoIsClaiming.MYSELF)
            .legislativeCountry(chosenCountry)
            .build();
    }

    private static AddressUK address(String postcode) {
        return AddressUK.builder().addressLine1("1 Test Street").postTown("Bradford").postCode(postcode).build();
    }

    private long newDraftCase() {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        caseService.createCase(caseReference, PROPERTY_ADDRESS, CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD).build(), LegislativeCountry.ENGLAND, null);
        return caseReference;
    }

    private Long startedVersion(long caseReference) {
        return caseService.loadOrInitialiseDraft(pcsCaseService.loadCase(caseReference)).getDraftVersion();
    }

    private String signedInCitizenEmail(long caseReference) {
        String email = "citizen-" + caseReference + "@example.com";
        doReturn(UserInfo.builder()
            .uid(USER_ID).sub(email).givenName("Lee").familyName("Landlord").roles(List.of("citizen")).build())
            .when(securityContextService).getCurrentUserDetails();
        return email;
    }

    @SuppressWarnings("unchecked")
    private AboutToStartOrSubmitResponse<PCSCase, State> saveDraft(long caseReference, CitizenPossessionClaim claim) {
        MidEvent<PCSCase, State> midEvent =
            configuredEvent().getFields().getPagesToMidEvent().values().iterator().next();
        return (AboutToStartOrSubmitResponse<PCSCase, State>)
            midEvent.handle(draftSaveDetails(caseReference, claim), null);
    }

    private List<SendEmailTaskData> emailsTo(String email) {
        return schedulerClient.getScheduledExecutionsForTask("send-email-task").stream()
            .map(ScheduledExecution::getRawData)
            .map(data -> new JacksonSerializer(objectMapper).deserialize(SendEmailTaskData.class, data))
            .filter(sent -> email.equals(sent.getEmailAddress()))
            .toList();
    }

    private static CaseDetails<PCSCase, State> draftSaveDetails(long caseReference, CitizenPossessionClaim claim) {
        return CaseDetails.<PCSCase, State>builder()
            .id(caseReference)
            .data(PCSCase.builder().citizenPossessionClaim(claim).build())
            .build();
    }

    private static PCSCase draftWithSections(Set<CitizenClaimSection> sections) {
        return PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaim.builder().confirmedSections(sections).build())
            .build();
    }

    private JsonNode draftJson(long caseReference) {
        String caseData = jdbcTemplate.queryForObject(
            "select case_data::text from draft.draft_case_data where case_reference = ? and event_id = ?",
            String.class, caseReference, EventId.citizenMakePossessionClaim.name());
        try {
            return draftObjectMapper.readTree(caseData);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("Email columns the citizen claim writes to hold an RFC 5321 length address")
    void shouldWidenEmailColumnsTo254() {
        String sql = """
            select table_name || '.' || column_name, character_maximum_length
            from information_schema.columns
            where table_schema = 'public'
              and (table_name, column_name) in (('party', 'email_address'), ('notice_of_possession', 'notice_details'))
            """;
        Map<String, Integer> widths = new HashMap<>();
        jdbcTemplate.query(sql, rs -> {
            widths.put(rs.getString(1), rs.getInt(2));
        });

        assertThat(widths).containsOnly(
            Map.entry("party.email_address", 254),
            Map.entry("notice_of_possession.notice_details", 254));
    }

    private Event<PCSCase, UserRole, State> configuredEvent() {
        ConfigBuilderImpl<PCSCase, State, UserRole> configBuilder = new ConfigBuilderImpl<>(
            new ResolvedCCDConfig<>(PCSCase.class, State.class, UserRole.class, Map.of(), ImmutableSet.of()));
        citizenMakePossessionClaim.configureDecentralised(configBuilder);
        return configBuilder.build().getEvents().get(EventId.citizenMakePossessionClaim.name());
    }

    /**
     * The Wales landlord answers every Wales claim needs at submit. With no section 173/178 ground, documents not
     * served do not stop the claim.
     */
    private static void answerWalesLandlordQuestions(CitizenPossessionClaim answers) {
        WelshCompliance tenancy = answers.getWelshCompliance();
        tenancy.setEnergyPerformanceServed(VerticalYesNo.NO);
        tenancy.setNoEnergyPerformanceServedReason("Not needed");
        tenancy.setGasSafetyReportServed(VerticalYesNo.NO);
        tenancy.setNoGasSafetyReportServedReason("The property has no gas supply");
        tenancy.setElectricalInstallationServed(VerticalYesNo.NO);
        tenancy.setNoElectricalInstallationServedReason("Not inspected yet");
        tenancy.setWrittenTermsServed(VerticalYesNo.YES);
        tenancy.setWrittenTermsService(DocumentServiceDetails.builder()
            .methods(Set.of(NoticeServiceMethod.FIRST_CLASS_POST))
            .postedDate(LocalDate.of(2025, 1, 2))
            .build());
        tenancy.setWrittenTermsAvailable(VerticalYesNo.NO);
        tenancy.setNoWrittenTermsReason("Lost");
        tenancy.setRentSmartWalesLicensed(VerticalYesNo.YES);
        tenancy.setLandlordRegistrationNumber("RN0001");
        tenancy.setDepositReceived(VerticalYesNo.NO);
        tenancy.setHouseInMultipleOccupation(VerticalYesNo.NO);
        answers.setNoticeServed(null);
        answers.getNoticeServedDetails().setNoticeType(null);
        answers.setWalesNoticeDetails(WalesNoticeDetails.builder()
            .noticeServed(YesOrNo.YES)
            .typeOfNoticeServed("Form RHW20")
            .build());
    }

    /**
     * Moves the England tenancy answers of the complete claim onto a Wales occupation contract of the given type.
     */
    private static WelshCompliance walesTenancy(CitizenPossessionClaim answers, OccupationLicenceTypeWales type) {
        TenancyLicenceDetails englandTenancy = answers.getTenancyLicenceDetails();
        answers.setTenancyLicenceDetails(null);
        answers.setOccupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
            .occupationLicenceTypeWales(type)
            .licenceStartDate(englandTenancy.getTenancyLicenceDate())
            .hasCopyOfLicence(englandTenancy.getHasCopyOfTenancyLicence())
            .licenceDocuments(englandTenancy.getTenancyLicenceDocuments())
            .build());
        WelshCompliance tenancy = new WelshCompliance();
        answers.setWelshCompliance(tenancy);
        answers.setRequiredDocumentsWales(new WalesDocuments());
        return tenancy;
    }

    private CitizenPossessionClaim completeClaimOrThrow() {
        try {
            return completeClaim();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("A citizen's draft survives a save and load and its final submit maps onto the claim domain")
    void shouldCreateSaveDraftAndSubmit() throws Exception {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        CitizenClaimEligibility eligibility = CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD).build();

        caseService.createCase(caseReference, PROPERTY_ADDRESS, eligibility, LegislativeCountry.ENGLAND, null);
        PcsCaseEntity createdCase = pcsCaseService.loadCase(caseReference);
        assertThat(caseService.isCurrentUserClaimCreator(createdCase)).isTrue();
        CitizenPossessionClaim started = caseService.loadOrInitialiseDraft(createdCase);
        assertThat(started.getEligibility())
            .isEqualTo(eligibility.toBuilder().legislativeCountry(LegislativeCountry.ENGLAND).build());
        assertThat(started.getPropertyAddress().getPostCode()).isEqualTo(PROPERTY_ADDRESS.getPostCode());

        CitizenPossessionClaim answers = completeClaim();
        answers.setDraftVersion(started.getDraftVersion());
        answers.getClaimant().setEmailAddress(LONGEST_EMAIL);
        answers.setConfirmedSections(Set.of(CitizenClaimSection.CLAIMANT));
        Long savedVersion = caseService.saveDraft(caseReference, answers);
        CitizenPossessionClaim draft = caseService.loadDraft(caseReference).orElseThrow();
        assertThat(draft.getDraftVersion()).isEqualTo(savedVersion).isNotEqualTo(started.getDraftVersion());
        assertThat(draft.getClaimant()).isEqualTo(answers.getClaimant());
        assertThat(draft.getPropertyAddress()).isNull();

        CitizenPossessionClaim stale = completeClaim();
        stale.setDraftVersion(started.getDraftVersion());
        assertThatThrownBy(() -> caseService.saveDraft(caseReference, stale))
            .isInstanceOf(DraftVersionConflictException.class);

        final CitizenPossessionClaimSubmitService.SubmittedClaim submitted =
            submitService.submit(createdCase, draft, applicableAnswers.of(draft));
        caseService.deleteDraft(caseReference);
        entityManager.flush();
        entityManager.clear();

        assertThat(submitted.serviceRequestReference()).isEqualTo("2026-1762441234567");
        assertThat(caseService.loadDraft(caseReference)).isEmpty();

        PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
        assertThat(pcsCase.getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
        assertThat(pcsCase.getTenancyLicence().getType()).isEqualTo(CombinedLicenceType.ASSURED_TENANCY);

        ClaimEntity claim = pcsCase.getClaims().getFirst();
        assertThat(claim.getClaimantType()).isEqualTo(ClaimantType.PRIVATE_LANDLORD);
        assertThat(claim.getLegalRepOrganisationName()).isNull();
        assertThat(claim.getClaimGrounds()).extracting(ClaimGroundEntity::getCode)
            .containsExactlyInAnyOrder("GROUND_1A", "GROUND_8", "GROUND_10", "GROUND_14");
        assertThat(claim.getRentArrears().getTotalRentArrears()).isEqualByComparingTo("5000.00");
        assertThat(claim.getClaimParties()).extracting(ClaimPartyEntity::getRole).containsExactlyInAnyOrder(
            PartyRole.CLAIMANT, PartyRole.DEFENDANT, PartyRole.DEFENDANT);
        assertThat(claim.getUnderlesseeOrMortgagee()).isEqualTo(VerticalYesNo.NO);
        assertThat(claim.getNoticeOfPossession().getNoticeDate()).isEqualTo(LocalDate.of(2026, 8, 1));
        assertThat(claim.getClaimParties())
            .filteredOn(claimParty -> claimParty.getRole() == PartyRole.CLAIMANT)
            .singleElement()
            .satisfies(claimant -> {
                assertThat(claimant.getParty().getIdamId()).isEqualTo(USER_ID);
                assertThat(claimant.getParty().getFirstName()).isEqualTo("Jane");
                assertThat(claimant.getParty().getEmailAddress()).isEqualTo(LONGEST_EMAIL);
            });
        assertThat(claim.getClaimDocuments()).hasSize(3);

        PCSCase viewed = PCSCase.builder().build();
        partiesView.setCaseFields(viewed, pcsCase);
        caseListView.setCaseFields(viewed);
        assertThat(viewed.getClaimantNames()).isEqualTo("Jane Landlord");
        assertThat(claimantInformationTabDetailsBuilder.createSummaryClaimantTabDetails(viewed).getClaimantName())
            .isEqualTo("Jane Landlord");
        assertThat(claimantOrgNameListCreator.createClaimantOrgNameList(viewed))
            .extracting(ListValue::getValue)
            .containsExactly("Jane Landlord");

        assertThat(submissionRepository.findByClaimId(claim.getId())).hasValueSatisfying(
            row -> assertThat(row.getSubmittedClaim())
                .contains("tom.tenant@example.com", "rentHistoryTable", "\"rentDueDay\": 1")
                .doesNotContain("confirmedSections"));
    }

    @Test
    @DisplayName("An issued citizen claim posts each defendant their access code, the claim form and the uploads, "
        + "and posts the claimant nothing")
    void shouldPostTheCitizenClaimPackToDefendantsOnly() throws Exception {
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.RELEASE_1_DOT_4);
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.CLAIM_PACK_EVIDENCE);
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        caseService.createCase(caseReference, PROPERTY_ADDRESS, CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD).build(), LegislativeCountry.ENGLAND, null);
        CitizenPossessionClaim answers = completeClaim();
        submitService.submit(pcsCaseService.loadCase(caseReference), answers, applicableAnswers.of(answers));

        PcsCaseEntity submittedCase = pcsCaseService.loadCase(caseReference);
        ClaimEntity submittedClaim = submittedCase.getClaims().getFirst();
        submittedClaim.setClaimFormDocument(packDocument(submittedCase, DocumentType.CLAIM, null));
        List<PartyEntity> defendants = submittedClaim.getClaimParties().stream()
            .filter(claimParty -> claimParty.getRole() == PartyRole.DEFENDANT)
            .map(ClaimPartyEntity::getParty)
            .toList();
        defendants.forEach(defendant ->
            submittedCase.addDocument(packDocument(submittedCase, DocumentType.DEFENDANT_ACCESS_CODE, defendant)));
        pcsCaseRepository.saveAndFlush(submittedCase);
        entityManager.clear();

        List<ResolvedRecipient> recipients = packRecipientResolver.resolveClaimRecipients(submittedCase.getId());

        assertThat(recipients).hasSize(defendants.size()).allSatisfy(recipient -> {
            assertThat(recipient.letterType()).isEqualTo(LetterType.DEFENDANT_CLAIM_PACK);
            assertThat(recipient.documents().getFirst().getType()).isEqualTo(DocumentType.DEFENDANT_ACCESS_CODE);
            assertThat(recipient.documents().getFirst().getParty().getId())
                .isEqualTo(recipient.recipient().getId());
            assertThat(recipient.documents()).extracting(DocumentEntity::getType).containsExactlyInAnyOrder(
                DocumentType.DEFENDANT_ACCESS_CODE, DocumentType.CLAIM, DocumentType.TENANCY_AGREEMENT,
                DocumentType.POSSESSION_NOTICE, DocumentType.OTHER);
        });
        assertThat(recipients).extracting(recipient -> recipient.recipient().getId())
            .containsExactlyInAnyOrderElementsOf(defendants.stream().map(PartyEntity::getId).toList());
    }

    private static DocumentEntity packDocument(PcsCaseEntity pcsCase, DocumentType type, PartyEntity party) {
        UUID documentId = UUID.randomUUID();
        return DocumentEntity.builder()
            .pcsCase(pcsCase)
            .party(party)
            .type(type)
            .documentId(documentId)
            .url("http://dm-store/documents/" + documentId)
            .fileName(type.name() + ".pdf")
            .build();
    }

    private CitizenPossessionClaim completeClaim() throws Exception {
        try (InputStream json = getClass().getResourceAsStream(COMPLETE_CLAIM_JSON)) {
            return draftObjectMapper.readValue(json, PCSCase.class).getCitizenPossessionClaim();
        }
    }

    @Test
    @DisplayName("A submit records every notice method and the rent answers in their own columns")
    void shouldWriteTheNoticeMethodsAndRentAnswersToTheirColumns() throws Exception {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        caseService.createCase(caseReference, PROPERTY_ADDRESS,
                               CitizenClaimEligibility.builder().claimantType(ClaimantType.PRIVATE_LANDLORD).build(),
                               LegislativeCountry.ENGLAND, null);

        CitizenPossessionClaim answers = completeClaim();
        answers.getNoticeServedDetails().setServiceMethods(Set.of(NoticeServiceMethod.EMAIL,
                                                    NoticeServiceMethod.PERSONALLY_HANDED));
        answers.getNoticeServedDetails().setPersonName("Tom Tenant");
        answers.getNoticeServedDetails().setHandedOverDate(LocalDate.of(2026, 8, 2));
        answers.getRentArrears().setProofType(RentArrearsProofType.TABLE);
        answers.getRentStatement().setRentHistoryTable(List.of(ListValue.<CitizenClaimRentPeriodEntry>builder()
            .value(CitizenClaimRentPeriodEntry.builder()
                       .periodStart(LocalDate.of(2026, 9, 1))
                       .dateDue(LocalDate.of(2026, 9, 15))
                       .amountDue(new BigDecimal("1250.00"))
                       .build())
            .build()));
        answers.getRentStatement().setRentDueDay(15);

        PcsCaseEntity createdCase = pcsCaseService.loadCase(caseReference);
        submitService.submit(createdCase, answers, applicableAnswers.of(answers));
        entityManager.flush();
        entityManager.clear();

        UUID claimId = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow()
            .getClaims().getFirst().getId();
        Map<String, Object> notice = jdbcTemplate.queryForMap(
            "SELECT id, serving_method, notice_date, notice_details FROM notice_of_possession WHERE claim_id = ?",
            claimId);
        assertThat(notice.get("serving_method")).isEqualTo("EMAIL");
        assertThat(notice.get("notice_date")).hasToString("2026-08-01");
        assertThat(notice.get("notice_details")).isEqualTo("tom.tenant@example.com");

        List<Map<String, Object>> methods = jdbcTemplate.queryForList(
            "SELECT method, served_date, details, display_order FROM notice_service_method "
                + "WHERE notice_of_possession_id = ? ORDER BY display_order", notice.get("id"));
        assertThat(methods).extracting(row -> row.get("method"), row -> String.valueOf(row.get("served_date")),
                                       row -> row.get("details"), row -> row.get("display_order"))
            .containsExactly(
                tuple("PERSONALLY_HANDED", "2026-08-02", "Tom Tenant", 1),
                tuple("EMAIL", "2026-08-01", "tom.tenant@example.com", 2));

        Map<String, Object> rentArrears = jdbcTemplate.queryForMap(
            "SELECT arrears_at_notice_date, total_rent_arrears_date, proof_type FROM rent_arrears WHERE claim_id = ?",
            claimId);
        assertThat((BigDecimal) rentArrears.get("arrears_at_notice_date")).isEqualByComparingTo("3750.00");
        assertThat(rentArrears.get("total_rent_arrears_date")).hasToString("2026-11-01");
        assertThat(rentArrears.get("proof_type")).isEqualTo("TABLE");


        PcsCaseEntity reloaded = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
        assertThat(reloaded.getClaims().getFirst().getNoticeOfPossession().getServiceMethods())
            .extracting(NoticeServiceMethodEntity::getMethod)
            .containsExactly(NoticeServiceMethod.PERSONALLY_HANDED, NoticeServiceMethod.EMAIL);
    }


    @Test
    @DisplayName("A claim with another claimant gives the claim two claimant parties, the claimant first")
    void shouldSubmitAClaimWithAnAdditionalClaimant() throws Exception {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        caseService.createCase(caseReference, PROPERTY_ADDRESS,
                               CitizenClaimEligibility.builder().claimantType(ClaimantType.PRIVATE_LANDLORD).build(),
                               LegislativeCountry.ENGLAND, null);
        CitizenPossessionClaim answers = completeClaim();
        answers.setHasAdditionalClaimants(VerticalYesNo.YES);
        answers.setAdditionalClaimants(List.of(ListValue.<AdditionalClaimantDetails>builder()
            .id(UUID.randomUUID().toString())
            .value(AdditionalClaimantDetails.builder()
                       .claimantType(AdditionalClaimantType.INDIVIDUAL)
                       .firstName("Sam").lastName("Sharer")
                       .address(PROPERTY_ADDRESS)
                       .contactByPhone(VerticalYesNo.NO).contactByText(VerticalYesNo.NO)
                       .build())
            .build()));

        PcsCaseEntity createdCase = pcsCaseService.loadCase(caseReference);
        submitService.submit(createdCase, answers, applicableAnswers.of(answers));
        entityManager.flush();
        entityManager.clear();

        ClaimEntity claim = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow()
            .getClaims().getFirst();
        assertThat(claim.getClaimParties())
            .filteredOn(party -> party.getRole() == PartyRole.CLAIMANT)
            .extracting(party -> party.getParty().getFirstName() + " " + party.getParty().getLastName())
            .containsExactlyInAnyOrder("Jane Landlord", "Sam Sharer");
    }

    @ParameterizedTest(name = "with grounds: {0}")
    @ValueSource(booleans = {true, false})
    @DisplayName("A claim on an excluded tenancy files its grounds as the introductory, demoted and other journey does")
    void shouldSubmitAnExcludedTenancyClaimWithAndWithoutGrounds(boolean hasGrounds) throws Exception {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        caseService.createCase(caseReference, PROPERTY_ADDRESS,
                               CitizenClaimEligibility.builder().claimantType(ClaimantType.PRIVATE_LANDLORD)
                                   .build(),
                               LegislativeCountry.ENGLAND, null);
        CitizenPossessionClaim answers = completeClaim();
        answers.getTenancyLicenceDetails()
            .setPrivateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.EXCLUDED_TENANCY);
        answers.setIntroductoryDemotedOrOtherGroundsForPossession(IntroductoryDemotedOtherGroundsForPossession.builder()
            .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.from(hasGrounds))
            .introductoryDemotedOrOtherGrounds(hasGrounds
                ? Set.of(IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS) : null)
            .build());
        answers.setIntroductoryDemotedOtherGroundReason(hasGrounds
            ? IntroductoryDemotedOtherGroundReason.builder().absoluteGrounds("The occupier is a lodger").build()
            : IntroductoryDemotedOtherGroundReason.builder().noGrounds("The occupier is a lodger").build());

        PcsCaseEntity createdCase = pcsCaseService.loadCase(caseReference);
        submitService.submit(createdCase, answers, applicableAnswers.of(answers));
        entityManager.flush();
        entityManager.clear();

        assertThat(pcsCaseRepository.findByCaseReference(caseReference).orElseThrow().getTenancyLicence().getType())
            .isEqualTo(CombinedLicenceType.EXCLUDED_TENANCY);
        assertThat(jdbcTypeOf(caseReference)).isEqualTo("EXCLUDED_TENANCY");
        assertThat(pcsCaseRepository.findByCaseReference(caseReference).orElseThrow()
                       .getClaims().getFirst().getClaimGrounds())
            .extracting(ClaimGroundEntity::getCategory, ClaimGroundEntity::getCode, ClaimGroundEntity::getReason)
            .containsExactly(hasGrounds
                ? tuple(ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "ABSOLUTE_GROUNDS", "The occupier is a lodger")
                : tuple(ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER_NO_GROUNDS, "NO_GROUNDS",
                        "The occupier is a lodger"));
    }

    @Test
    @DisplayName("A claim for a property in Wales maps its occupation contract onto the Wales tenancy and documents, "
        + "and files and prints a reason for each estate management ground")
    void shouldSubmitAWelshClaimWithItsOccupationContract() throws Exception {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        caseService.createCase(caseReference, PROPERTY_ADDRESS, CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD).build(), LegislativeCountry.WALES, null);
        PcsCaseEntity createdCase = pcsCaseService.loadCase(caseReference);
        assertThat(caseService.loadOrInitialiseDraft(createdCase).getEligibility().getLegislativeCountry())
            .isEqualTo(LegislativeCountry.WALES);

        CitizenPossessionClaim answers =
            CitizenPossessionClaimCaseService.withCaseCountry(completeClaim(), createdCase);
        answers.setDraftVersion(caseService.loadOrInitialiseDraft(createdCase).getDraftVersion());
        WelshCompliance tenancy = walesTenancy(answers, OccupationLicenceTypeWales.STANDARD_CONTRACT);
        answers.getRequiredDocumentsWales().setHasEnergyPerformanceCertificate(VerticalYesNo.YES);
        answers.getRequiredDocumentsWales().setEnergyPerformance(List.of(requiredDocument("epc.pdf")));
        answers.getRequiredDocumentsWales().setHasGasSafetyReport(VerticalYesNo.NO);
        answers.getRequiredDocumentsWales().setNoGasReportReason("The property has no gas supply");
        answers.getRequiredDocumentsWales().setHasElectricalInstallationConditionReport(VerticalYesNo.YES);
        answers.getRequiredDocumentsWales().setElectricalInstallation(List.of(requiredDocument("eicr.pdf")));
        answerWalesLandlordQuestions(answers);
        answers.setGroundsForPossessionWales(GroundsForPossessionWales.builder()
            .privateLandlordDiscretionaryGrounds(Set.of(
                PrivateLandlordDiscretionaryGroundWales.RENT_ARREARS_S157,
                PrivateLandlordDiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160,
                PrivateLandlordDiscretionaryGroundWales.OTHERS))
            .privateLandlordOtherGroundsDetails("Another reason")
            .mandatoryGrounds(Set.of(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199,
                                     MandatoryGroundWales.CONVERTED_FIXED_TERM_SCH12_25B2))
            .estateManagementGrounds(Set.of(EstateManagementGroundsWales.BUILDING_WORKS,
                                            EstateManagementGroundsWales.CHARITIES))
            .build());
        answers.setGroundsReasonsWales(GroundsReasonsWales.builder()
            .buildingWorksReason("Building works planned")
            .charitiesReason("Let by a charity")
            .landlordBreakClauseS199Reason("Break clause used")
            .convertedFixedTermSch1225B2Reason("Converted contract")
            .build());
        caseService.saveDraft(caseReference, answers);

        CitizenPossessionClaim draft = caseService.loadDraft(caseReference).orElseThrow();
        assertThat(draft.getGroundsForPossessionWales().getEstateManagementGrounds())
            .containsExactlyInAnyOrder(EstateManagementGroundsWales.BUILDING_WORKS,
                                       EstateManagementGroundsWales.CHARITIES);
        CitizenPossessionClaim applicable = applicableAnswers.of(draft);
        assertThat(applicable.getTenancyLicenceDetails()).isNull();
        assertThat(validator.validateForSubmit(applicable)).isEmpty();

        submitService.submit(createdCase, draft, applicable);
        entityManager.flush();
        entityManager.clear();

        PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
        assertThat(pcsCase.getLegislativeCountry()).isEqualTo(LegislativeCountry.WALES);
        assertThat(pcsCase.getTenancyLicence().getType()).isEqualTo(CombinedLicenceType.STANDARD_CONTRACT);
        assertThat(pcsCase.getTenancyLicence().getStartDate()).isEqualTo(LocalDate.of(2023, 4, 1));
        assertThat(pcsCase.getTenancyLicence().getHasCopyOfTenancyLicence()).isEqualTo(VerticalYesNo.YES);
        assertThat(pcsCase.getClaims().getFirst().getClaimDocuments())
            .extracting(claimDocument -> claimDocument.getDocument().getType())
            .contains(DocumentType.OCCUPATION_LICENCE, DocumentType.ENERGY_PERFORMANCE_CERTIFICATE,
                      DocumentType.EICR_REPORT)
            .doesNotContain(DocumentType.TENANCY_AGREEMENT, DocumentType.GAS_SAFETY_CERTIFICATE);

        ClaimEntity claim = pcsCase.getClaims().getFirst();
        assertThat(claim.getEnergyPerformanceCertificateProvided()).isEqualTo(VerticalYesNo.YES);
        assertThat(claim.getGasSafetyReportProvided()).isEqualTo(VerticalYesNo.NO);
        assertThat(claim.getNoGasSafetyReportReason()).isEqualTo("The property has no gas supply");
        assertThat(claim.getElectricalInstallationConditionProvided()).isEqualTo(VerticalYesNo.YES);
        assertThat(claim.getClaimGrounds())
            .extracting(ClaimGroundEntity::getCode, ClaimGroundEntity::getReason, ClaimGroundEntity::getIsRentArrears)
            .containsExactlyInAnyOrder(
                tuple("RENT_ARREARS_S157", null, true),
                tuple("ESTATE_MANAGEMENT_GROUNDS_S160", null, false),
                tuple("BUILDING_WORKS", "Building works planned", false),
                tuple("CHARITIES", "Let by a charity", false),
                tuple("LANDLORD_BREAK_CLAUSE_S199", "Break clause used", false),
                tuple("CONVERTED_FIXED_TERM_SCH12_25B2", "Converted contract", false),
                tuple("OTHER", null, false));
        assertThat(claim.getRentArrears()).isNotNull();

        ClaimFormPayload payload = claimFormPayloadBuilder.build(pcsCase);
        assertThat(payload.getGroundsWithReasons())
            .extracting(ClaimFormGround::getNameAndNumber, ClaimFormGround::getReasonFreeText)
            .containsExactlyInAnyOrder(
                tuple("Estate management grounds (section 160): Building works (ground A)", "Building works planned"),
                tuple("Estate management grounds (section 160): Charities (ground C)", "Let by a charity"),
                tuple("Notice given under a landlord’s break clause (section 199)", "Break clause used"),
                tuple("Notice given in relation to end of converted fixed term standard contract "
                          + "(paragraph 25B(2) of Schedule 12)", "Converted contract"));
        assertThat(payload.getGrounds()).extracting(ClaimFormGround::getNameAndNumber)
            .contains("Rent arrears (breach of contract) (section 157)", "Other grounds")
            .doesNotContain("Estate management grounds (section 160)");
        assertThat(payload.getOtherGroundsDescription()).isEqualTo("Another reason");
        assertThat(payload.isHasRentArrearsGround()).isTrue();
    }

    @Test
    @DisplayName("A claim on a secure contract in Wales files only the grounds a secure contract offers, under the "
        + "secure contract categories and codes a legal-rep claim uses, and prints a reason for each estate "
        + "management ground")
    void shouldSaveAndSubmitAWelshSecureContractClaim() throws Exception {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        caseService.createCase(caseReference, PROPERTY_ADDRESS, CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD).build(), LegislativeCountry.WALES, null);
        PcsCaseEntity createdCase = pcsCaseService.loadCase(caseReference);

        CitizenPossessionClaim answers =
            CitizenPossessionClaimCaseService.withCaseCountry(completeClaim(), createdCase);
        answers.setDraftVersion(caseService.loadOrInitialiseDraft(createdCase).getDraftVersion());
        WelshCompliance tenancy = walesTenancy(answers, OccupationLicenceTypeWales.SECURE_CONTRACT);
        answers.getRequiredDocumentsWales().setHasEnergyPerformanceCertificate(VerticalYesNo.NO);
        answers.getRequiredDocumentsWales().setNoEpcReason("Not needed");
        answers.getRequiredDocumentsWales().setHasGasSafetyReport(VerticalYesNo.NO);
        answers.getRequiredDocumentsWales().setNoGasReportReason("The property has no gas supply");
        answers.getRequiredDocumentsWales().setHasElectricalInstallationConditionReport(VerticalYesNo.NO);
        answers.getRequiredDocumentsWales().setNoEicrReason("Not inspected yet");
        answerWalesLandlordQuestions(answers);
        // A standard contract's grounds, left from before the contract type was changed to secure
        answers.setGroundsForPossessionWales(GroundsForPossessionWales.builder()
            .mandatoryGrounds(Set.of(MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181))
            .build());
        answers.setSecureContractGroundsForPossessionWales(SecureContractGroundsForPossessionWales.builder()
            .privateLandlordDiscretionaryGrounds(Set.of(
                PrivateLandlordDiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157,
                PrivateLandlordDiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160))
            .estateManagementGrounds(Set.of(EstateManagementGroundsWales.RESERVE_SUCCESSORS))
            .mandatoryGrounds(Set.of(SecureContractMandatoryGroundsWales.FAILURE_TO_GIVE_UP_POSSESSION_S170,
                                     SecureContractMandatoryGroundsWales.LANDLORD_NOTICE_S186,
                                     SecureContractMandatoryGroundsWales.FAILURE_TO_GIVE_UP_POSSESSION_S191,
                                     SecureContractMandatoryGroundsWales.LANDLORD_NOTICE_S199))
            .build());
        answers.setGroundsReasonsWales(GroundsReasonsWales.builder()
            .secureAntisocialBehaviourSection157Reason("Noise every night")
            .secureReserveSuccessorsReason("A reserve successor")
            .secureFailureToGiveUpPossessionSection170Reason("Did not leave")
            .secureLandlordNoticeSection186Reason("Fixed term ended")
            .secureFailureToGiveUpPossessionSection191Reason("Break notice ignored")
            .secureLandlordNoticeSection199Reason("Break clause used")
            .build());
        caseService.saveDraft(caseReference, answers);

        CitizenPossessionClaim draft = caseService.loadDraft(caseReference).orElseThrow();
        assertThat(draft.getGroundsForPossessionWales()).isNotNull();
        CitizenPossessionClaim applicable = applicableAnswers.of(draft);
        assertThat(applicable.getGroundsForPossessionWales()).isNull();
        assertThat(applicable.getSecureContractGroundsForPossessionWales().getMandatoryGrounds()).hasSize(4);
        assertThat(applicable.hasRentArrearsGround()).isFalse();
        assertThat(validator.validateForSubmit(applicable)).isEmpty();

        submitService.submit(createdCase, draft, applicable);
        entityManager.flush();
        entityManager.clear();

        PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
        assertThat(pcsCase.getTenancyLicence().getType()).isEqualTo(CombinedLicenceType.SECURE_CONTRACT);
        ClaimEntity claim = pcsCase.getClaims().getFirst();
        assertThat(claim.getDueToRentArrears()).isEqualTo(YesOrNo.NO);
        assertThat(claim.getRentArrears()).isNull();
        assertThat(claim.getClaimGrounds())
            .extracting(ClaimGroundEntity::getCategory, ClaimGroundEntity::getCode, ClaimGroundEntity::getReason,
                        ClaimGroundEntity::getIsRentArrears)
            .containsExactlyInAnyOrder(
                tuple(ClaimGroundCategory.WALES_SECURE_DISCRETIONARY, "ANTISOCIAL_BEHAVIOUR_S157",
                      "Noise every night", false),
                tuple(ClaimGroundCategory.WALES_SECURE_DISCRETIONARY, "ESTATE_MANAGEMENT_GROUNDS_S160", null, false),
                tuple(ClaimGroundCategory.WALES_SECURE_ESTATE_MANAGEMENT, "RESERVE_SUCCESSORS", "A reserve successor",
                      false),
                tuple(ClaimGroundCategory.WALES_SECURE_MANDATORY, "FAILURE_TO_GIVE_UP_POSSESSION_S170",
                      "Did not leave", false),
                tuple(ClaimGroundCategory.WALES_SECURE_MANDATORY, "LANDLORD_NOTICE_S186", "Fixed term ended", false),
                tuple(ClaimGroundCategory.WALES_SECURE_MANDATORY, "FAILURE_TO_GIVE_UP_POSSESSION_S191",
                      "Break notice ignored", false),
                tuple(ClaimGroundCategory.WALES_SECURE_MANDATORY, "LANDLORD_NOTICE_S199", "Break clause used",
                      false));

        ClaimFormPayload payload = claimFormPayloadBuilder.build(pcsCase);
        assertThat(payload.getGroundsWithReasons())
            .extracting(ClaimFormGround::getNameAndNumber, ClaimFormGround::getReasonFreeText)
            .containsExactlyInAnyOrder(
                tuple("Antisocial behaviour (breach of contract) (section 157)", "Noise every night"),
                tuple("Estate management grounds (section 160): Reserve successors (ground G)", "A reserve successor"),
                tuple("Failure to give up possession on date specified in contract-holder’s notice (section 170)",
                      "Did not leave"),
                tuple("Landlord’s notice in connection with end of fixed term given (section 186)",
                      "Fixed term ended"),
                tuple("Failure to give up possession on date specified in contract-holder’s break clause notice "
                          + "(section 191)", "Break notice ignored"),
                tuple("Notice given under a landlord’s break clause (section 199)", "Break clause used"));
        assertThat(payload.getGrounds()).extracting(ClaimFormGround::getNameAndNumber)
            .containsExactlyInAnyOrder(
                "Antisocial behaviour (breach of contract) (section 157)",
                "Estate management grounds (section 160): Reserve successors (ground G)",
                "Failure to give up possession on date specified in contract-holder’s notice (section 170)",
                "Landlord’s notice in connection with end of fixed term given (section 186)",
                "Failure to give up possession on date specified in contract-holder’s break clause notice "
                    + "(section 191)",
                "Notice given under a landlord’s break clause (section 199)");
        assertThat(payload.isHasRentArrearsGround()).isFalse();
    }

    @Test
    @DisplayName("A claim on an Other tenancy saves the short list of grounds with a reason for each, files them as "
        + "a legal-rep Other tenancy claim does and prints them on the claim form")
    void shouldSaveAndSubmitAnOtherTenancyClaimWithAReasonForEachGround() throws Exception {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        caseService.createCase(caseReference, PROPERTY_ADDRESS, CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD).build(), LegislativeCountry.ENGLAND, null);
        PcsCaseEntity createdCase = pcsCaseService.loadCase(caseReference);

        CitizenPossessionClaim answers = completeClaim();
        answers.setDraftVersion(caseService.loadOrInitialiseDraft(createdCase).getDraftVersion());
        answers.getTenancyLicenceDetails()
            .setPrivateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.OTHER);
        answers.getTenancyLicenceDetails().setDetailsOfOtherTypeOfTenancyLicence("Company let");
        IntroductoryDemotedOtherGroundsForPossession grounds = IntroductoryDemotedOtherGroundsForPossession.builder()
            .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES)
            .introductoryDemotedOrOtherGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS,
                                                      IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL,
                                                      IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS,
                                                      IntroductoryDemotedOrOtherGrounds.OTHER))
            .build();
        IntroductoryDemotedOtherGroundReason reasons = IntroductoryDemotedOtherGroundReason.builder()
            .antiSocialBehaviourGround("Noise every night")
            .absoluteGrounds("Serious offence")
            .otherGround("Subletting")
            .build();
        answers.setIntroductoryDemotedOrOtherGroundsForPossession(grounds);
        answers.setIntroductoryDemotedOtherGroundReason(reasons);
        caseService.saveDraft(caseReference, answers);

        CitizenPossessionClaim draft = caseService.loadDraft(caseReference).orElseThrow();
        assertThat(draft.getIntroductoryDemotedOrOtherGroundsForPossession()).isEqualTo(grounds);
        assertThat(draft.getIntroductoryDemotedOtherGroundReason()).isEqualTo(reasons);
        CitizenPossessionClaim applicable = applicableAnswers.of(draft);
        assertThat(validator.validateForSubmit(applicable)).isEmpty();

        submitService.submit(createdCase, draft, applicable);
        entityManager.flush();
        entityManager.clear();

        PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
        assertThat(pcsCase.getTenancyLicence().getType()).isEqualTo(CombinedLicenceType.OTHER);
        assertThat(pcsCase.getTenancyLicence().getOtherTypeDetails()).isEqualTo("Company let");
        ClaimEntity claim = pcsCase.getClaims().getFirst();
        assertThat(claim.getDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(claim.getClaimGrounds())
            .extracting(ClaimGroundEntity::getCategory, ClaimGroundEntity::getCode, ClaimGroundEntity::getReason,
                        ClaimGroundEntity::getIsRentArrears)
            .containsExactlyInAnyOrder(
                tuple(ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "RENT_ARREARS", null, true),
                tuple(ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "ANTI_SOCIAL", "Noise every night", false),
                tuple(ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "ABSOLUTE_GROUNDS", "Serious offence", false),
                tuple(ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "OTHER", "Subletting", false));
        assertThat(claim.getRentArrears().getTotalRentArrears()).isEqualByComparingTo("5000.00");

        ClaimFormPayload payload = claimFormPayloadBuilder.build(pcsCase);
        assertThat(payload.isShowGroundsYesNoQuestion()).isTrue();
        assertThat(payload.getHasGroundsYesNo()).isEqualTo("Yes");
        assertThat(payload.getGrounds()).extracting(ClaimFormGround::getNameAndNumber)
            .containsExactlyInAnyOrder("Rent arrears", "Antisocial behaviour", "Absolute grounds", "Other");
        assertThat(payload.getGroundsWithReasons())
            .extracting(ClaimFormGround::getNameAndNumber, ClaimFormGround::getReasonFreeText)
            .containsExactly(tuple("Antisocial behaviour", "Noise every night"));
        assertThat(payload.getWhyClaimingPossessionGrounds())
            .extracting(ClaimFormGround::getNameAndNumber, ClaimFormGround::getReasonFreeText)
            .containsExactly(tuple("Absolute grounds", "Serious offence"), tuple("Other grounds", "Subletting"));
        assertThat(payload.getOtherGroundsDescription()).isNull();
        assertThat(payload.isHasRentArrearsGround()).isTrue();
    }

    @Test
    @DisplayName("A claim on a regulated tenancy saves its own grounds, files them and prints them on the claim form")
    void shouldSaveAndSubmitARegulatedTenancyClaimWithItsOwnGrounds() throws Exception {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        caseService.createCase(caseReference, PROPERTY_ADDRESS, CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD).build(), LegislativeCountry.ENGLAND, null);
        PcsCaseEntity createdCase = pcsCaseService.loadCase(caseReference);

        CitizenPossessionClaim answers = completeClaim();
        answers.setDraftVersion(caseService.loadOrInitialiseDraft(createdCase).getDraftVersion());
        answers.getTenancyLicenceDetails()
            .setPrivateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.REGULATED_TENANCY);
        PrivateLandlordGroundsForPossession grounds = PrivateLandlordGroundsForPossession.builder()
            .regulatedDiscretionaryGrounds(Set.of(PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_1,
                                                  PrivateLandlordRegulatedDiscretionaryGround.OTHERS))
            .regulatedMandatoryGrounds(Set.of(PrivateLandlordRegulatedMandatoryGround.REGULATED_GROUND_13))
            .regulatedOwedRent(VerticalYesNo.YES)
            .regulatedOtherGroundDescription("Another reason")
            .build();
        PrivateLandlordRegulatedGroundReasons reasons = new PrivateLandlordRegulatedGroundReasons();
        reasons.setReasonFor(PrivateLandlordRegulatedGround.REGULATED_GROUND_13, "Let as a holiday home");
        reasons.setReasonFor(PrivateLandlordRegulatedGround.REGULATED_GROUND_1, "Rent unpaid since March");
        answers.setGroundsForPossession(grounds);
        answers.setRegulatedGroundReasons(reasons);
        caseService.saveDraft(caseReference, answers);

        CitizenPossessionClaim draft = caseService.loadDraft(caseReference).orElseThrow();
        assertThat(draft.getGroundsForPossession()).isEqualTo(grounds);
        assertThat(draft.getRegulatedGroundReasons()).isEqualTo(reasons);
        CitizenPossessionClaim applicable = applicableAnswers.of(draft);
        assertThat(validator.validateForSubmit(applicable)).isEmpty();

        submitService.submit(createdCase, draft, applicable);
        entityManager.flush();
        entityManager.clear();

        PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
        assertThat(pcsCase.getTenancyLicence().getType()).isEqualTo(CombinedLicenceType.REGULATED_TENANCY);
        assertThat(pcsCase.getTenancyLicence().getOtherTypeDetails()).isNull();
        ClaimEntity claim = pcsCase.getClaims().getFirst();
        assertThat(claim.getClaimGrounds())
            .extracting(ClaimGroundEntity::getCategory, ClaimGroundEntity::getCode, ClaimGroundEntity::getReason,
                        ClaimGroundEntity::getIsRentArrears)
            .containsExactlyInAnyOrder(
                tuple(ClaimGroundCategory.PRIVATE_LANDLORD_REGULATED_MANDATORY, "REGULATED_GROUND_13",
                      "Let as a holiday home", false),
                tuple(ClaimGroundCategory.PRIVATE_LANDLORD_REGULATED_DISCRETIONARY, "REGULATED_GROUND_1",
                      "Rent unpaid since March", true),
                tuple(ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_OTHER, "OTHER", null, false));
        assertThat(claim.getRentArrears().getTotalRentArrears()).isEqualByComparingTo("5000.00");

        ClaimFormPayload payload = claimFormPayloadBuilder.build(pcsCase);
        assertThat(payload.getGrounds()).extracting(ClaimFormGround::getNameAndNumber)
            .contains("Holiday let (Ground 13)", "Rent arrears or breach of the tenancy (Ground 1)");
        assertThat(payload.getGroundsWithReasons()).extracting(ClaimFormGround::getReasonFreeText)
            .containsExactlyInAnyOrder("Let as a holiday home", "Rent unpaid since March");
        assertThat(payload.isHasRentArrearsGround()).isTrue();
        assertThat(payload.getOtherGroundsDescription()).isEqualTo("Another reason");
        assertThat(payload.isRegulatedTenancy()).isTrue();
        assertThat(payload.getTenancyTypeLabel()).isEqualTo("Regulated tenancy");
        assertThat(jdbcTypeOf(caseReference)).isEqualTo("REGULATED_TENANCY");
    }

    private String jdbcTypeOf(long caseReference) {
        return jdbcTemplate.queryForObject(
            "SELECT t.type FROM tenancy_licence t JOIN pcs_case c ON c.id = t.case_id WHERE c.case_reference = ?",
            String.class, caseReference);
    }

    private static ListValue<Document> requiredDocument(String filename) {
        return ListValue.<Document>builder()
            .value(Document.builder()
                       .url("http://dm-store/documents/" + UUID.randomUUID())
                       .binaryUrl("http://dm-store/documents/" + UUID.randomUUID() + "/binary")
                       .filename(filename)
                       .build())
            .build();
    }

    @Test
    @DisplayName("A claim for a property whose court is not in the pilot is given that court and its region")
    void shouldGiveAClaimOutsideThePilotItsCourtAndRegion() throws Exception {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        AddressUK nonPilotProperty = AddressUK.builder()
            .addressLine1("1 Oxford Road").postTown("Manchester").postCode("M13 9PL").build();
        assertThat(caseService.checkProperty(nonPilotProperty, null))
            .isEqualTo(CitizenPropertyCheck.accepted(LegislativeCountry.ENGLAND));
        caseService.createCase(caseReference, nonPilotProperty, CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD).build(), LegislativeCountry.ENGLAND, null);
        doReturn(List.of(draftObjectMapper.readValue("{\"region_id\": \"4\"}", CourtVenue.class)))
            .when(locationReferenceService).getCourtVenues(List.of(144641));

        CitizenPossessionClaim answers = completeClaim();
        submitService.submit(pcsCaseService.loadCase(caseReference), answers, applicableAnswers.of(answers));
        entityManager.flush();
        entityManager.clear();

        PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
        assertThat(pcsCase.getCaseManagementLocation()).isEqualTo(144641);
        assertThat(pcsCase.getBaseLocation()).isEqualTo(144641);
        assertThat(pcsCase.getRegionId()).isEqualTo(4);
    }

    @Test
    @DisplayName("A case whose claim a citizen submitted can be deleted along with its submission row")
    void shouldDeleteACaseWhoseClaimWasSubmittedByACitizen() throws Exception {
        long caseReference = newDraftCase();
        CitizenPossessionClaim answers = completeClaim();
        submitService.submit(pcsCaseService.loadCase(caseReference), answers, applicableAnswers.of(answers));
        entityManager.flush();
        entityManager.clear();
        UUID claimId = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow()
            .getClaims().getFirst().getId();
        assertThat(submissionRepository.findByClaimId(claimId)).isPresent();
        entityManager.clear();

        pcsCaseService.deleteCase(caseReference);
        entityManager.flush();
        entityManager.clear();

        assertThat(pcsCaseRepository.findByCaseReference(caseReference)).isEmpty();
        assertThat(submissionRepository.findByClaimId(claimId)).isEmpty();
    }

}
