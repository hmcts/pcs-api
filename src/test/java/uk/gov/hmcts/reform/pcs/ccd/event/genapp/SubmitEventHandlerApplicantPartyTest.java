package uk.gov.hmcts.reform.pcs.ccd.event.genapp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.XuiGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.GenAppRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.OrganisationRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppDocumentGenerator;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppFeeCalculator;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppService;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppVisibilityService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.exception.OrganisationDetailsException;
import uk.gov.hmcts.reform.pcs.feesandpay.service.PaymentService;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;
import static uk.gov.hmcts.reform.pcs.ccd.event.genapp.SubmitEventHandler.NOT_REPRESENTING_APPLICANT;

/**
 * A legal representative may name, as a general application's applicant, only a party their organisation
 * represents. A claimant solicitor's organisation is held on the claimant party itself; a defendant
 * solicitor is linked to the defendant through claim_party_organisation, by notice of change.
 */
@ExtendWith(MockitoExtension.class)
class SubmitEventHandlerApplicantPartyTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final String CLAIMANT_ORG = "claimant-org";
    private static final String DEFENDANT_ORG = "defendant-org";

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private PartyService partyService;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private GenAppService genAppService;
    @Mock
    private GenAppRepository genAppRepository;
    @Mock
    private GenAppDocumentGenerator genAppDocumentGenerator;
    @Mock
    private GenAppFeeCalculator genAppFeeCalculator;
    @Mock
    private OrganisationRepository organisationRepository;
    @Mock
    private ConfirmationScreenFactory confirmationScreenFactory;
    @Mock
    private PaymentService paymentService;
    @Mock
    private SchedulerClient schedulerClient;
    @Mock
    private NotificationService notificationService;
    @Mock
    private GenAppWaTaskService genAppWaTaskService;
    @Mock
    private ObjectMapper objectMapper;
    @Mock
    private OrganisationService organisationService;
    @Mock
    private PcsCaseEntity pcsCaseEntity;

    private SubmitEventHandler underTest;

    private PartyEntity claimant;
    private PartyEntity defendant;

    @BeforeEach
    void setUp() {
        underTest = new SubmitEventHandler(pcsCaseService, partyService, securityContextService, genAppService,
                                           genAppRepository, genAppDocumentGenerator, genAppFeeCalculator,
                                           organisationRepository, confirmationScreenFactory,
                                           paymentService, schedulerClient, notificationService,
                                           genAppWaTaskService, objectMapper, organisationService,
                                           new GenAppVisibilityService(organisationRepository)
        );

        claimant = PartyEntity.builder().id(UUID.randomUUID()).organisationId(CLAIMANT_ORG).build();
        defendant = PartyEntity.builder().id(UUID.randomUUID()).build();

        lenient().when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        lenient().when(pcsCaseEntity.getParties()).thenReturn(Set.of(claimant, defendant));
        // A professional user, not a citizen
        lenient().when(securityContextService.getCurrentUserId()).thenReturn(UUID.randomUUID().toString());
        lenient().when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().name("A Solicitor").roles(List.of("caseworker-pcs-solicitor")).build());
        lenient().when(partyService.getPartyEntityById(claimant.getId(), CASE_REFERENCE)).thenReturn(claimant);
        lenient().when(partyService.getPartyEntityById(defendant.getId(), CASE_REFERENCE)).thenReturn(defendant);

        // Lenient defaults, so that without the check a submit runs to the end and a refusal test fails on its
        // assertion rather than on a missing stub
        lenient().when(genAppFeeCalculator.getApplicationFeeDetails(any())).thenReturn(Optional.empty());
        GenAppEntity createdGenApp = mock(GenAppEntity.class, withSettings().strictness(Strictness.LENIENT));
        lenient().when(genAppService.createGenAppEntity(any(GenAppRequest.class), any(), any(), any()))
            .thenReturn(createdGenApp);
        lenient().when(confirmationScreenFactory.buildConfirmationScreenResponse(any(), anyLong(), any()))
            .thenReturn(SubmitResponse.<State>builder().build());
    }

    @Test
    void shouldLetAClaimantLegalRepNameTheirOwnClaimantAsTheApplicant() {
        // Given
        legalRepOf(CLAIMANT_ORG);
        XuiGenAppRequest genAppRequest = applicationNaming(claimant);

        // When
        SubmitResponse<State> response = underTest.submit(eventPayload(genAppRequest));

        // Then
        assertThat(response.getErrors()).isNullOrEmpty();
        verify(genAppService).createGenAppEntity(eq(genAppRequest), eq(pcsCaseEntity), eq(claimant),
                                                 any(GenAppState.class));
    }

    @Test
    void shouldRefuseAClaimantLegalRepNamingADefendantAsTheApplicant() {
        // Given
        legalRepOf(CLAIMANT_ORG);

        // When
        SubmitResponse<State> response = underTest.submit(eventPayload(applicationNaming(defendant)));

        // Then
        assertThat(response.getErrors()).containsExactly(NOT_REPRESENTING_APPLICANT);
        verifyNoInteractions(genAppService);
    }

    @Test
    void shouldLetADefendantLegalRepAfterNoticeOfChangeNameTheirDefendantAsTheApplicant() {
        // Given
        legalRepOf(DEFENDANT_ORG);
        lenient().when(organisationRepository.isOrganisationLinkedToPartyAndActive(DEFENDANT_ORG, defendant.getId()))
            .thenReturn(true);
        XuiGenAppRequest genAppRequest = applicationNaming(defendant);

        // When
        SubmitResponse<State> response = underTest.submit(eventPayload(genAppRequest));

        // Then
        assertThat(response.getErrors()).isNullOrEmpty();
        verify(genAppService).createGenAppEntity(eq(genAppRequest), eq(pcsCaseEntity), eq(defendant),
                                                 any(GenAppState.class));
    }

    @Test
    void shouldRefuseADefendantLegalRepNamingTheClaimantAsTheApplicant() {
        // Given
        legalRepOf(DEFENDANT_ORG);

        // When
        SubmitResponse<State> response = underTest.submit(eventPayload(applicationNaming(claimant)));

        // Then
        assertThat(response.getErrors()).containsExactly(NOT_REPRESENTING_APPLICANT);
        verifyNoInteractions(genAppService);
    }

    @Test
    void shouldRefuseAUserWithNoOrganisationNamingAPartyWithNoOrganisationAsTheApplicant() {
        // Given
        legalRepOf(null);

        // When
        SubmitResponse<State> response = underTest.submit(eventPayload(applicationNaming(defendant)));

        // Then
        assertThat(response.getErrors()).containsExactly(NOT_REPRESENTING_APPLICANT);
        verifyNoInteractions(genAppService);
    }

    @Test
    void shouldRefuseALegalRepNamingARemovedPartyTheyRepresentAsTheApplicant() {
        // Given
        legalRepOf(CLAIMANT_ORG);
        claimant.setRemoved(true);

        // When
        SubmitResponse<State> response = underTest.submit(eventPayload(applicationNaming(claimant)));

        // Then
        assertThat(response.getErrors()).containsExactly(NOT_REPRESENTING_APPLICANT);
        verifyNoInteractions(genAppService);
    }

    @Test
    void shouldRaiseAnOrganisationLookupFailureRatherThanRefuseAccess() {
        // Given
        OrganisationDetailsException outage = new OrganisationDetailsException("rd-professional unavailable",
                                                                               new RuntimeException("timeout"));
        when(organisationService.requireOrganisationIdForCurrentUser()).thenThrow(outage);

        // When
        Throwable thrown = catchThrowable(() -> underTest.submit(eventPayload(applicationNaming(claimant))));

        // Then
        assertThat(thrown).isSameAs(outage);
        verifyNoInteractions(genAppService);
    }

    @Test
    void shouldRaiseAnOrganisationLookupFailureForTheRepresentedPartyRouteToo() {
        // Given
        OrganisationDetailsException outage = new OrganisationDetailsException("rd-professional unavailable",
                                                                               new RuntimeException("timeout"));
        when(organisationService.requireOrganisationIdForCurrentUser()).thenThrow(outage);
        PCSCase caseData = PCSCase.builder()
            .currentRepresentedPartyId(defendant.getId().toString())
            .xuiGenAppRequest(XuiGenAppRequest.builder().applicationType(GenAppType.ADJOURN).build())
            .build();

        // When
        Throwable thrown = catchThrowable(() -> underTest.submit(new EventPayload<>(CASE_REFERENCE, caseData, null)));

        // Then
        assertThat(thrown).isSameAs(outage);
        verifyNoInteractions(genAppService);
    }

    private void legalRepOf(String organisationId) {
        lenient().when(organisationService.requireOrganisationIdForCurrentUser()).thenReturn(organisationId);
    }

    private static XuiGenAppRequest applicationNaming(PartyEntity applicant) {
        return XuiGenAppRequest.builder()
            .applicationType(GenAppType.ADJOURN)
            .applicantPartyId(applicant.getId().toString())
            .build();
    }

    private static EventPayload<PCSCase, State> eventPayload(XuiGenAppRequest genAppRequest) {
        return new EventPayload<>(CASE_REFERENCE, PCSCase.builder().xuiGenAppRequest(genAppRequest).build(), null);
    }
}
