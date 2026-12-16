package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableSet;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.ConfigBuilderImpl;
import uk.gov.hmcts.ccd.sdk.ResolvedCCDConfig;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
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
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.reform.payments.response.PaymentServiceResponse;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.UploadedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.documentupload.DocumentUploadDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.CitizenGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.XuiGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.event.citizen.UploadDocuments;
import uk.gov.hmcts.reform.pcs.ccd.event.genapp.GenAppWaTaskService;
import uk.gov.hmcts.reform.pcs.ccd.event.genapp.MakeAnApplication;
import uk.gov.hmcts.reform.pcs.ccd.repository.CcdCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.retention.PcsRetainAndDisposePolicy;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppDocumentGenerator;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;
import uk.gov.hmcts.reform.pcs.feesandpay.event.ClaimIssuePayment;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeService;
import uk.gov.hmcts.reform.pcs.feesandpay.service.PaymentService;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE;

@PcsCcdEventTest
@Transactional
@DisplayName("Citizen private landlord claimant: make an application and upload additional documents")
class CitizenClaimantApplicationIT extends AbstractPostgresContainerIT {

    private static final String CLAIMANT_ID = UUID.randomUUID().toString();
    private static final String COMPLETE_CLAIM_JSON = "/citizenclaim/complete-citizen-possession-claim.json";
    private static final AddressUK PROPERTY_ADDRESS = AddressUK.builder()
        .addressLine1("1 Test Street").postTown("London").postCode("SW1A 1AA").build();

    @Autowired
    private CitizenPossessionClaimCaseService caseService;
    @Autowired
    private CitizenMakePossessionClaim citizenMakePossessionClaim;
    @Autowired
    private MakeAnApplication makeAnApplication;
    @Autowired
    private UploadDocuments uploadDocuments;
    @Autowired
    private PcsCaseRepository pcsCaseRepository;
    @Autowired
    private PartyService partyService;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    @Qualifier("draftCaseDataObjectMapper")
    private ObjectMapper draftObjectMapper;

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
    private GenAppDocumentGenerator genAppDocumentGenerator;
    @Autowired
    private GenAppWaTaskService genAppWaTaskService;
    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private NotificationService notificationService;
    @Autowired
    private ClaimIssuePayment claimIssuePayment;
    @Autowired
    private CcdCaseRepository ccdCaseRepository;
    @Autowired
    private PcsRetainAndDisposePolicy retainAndDisposePolicy;
    @Autowired
    private DocumentRepository documentRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        UserInfo citizen = UserInfo.builder().uid(CLAIMANT_ID).roles(List.of("citizen")).build();
        doReturn(citizen).when(securityContextService).getCurrentUserDetails();
        doReturn(events.registerActor("Lee", "Landlord", "citizen").authorisation())
            .when(securityContextService).getCurrentUserAuthToken();
        doReturn(CLAIMANT_ID).when(securityContextService).getCurrentUserId();
        doAnswer(invocation -> invocation.getArgument(0)).when(securityContextService).toUserId(anyString());
        doReturn(FeeDetails.builder().code("FEE0001").version(1).feeAmount(new BigDecimal("100.00")).build())
            .when(feeService).getFee(any());
        doNothing().when(genAppDocumentGenerator).createSubmissionDocument(anyLong(), any());
        doNothing().when(genAppWaTaskService).createReviewGenAppTask(anyLong(), any());
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM);
    }

    @Test
    @DisplayName("The citizen who made the claim makes an application as the claimant once it is issued")
    void shouldMakeAnApplicationAsTheClaimant() throws Exception {
        long caseReference = issuedCitizenClaim();
        Event<PCSCase, UserRole, State> event = configuredEvent(makeAnApplication, EventId.makeAnApplication);

        PCSCase started = event.getStartHandler().start(new EventPayload<>(
            caseReference, PCSCase.builder().xuiGenAppRequest(XuiGenAppRequest.builder().build()).build(), null));
        assertThat(started.getXuiGenAppRequest().getShowHwfScreens()).isEqualTo(VerticalYesNo.YES);

        SubmitResponse<State> submitted = event.getSubmitHandler().submit(new EventPayload<>(
            caseReference, PCSCase.builder().citizenGenAppRequest(adjournRequest()).build(), null));
        entityManager.flush();
        entityManager.clear();

        assertThat(submitted.getErrors()).isNullOrEmpty();
        GenAppEntity genApp = loadCase(caseReference).getGenApps().stream().findFirst().orElseThrow();
        assertThat(genApp.getParty().getIdamId()).isEqualTo(CLAIMANT_ID);
        assertThat(partyService.getPartyRole(genApp.getParty())).isEqualTo(PartyRole.CLAIMANT);
        verify(genAppDocumentGenerator).createSubmissionDocument(anyLong(), any());
        verify(genAppWaTaskService).createReviewGenAppTask(anyLong(), any());
    }

    @Test
    @DisplayName("The citizen who made the claim uploads additional documents to their application")
    void shouldUploadAdditionalDocumentsAsTheClaimant() throws Exception {
        long caseReference = issuedCitizenClaim();
        configuredEvent(makeAnApplication, EventId.makeAnApplication).getSubmitHandler().submit(new EventPayload<>(
            caseReference, PCSCase.builder().citizenGenAppRequest(adjournRequest()).build(), null));
        entityManager.flush();
        entityManager.clear();
        UUID genAppId = loadCase(caseReference).getGenApps().stream().findFirst().orElseThrow().getId();
        Event<PCSCase, UserRole, State> event = configuredEvent(uploadDocuments, EventId.uploadDocuments);

        PCSCase started = event.getStartHandler()
            .start(new EventPayload<>(caseReference, PCSCase.builder().build(), null));
        assertThat(started.getDocumentUploadDetails().getShowRelatedApplicationsPage()).isEqualTo(YesOrNo.YES);
        assertThat(started.getDocumentUploadDetails().getRelatedApplicationOptions())
            .extracting(option -> option.getValue().getGenAppId())
            .containsExactly(genAppId.toString());

        PCSCase upload = PCSCase.builder()
            .documentUploadDetails(DocumentUploadDetails.builder()
                                       .selectedRelatedApplicationId(genAppId.toString())
                                       .build())
            .uploadedAdditionalDocuments(List.of(ListValue.<UploadedDocument>builder()
                .id("1")
                .value(UploadedDocument.builder()
                           .document(Document.builder()
                                         .url("http://dm-store/documents/" + UUID.randomUUID())
                                         .binaryUrl("http://dm-store/documents/binary")
                                         .filename("rent-statement.pdf")
                                         .build())
                           .build())
                .build()))
            .build();
        SubmitResponse<State> submitted = event.getSubmitHandler()
            .submit(new EventPayload<>(caseReference, upload, null));
        entityManager.flush();
        entityManager.clear();

        assertThat(submitted.getErrors()).isNullOrEmpty();
        List<DocumentEntity> uploaded = loadCase(caseReference).getDocuments().stream()
            .filter(document -> document.getGeneralApplication() != null)
            .toList();
        assertThat(uploaded).singleElement().satisfies(document -> {
            assertThat(document.getParty().getIdamId()).isEqualTo(CLAIMANT_ID);
            assertThat(document.getGeneralApplication().getId()).isEqualTo(genAppId);
        });
    }

    @Test
    @DisplayName("The citizen who made the claim makes an application while the claim awaits its fee, "
        + "which leaves the claim awaiting its fee")
    void shouldMakeAnApplicationWhileTheClaimAwaitsPayment() throws Exception {
        long caseReference = claimAwaitingPayment();
        Event<PCSCase, UserRole, State> event = configuredEvent(makeAnApplication, EventId.makeAnApplication);
        assertThat(event.getPreState()).contains(State.PENDING_CASE_ISSUED);

        event.getStartHandler().start(new EventPayload<>(
            caseReference, PCSCase.builder().xuiGenAppRequest(XuiGenAppRequest.builder().build()).build(), null));
        SubmitResponse<State> submitted = event.getSubmitHandler().submit(new EventPayload<>(
            caseReference, PCSCase.builder().citizenGenAppRequest(adjournRequest()).build(), null));
        entityManager.flush();
        entityManager.clear();

        assertThat(submitted.getErrors()).isNullOrEmpty();
        assertThat(submitted.getState()).isNull();
        GenAppEntity genApp = loadCase(caseReference).getGenApps().stream().findFirst().orElseThrow();
        assertThat(genApp.getParty().getIdamId()).isEqualTo(CLAIMANT_ID);
        assertThat(partyService.getPartyRole(genApp.getParty())).isEqualTo(PartyRole.CLAIMANT);
        assertThat(loadCase(caseReference).getClaims().getFirst().getClaimIssuedDate()).isNull();
    }

    @Test
    @DisplayName("The citizen who made the claim uploads additional documents while the claim awaits its fee")
    void shouldUploadAdditionalDocumentsWhileTheClaimAwaitsPayment() throws Exception {
        long caseReference = claimAwaitingPayment();
        Event<PCSCase, UserRole, State> event = configuredEvent(uploadDocuments, EventId.uploadDocuments);
        assertThat(event.getPreState()).contains(State.PENDING_CASE_ISSUED);

        PCSCase started = event.getStartHandler()
            .start(new EventPayload<>(caseReference, PCSCase.builder().build(), null));
        assertThat(started.getDocumentUploadDetails().getShowRelatedApplicationsPage()).isEqualTo(YesOrNo.NO);
        String documentUrl = "http://dm-store/documents/" + UUID.randomUUID();
        PCSCase upload = PCSCase.builder()
            .documentUploadDetails(DocumentUploadDetails.builder().build())
            .uploadedAdditionalDocuments(List.of(ListValue.<UploadedDocument>builder()
                .id("1")
                .value(UploadedDocument.builder()
                           .document(Document.builder()
                                         .url(documentUrl)
                                         .binaryUrl("http://dm-store/documents/binary")
                                         .filename("tenancy-agreement.pdf")
                                         .build())
                           .build())
                .build()))
            .build();
        SubmitResponse<State> submitted = event.getSubmitHandler()
            .submit(new EventPayload<>(caseReference, upload, null));
        entityManager.flush();
        entityManager.clear();

        assertThat(submitted.getErrors()).isNullOrEmpty();
        assertThat(submitted.getState()).isNull();
        assertThat(loadCase(caseReference).getDocuments())
            .filteredOn(document -> documentUrl.equals(document.getUrl()))
            .singleElement()
            .satisfies(document -> assertThat(document.getParty().getIdamId()).isEqualTo(CLAIMANT_ID));
    }

    @Test
    @DisplayName("The citizen who made the claim cannot start either event while the private landlord journey is off")
    void shouldRefuseTheClaimantWhileThePrivateLandlordJourneyIsOff() throws Exception {
        long caseReference = issuedCitizenClaim();
        doReturn(false).when(featureToggleService).isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM);

        Event<PCSCase, UserRole, State> application = configuredEvent(makeAnApplication, EventId.makeAnApplication);
        assertThatThrownBy(() -> application.getStartHandler().start(new EventPayload<>(
            caseReference, PCSCase.builder().xuiGenAppRequest(XuiGenAppRequest.builder().build()).build(), null)))
            .isInstanceOf(CaseAccessException.class)
            .hasMessage(SERVICE_NOT_AVAILABLE);
        Event<PCSCase, UserRole, State> upload = configuredEvent(uploadDocuments, EventId.uploadDocuments);
        assertThatThrownBy(() -> upload.getStartHandler()
            .start(new EventPayload<>(caseReference, PCSCase.builder().build(), null)))
            .isInstanceOf(CaseAccessException.class)
            .hasMessage(SERVICE_NOT_AVAILABLE);
    }

    @Test
    @DisplayName("Both events are granted to the citizen role and not to the case creator a legal representative holds")
    void shouldGrantTheEventsToTheCitizenRoleOnly() {
        for (Event<PCSCase, UserRole, State> event : List.of(
            configuredEvent(makeAnApplication, EventId.makeAnApplication),
            configuredEvent(uploadDocuments, EventId.uploadDocuments))) {
            assertThat(event.getGrants().asMap()).containsKey(UserRole.CITIZEN)
                .doesNotContainKeys(UserRole.CREATOR, UserRole.CLAIMANT_SOLICITOR, UserRole.GA_CLAIMANT_SOLICITOR,
                                    UserRole.PCS_SOLICITOR);
        }
    }

    @Test
    @DisplayName("An application made while the claim awaits its fee gets its caseworker tasks once it is issued")
    void shouldHoldBackTheApplicationTasksUntilTheClaimIsIssued() throws Exception {
        long caseReference = claimAwaitingPayment();
        events.seedCase(State.PENDING_CASE_ISSUED, PCSCase.builder().build()).reference(caseReference).insert();
        attachSubmissionDocumentWhenGenerated();

        SubmitResponse<State> submitted = configuredEvent(makeAnApplication, EventId.makeAnApplication)
            .getSubmitHandler().submit(new EventPayload<>(
                caseReference, PCSCase.builder().citizenGenAppRequest(adjournRequest()).build(), null));
        entityManager.flush();
        entityManager.clear();

        assertThat(submitted.getErrors()).isNullOrEmpty();
        GenAppEntity genApp = loadCase(caseReference).getGenApps().stream().findFirst().orElseThrow();
        assertThat(genApp.getSubmissionDocument()).isNotNull();
        verify(notificationService).sendGenAppReceivedEmail(any());
        verify(genAppWaTaskService, never()).createReviewGenAppTask(anyLong(), any());
        verify(genAppWaTaskService, never()).createTranslationTaskForGenApp(any());

        claimIssuePayment.issueClaim(caseReference);
        entityManager.flush();
        entityManager.clear();
        claimIssuePayment.issueClaim(caseReference);
        entityManager.flush();
        entityManager.clear();

        verify(genAppWaTaskService, times(1)).createReviewGenAppTask(
            eq(caseReference), argThat(application -> application.getId().equals(genApp.getId())));
        verify(genAppWaTaskService, times(1)).createTranslationTaskForGenApp(
            argThat(application -> application.getId().equals(genApp.getId())));
    }

    @Test
    @DisplayName("An expired unissued claim with an application, its form and its fee payment is discarded whole")
    void shouldDiscardAnExpiredUnissuedClaimWithAnApplication() throws Exception {
        long caseReference = claimAwaitingPayment();
        events.seedCase(State.PENDING_CASE_ISSUED, PCSCase.builder().build()).reference(caseReference).insert();
        attachSubmissionDocumentWhenGenerated();
        configuredEvent(makeAnApplication, EventId.makeAnApplication).getSubmitHandler().submit(new EventPayload<>(
            caseReference, PCSCase.builder().citizenGenAppRequest(adjournRequest()).build(), null));
        entityManager.flush();
        entityManager.clear();
        PcsCaseEntity pcsCase = loadCase(caseReference);
        final UUID caseId = pcsCase.getId();
        GenAppEntity genApp = pcsCase.getGenApps().stream().findFirst().orElseThrow();
        UUID genAppId = genApp.getId();
        final Integer sotId = jdbcTemplate.queryForObject(
            "SELECT sot_id FROM general_application WHERE id = ?", Integer.class, genAppId);
        assertThat(count("""
            SELECT count(*) FROM general_application ga
            JOIN document d ON d.id = ga.submission_document_id
            WHERE ga.id = ? AND d.case_id = ga.case_id AND d.general_application_id = ga.id
            """, genAppId)).isOne();
        jdbcTemplate.update("""
            INSERT INTO fee_payment (party_id, request_date, payment_callback_handler_type, status,
                                     possession_claim_id, related_entity_id)
            VALUES (?, now(), 'GEN_APP_ISSUE', 'PAID', ?, ?)
            """, genApp.getParty().getId(), pcsCase.getClaims().getFirst().getId(), genAppId);
        jdbcTemplate.update("UPDATE ccd.case_data SET last_state_modified_date = now() - interval '40 days' "
                                + "WHERE reference = ?", caseReference);
        entityManager.clear();

        assertThat(ccdCaseRepository.findExpiredDraftCases(30, 1000)).contains(caseReference);
        retainAndDisposePolicy.dispose(caseReference);
        entityManager.flush();
        entityManager.clear();

        assertThat(pcsCaseRepository.findByCaseReference(caseReference)).isEmpty();
        assertThat(count("SELECT count(*) FROM general_application WHERE case_id = ?", caseId)).isZero();
        assertThat(count("SELECT count(*) FROM document WHERE case_id = ? OR general_application_id = ?",
                         caseId, genAppId)).isZero();
        assertThat(count("SELECT count(*) FROM fee_payment WHERE related_entity_id = ?", genAppId)).isZero();
        assertThat(count("SELECT count(*) FROM statement_of_truth WHERE id = ?", sotId)).isZero();
    }

    private void attachSubmissionDocumentWhenGenerated() {
        doAnswer(invocation -> {
            GenAppEntity genApp = invocation.getArgument(1);
            DocumentEntity submissionDocument = documentRepository.save(DocumentEntity.builder()
                .pcsCase(genApp.getPcsCase())
                .generalApplication(genApp)
                .url("http://dm-store/documents/" + UUID.randomUUID())
                .fileName("General Application.pdf")
                .categoryId(CaseFileCategory.APPLICATIONS.getId())
                .type(DocumentType.GENERAL_APPLICATION)
                .build());
            genApp.setSubmissionDocument(submissionDocument);
            return null;
        }).when(genAppDocumentGenerator).createSubmissionDocument(anyLong(), any());
    }

    private int count(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Integer.class, args);
    }

    private static CitizenGenAppRequest adjournRequest() {
        return CitizenGenAppRequest.builder()
            .applicationType(GenAppType.ADJOURN)
            .within14Days(VerticalYesNo.NO)
            .otherPartiesAgreed(VerticalYesNo.YES)
            .withoutNotice(VerticalYesNo.NO)
            .hasSupportingDocuments(VerticalYesNo.NO)
            .languageUsed(LanguageUsed.ENGLISH)
            .sotAccepted(VerticalYesNo.YES)
            .sotFullName("Lee Landlord")
            .build();
    }

    /** A citizen claim submitted with Help with Fees, which issues it straight away. */
    private long issuedCitizenClaim() throws Exception {
        return submittedCitizenClaim(CitizenClaimHelpWithFees.builder()
                                         .needHwf(VerticalYesNo.YES)
                                         .appliedForHwf(VerticalYesNo.YES)
                                         .hwfReference("HWF-A1B-23C")
                                         .build(), State.CASE_ISSUED);
    }

    /** A citizen claim submitted without Help with Fees, which waits for its fee to be paid. */
    private long claimAwaitingPayment() throws Exception {
        PaymentServiceResponse serviceRequest = new PaymentServiceResponse();
        serviceRequest.setServiceRequestReference("2026-1762441234567");
        doReturn(serviceRequest).when(paymentService).createServiceRequest(any());
        return submittedCitizenClaim(CitizenClaimHelpWithFees.builder().needHwf(VerticalYesNo.NO).build(),
                                     State.PENDING_CASE_ISSUED);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private long submittedCitizenClaim(CitizenClaimHelpWithFees helpWithFees, State expectedState)
        throws Exception {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        caseService.createCase(caseReference, PROPERTY_ADDRESS, CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD).build(), LegislativeCountry.ENGLAND, null);
        Event<PCSCase, UserRole, State> event = configuredEvent(citizenMakePossessionClaim,
                                                                EventId.citizenMakePossessionClaim);

        CitizenPossessionClaim answers = completeClaim();
        answers.setDraftVersion(caseService.loadOrInitialiseDraft(loadCase(caseReference)).getDraftVersion());
        answers.setHelpWithFees(helpWithFees);
        MidEvent midEvent = event.getFields().getPagesToMidEvent().values().iterator().next();
        AboutToStartOrSubmitResponse<PCSCase, State> saved = (AboutToStartOrSubmitResponse<PCSCase, State>)
            midEvent.handle(CaseDetails.<PCSCase, State>builder()
                                .id(caseReference)
                                .data(PCSCase.builder().citizenPossessionClaim(answers).build())
                                .build(), null);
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
        assertThat(submitted.getState()).isEqualTo(expectedState);
        return caseReference;
    }

    private PcsCaseEntity loadCase(long caseReference) {
        return pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
    }

    private CitizenPossessionClaim completeClaim() throws Exception {
        try (InputStream json = getClass().getResourceAsStream(COMPLETE_CLAIM_JSON)) {
            return draftObjectMapper.readValue(json, PCSCase.class).getCitizenPossessionClaim();
        }
    }

    private static Event<PCSCase, UserRole, State> configuredEvent(CCDConfig<PCSCase, State, UserRole> config,
                                                                   EventId eventId) {
        ConfigBuilderImpl<PCSCase, State, UserRole> configBuilder = new ConfigBuilderImpl<>(
            new ResolvedCCDConfig<>(PCSCase.class, State.class, UserRole.class, Map.of(), ImmutableSet.of()));
        config.configureDecentralised(configBuilder);
        return configBuilder.build().getEvents().get(eventId.name());
    }
}
