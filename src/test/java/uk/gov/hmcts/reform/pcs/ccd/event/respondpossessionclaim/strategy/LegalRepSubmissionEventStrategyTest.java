package uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.strategy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.RespondToClaimCallbackError;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.YesNoNotSure;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimType;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantResponses;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.PossessionClaimResponse;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.OrganisationRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.CounterClaimSubmitConfirmationService;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.RespondPossessionClaimSubmitPersistenceResult;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.RespondPossessionClaimSubmitService;
import uk.gov.hmcts.reform.pcs.ccd.util.SelectedPartyRetriever;
import uk.gov.hmcts.reform.pcs.exception.DraftNotFoundException;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.model.JourneyType;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.respondPossessionClaim;

@ExtendWith(MockitoExtension.class)
class LegalRepSubmissionEventStrategyTest {

    private static final long CASE_REFERENCE = 1234567890L;
    private static final String USER_ID = UUID.randomUUID().toString();
    private static final UUID REPRESENTED_PARTY_ID = UUID.randomUUID();
    private static final String HWF_REFERENCE_NUMBER = "myHwfReferenceNumber";

    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private SelectedPartyRetriever selectedPartyRetriever;
    @Mock
    private PartyService partyService;
    @Mock
    private OrganisationRepository organisationRepository;
    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private SubmitResponseFactory submitResponseFactory;
    @Mock
    private EventPayload<PCSCase, State> eventPayload;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private RespondPossessionClaimSubmitService respondPossessionClaimSubmitService;
    @Mock
    private CounterClaimSubmitConfirmationService counterClaimSubmitConfirmationService;
    @Mock
    private NotificationService notificationService;

    private LegalRepSubmissionEventStrategy underTest;
    @Mock
    private OrganisationService organisationService;


    @BeforeEach
    void setUp() {
        underTest = new LegalRepSubmissionEventStrategy(
            draftCaseDataService,
            selectedPartyRetriever,
            submitResponseFactory,
            partyService,
            organisationRepository,
            pcsCaseService,
            respondPossessionClaimSubmitService,
            counterClaimSubmitConfirmationService,
            securityContextService,
            organisationService,
            notificationService
        );
    }

    @Test
    void shouldSubmitLegalRepresentativeDraftForSelectedParty() {
        // given
        CounterClaimEntity counterClaimEntity = CounterClaimEntity.builder()
            .claimType(CounterClaimType.SOMETHING_ELSE)
            .party(PartyEntity.builder()
                       .id(REPRESENTED_PARTY_ID)
                       .build())
            .build();

        setupHappyPath(counterClaimEntity);
        // when
        SubmitResponse<State> result = underTest.process(eventPayload);

        // then
        assertThat(result.getErrors()).isNullOrEmpty();
        verify(respondPossessionClaimSubmitService).persistFinalSubmit(
            anyLong(), any(), any(), any());
        verify(counterClaimSubmitConfirmationService)
            .buildSubmitResponse(anyLong(), any(), any());
    }

    @Test
    void sendsNoPaymentRequiredNotification() {
        // given
        CounterClaimEntity counterClaimEntity = CounterClaimEntity.builder()
            .claimType(CounterClaimType.SOMETHING_ELSE)
            .status(PENDING_COUNTER_CLAIM_ISSUED)
            .party(PartyEntity.builder()
                       .id(REPRESENTED_PARTY_ID)
                       .build())
            .hwfReferenceNumber(HWF_REFERENCE_NUMBER)
            .build();

        setupHappyPath(counterClaimEntity);

        // when
        SubmitResponse<State> result = underTest.process(eventPayload);

        // then
        assertThat(result.getErrors()).isNullOrEmpty();
        verify(respondPossessionClaimSubmitService).persistFinalSubmit(
            anyLong(), any(), any(), any());
        verify(counterClaimSubmitConfirmationService)
            .buildSubmitResponse(anyLong(), any(), any());
        verify(notificationService)
            .sendDefendantResponseConfirmationToLegalRepresentativeNoPaymentRequired(any(), any(), any());
    }

    @Test
    void sendsPaymentRequiredNotification() {
        // given
        CounterClaimEntity counterClaimEntity = CounterClaimEntity.builder()
            .claimType(CounterClaimType.SOMETHING_ELSE)
            .party(PartyEntity.builder()
                       .id(REPRESENTED_PARTY_ID)
                       .build())
            .status(PENDING_COUNTER_CLAIM_ISSUED)
            .build();

        setupHappyPath(counterClaimEntity);

        // when
        SubmitResponse<State> result = underTest.process(eventPayload);

        // then
        assertThat(result.getErrors()).isNullOrEmpty();
        verify(respondPossessionClaimSubmitService).persistFinalSubmit(
            anyLong(), any(), any(), any());
        verify(counterClaimSubmitConfirmationService)
            .buildSubmitResponse(anyLong(), any(), any());
        verify(notificationService)
            .sendDefendantResponseConfirmationToLegalRepresentativePaymentRequired(any(), any(), any());
    }

    @ParameterizedTest
    @EnumSource(value = CounterClaimState.class, names = {"PENDING_REVIEW", "COUNTER_CLAIM_ISSUED"})
    void counterclaimInWrongState_notificationNotSent(CounterClaimState counterClaimState) {
        // given
        CounterClaimEntity counterClaimEntity = CounterClaimEntity.builder()
            .claimType(CounterClaimType.SOMETHING_ELSE)
            .party(PartyEntity.builder()
                       .id(REPRESENTED_PARTY_ID)
                       .build())
            .status(counterClaimState)
            .build();

        setupHappyPath(counterClaimEntity);
        // when
        SubmitResponse<State> result = underTest.process(eventPayload);

        // then
        assertThat(result.getErrors()).isNullOrEmpty();
        verify(respondPossessionClaimSubmitService).persistFinalSubmit(
            anyLong(), any(), any(), any());
        verify(counterClaimSubmitConfirmationService)
            .buildSubmitResponse(anyLong(), any(), any());
        verify(notificationService, never())
            .sendDefendantResponseConfirmationToLegalRepresentativePaymentRequired(any(), any(), any());
        verify(notificationService, never())
            .sendDefendantResponseConfirmationToLegalRepresentativeNoPaymentRequired(any(), any(), any());
    }

    private void setupHappyPath(CounterClaimEntity counterClaimEntity) {
        // given
        PcsCaseEntity pcsCaseEntity = pcsCaseEntity(REPRESENTED_PARTY_ID);
        pcsCaseEntity.setCounterClaims(List.of(counterClaimEntity));

        String organisationId = "org";

        PartyEntity representedParty = PartyEntity.builder().id(REPRESENTED_PARTY_ID).build();

        DefendantResponses responses = DefendantResponses.builder()
            .tenancyTypeConfirmation(YesNoNotSure.YES)
            .build();

        PossessionClaimResponse possessionClaimResponse = PossessionClaimResponse.builder()
            .defendantResponses(responses)
            .build();

        PCSCase caseData = PCSCase.builder()
            .possessionClaimResponse(possessionClaimResponse)
            .build();

        SubmitResponse<State> submitResponse = SubmitResponse.<State>builder()
            .build();

        RespondPossessionClaimSubmitPersistenceResult persistenceResult =
            new RespondPossessionClaimSubmitPersistenceResult(
                possessionClaimResponse,
                counterClaimEntity,
                null,
                false
            );

        when(securityContextService.getCurrentUserId()).thenReturn(USER_ID);
        when(eventPayload.caseReference()).thenReturn(CASE_REFERENCE);
        when(eventPayload.caseData()).thenReturn(caseData);
        when(selectedPartyRetriever.getCurrentRepresentedPartyId(caseData))
            .thenReturn(Optional.of(REPRESENTED_PARTY_ID));
        when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim, REPRESENTED_PARTY_ID,
                                                         organisationId))
            .thenReturn(Optional.of(caseData));
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(organisationId);

        when(eventPayload.caseReference()).thenReturn(CASE_REFERENCE);
        when(eventPayload.caseData()).thenReturn(caseData);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(organisationRepository
                 .findByPartyLinkedToOrganisationAndCaseAndActive(REPRESENTED_PARTY_ID, CASE_REFERENCE))
            .thenReturn(organisationEntity());


        when(partyService.getPartyEntityById(REPRESENTED_PARTY_ID, CASE_REFERENCE)).thenReturn(representedParty);
        when(respondPossessionClaimSubmitService.persistFinalSubmit(
            CASE_REFERENCE,
            possessionClaimResponse,
            representedParty,
            JourneyType.LEGAL_REPRESENTATIVE)
        ).thenReturn(persistenceResult);

        when(counterClaimSubmitConfirmationService.buildSubmitResponse(CASE_REFERENCE, persistenceResult,
                                                                       representedParty)).thenReturn(submitResponse);
    }

    @Test
    void shouldThrowExceptionForNoSelectedParty() {
        // given
        DefendantResponses responses = DefendantResponses.builder()
            .tenancyTypeConfirmation(YesNoNotSure.YES)
            .build();
        PossessionClaimResponse possessionClaimResponse = PossessionClaimResponse.builder()
            .defendantResponses(responses)
            .build();
        PCSCase caseData = PCSCase.builder()
            .possessionClaimResponse(possessionClaimResponse)
            .build();

        when(securityContextService.getCurrentUserId()).thenReturn(USER_ID);
        when(selectedPartyRetriever.getCurrentRepresentedPartyId(caseData)).thenReturn(Optional.empty());
        when(selectedPartyRetriever.getSelectedPartyId(caseData)).thenReturn(Optional.empty());
        when(eventPayload.caseReference()).thenReturn(CASE_REFERENCE);
        when(eventPayload.caseData()).thenReturn(caseData);

        // when / then
        assertThat(assertThrows(
            IllegalStateException.class,
            () -> underTest.process(eventPayload)
        )).hasMessage("No selected responding party id for respond to claim");

        verify(respondPossessionClaimSubmitService, never()).persistFinalSubmit(anyLong(), any(), any(), any());
        verify(counterClaimSubmitConfirmationService, never()).buildSubmitResponse(anyLong(), any(), any());
    }

    @Test
    void shouldThrowWhenCurrentUserIdIsNull() {
        when(securityContextService.getCurrentUserId()).thenReturn(null);

        assertThat(assertThrows(
            IllegalStateException.class,
            () -> underTest.process(eventPayload)
        )).hasMessage("Current user IDAM ID is null");
    }

    @Test
    void shouldSubmitLegalRepresentativeDraftForSelectedPartyUsingDatabaseFallback() {
        // given
        UUID representedPartyId = UUID.randomUUID();

        DefendantResponses responses = DefendantResponses.builder()
            .tenancyTypeConfirmation(YesNoNotSure.YES)
            .build();

        PossessionClaimResponse possessionClaimResponse = PossessionClaimResponse.builder()
            .defendantResponses(responses)
            .build();

        PCSCase caseData = PCSCase.builder()
            .possessionClaimResponse(possessionClaimResponse)
            .build();

        SubmitResponse<State> submitResponse = SubmitResponse.<State>builder()
            .build();

        PartyEntity defendantResponse = PartyEntity.builder().build();

        FeeDetails feeDetails = FeeDetails.builder().build();

        RespondPossessionClaimSubmitPersistenceResult respondPossessionClaimSubmitPersistenceResult =
            new RespondPossessionClaimSubmitPersistenceResult(possessionClaimResponse, CounterClaimEntity.builder()
                .build(), feeDetails, true);

        String organisationId = "org";
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(organisationId);

        when(selectedPartyRetriever.getCurrentRepresentedPartyId(caseData)).thenReturn(Optional.empty());
        when(selectedPartyRetriever.getSelectedPartyId(caseData)).thenReturn(Optional.of(representedPartyId));
        when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim, representedPartyId,
                                                         organisationId))
            .thenReturn(Optional.of(caseData));
        when(eventPayload.caseReference()).thenReturn(CASE_REFERENCE);
        when(eventPayload.caseData()).thenReturn(caseData);
        when(securityContextService.getCurrentUserId()).thenReturn(representedPartyId.toString());
        when(partyService.getPartyEntityById(representedPartyId, CASE_REFERENCE)).thenReturn(defendantResponse);
        when(respondPossessionClaimSubmitService.persistFinalSubmit(CASE_REFERENCE, possessionClaimResponse,
                                                                    defendantResponse,
                                                                    JourneyType.LEGAL_REPRESENTATIVE))
            .thenReturn(respondPossessionClaimSubmitPersistenceResult);
        when(counterClaimSubmitConfirmationService.buildSubmitResponse(
            CASE_REFERENCE,
            respondPossessionClaimSubmitPersistenceResult,
            defendantResponse
        )).thenReturn(submitResponse);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity(representedPartyId));
        when(organisationRepository.findByPartyLinkedToOrganisationAndCaseAndActive(any(), anyLong()))
            .thenReturn(organisationEntity());

        // when
        SubmitResponse<State> result = underTest.process(eventPayload);

        // then
        assertThat(result.getErrors()).isNullOrEmpty();
        verify(draftCaseDataService, never()).getUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim);
    }

    @Test
    void shouldReturnValidationErrors() {
        // given
        UUID representedPartyId = UUID.randomUUID();
        String organisationId = "org";

        DefendantResponses responses = DefendantResponses.builder()
            .tenancyTypeConfirmation(YesNoNotSure.YES)
            .build();

        PossessionClaimResponse possessionClaimResponse = PossessionClaimResponse.builder()
            .defendantResponses(responses)
            .build();

        PCSCase caseData = PCSCase.builder()
            .possessionClaimResponse(possessionClaimResponse)
            .build();

        SubmitResponse<State> submitResponse = SubmitResponse.<State>builder()
            .errors(List.of("error"))
            .build();

        when(securityContextService.getCurrentUserId()).thenReturn(USER_ID);
        when(selectedPartyRetriever.getCurrentRepresentedPartyId(caseData)).thenReturn(Optional.of(representedPartyId));
        when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim, representedPartyId,
                                                         organisationId))
            .thenReturn(Optional.of(caseData));
        when(submitResponseFactory.validate(possessionClaimResponse, CASE_REFERENCE))
            .thenReturn(Optional.of(submitResponse));
        when(eventPayload.caseReference()).thenReturn(CASE_REFERENCE);
        when(eventPayload.caseData()).thenReturn(caseData);
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(organisationId);

        // when
        SubmitResponse<State> result = underTest.process(eventPayload);

        // then
        assertThat(result.getErrors()).contains("error");
        verify(respondPossessionClaimSubmitService, never()).persistFinalSubmit(anyLong(), any(), any(), any());
        verify(counterClaimSubmitConfirmationService, never()).buildSubmitResponse(anyLong(), any(), any());
    }

    @Test
    void shouldNotSaveTheResponseWhenSupportFlagsDuplicateAFlagSavedOnTheParty() {
        // given
        UUID representedPartyId = UUID.randomUUID();
        String organisationId = "org";
        PartyEntity representedParty = PartyEntity.builder().id(representedPartyId).build();

        PossessionClaimResponse possessionClaimResponse = PossessionClaimResponse.builder()
            .defendantResponses(DefendantResponses.builder().tenancyTypeConfirmation(YesNoNotSure.YES).build())
            .build();
        PCSCase caseData = PCSCase.builder()
            .possessionClaimResponse(possessionClaimResponse)
            .build();
        SubmitResponse<State> duplicateFlagResponse = SubmitResponse.<State>builder()
            .errors(List.of("More than one of the same flag cannot be added"))
            .build();

        when(securityContextService.getCurrentUserId()).thenReturn(USER_ID);
        when(selectedPartyRetriever.getCurrentRepresentedPartyId(caseData)).thenReturn(Optional.of(representedPartyId));
        when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim, representedPartyId,
                                                         organisationId))
            .thenReturn(Optional.of(caseData));
        when(eventPayload.caseReference()).thenReturn(CASE_REFERENCE);
        when(eventPayload.caseData()).thenReturn(caseData);
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(organisationId);
        when(partyService.getPartyEntityById(representedPartyId, CASE_REFERENCE)).thenReturn(representedParty);
        when(submitResponseFactory.validateNoDuplicateFlags(possessionClaimResponse, representedParty, CASE_REFERENCE))
            .thenReturn(Optional.of(duplicateFlagResponse));

        // when
        SubmitResponse<State> result = underTest.process(eventPayload);

        // then
        assertThat(result).isSameAs(duplicateFlagResponse);
        verify(respondPossessionClaimSubmitService, never()).persistFinalSubmit(anyLong(), any(), any(), any());
    }

    @Test
    void shouldThrowExceptionWhenNoDraft() {
        // Given
        UUID representedPartyId = UUID.randomUUID();
        String organisationId = "org";
        PCSCase caseData = PCSCase.builder()
            .build();

        // When
        when(securityContextService.getCurrentUserId()).thenReturn(USER_ID);
        when(selectedPartyRetriever.getCurrentRepresentedPartyId(caseData)).thenReturn(Optional.of(representedPartyId));
        when(eventPayload.caseReference()).thenReturn(CASE_REFERENCE);
        when(eventPayload.caseData()).thenReturn(caseData);
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(organisationId);

        // Then
        assertThatThrownBy(() -> underTest.process(eventPayload))
            .isInstanceOf(DraftNotFoundException.class);

        verify(respondPossessionClaimSubmitService, never()).persistFinalSubmit(anyLong(), any(), any(), any());
        verify(counterClaimSubmitConfirmationService, never()).buildSubmitResponse(anyLong(), any(), any());
    }

    @Test
    void supports_WithDefendantSolicitorUser_ReturnsTrue() {
        // when / then
        assertThat(underTest.supports(List.of(UserRole.DEFENDANT_SOLICITOR.getRole()))).isTrue();
    }

    @Test
    void supports_WithNonDefendantSolicitorUser_ReturnsFalse() {
        // when / then
        assertThat(underTest.supports(List.of(UserRole.CITIZEN.getRole()))).isFalse();
    }

    private Optional<OrganisationEntity> organisationEntity() {
        return Optional.of(OrganisationEntity.builder().build());
    }

    private PcsCaseEntity pcsCaseEntity(UUID representedPartyId) {
        return PcsCaseEntity.builder()
            .defendantResponses(List.of(
                DefendantResponseEntity.builder()
                    .party(PartyEntity.builder()
                               .id(representedPartyId)
                               .build())
                    .build()))
            .build();
    }

    // ----- HDPI-8866 W05: the declaration must be bound to the reviewed draft -----

    @Test
    void shouldRejectSubmitWhenDraftChangedSinceReview() {
        // given - stored draft moved to version 5 after the review page rendered version 4
        String organisationId = "org";
        PCSCase posted = PCSCase.builder()
            .possessionClaimResponse(PossessionClaimResponse.builder().draftVersion(4L).build())
            .build();
        PCSCase storedDraft = PCSCase.builder()
            .possessionClaimResponse(PossessionClaimResponse.builder()
                                         .defendantResponses(DefendantResponses.builder().build())
                                         .draftVersion(5L)
                                         .build())
            .build();
        when(securityContextService.getCurrentUserId()).thenReturn(USER_ID);
        when(eventPayload.caseReference()).thenReturn(CASE_REFERENCE);
        when(eventPayload.caseData()).thenReturn(posted);
        when(selectedPartyRetriever.getCurrentRepresentedPartyId(posted)).thenReturn(Optional.of(REPRESENTED_PARTY_ID));
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(organisationId);
        when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim, REPRESENTED_PARTY_ID,
                                                         organisationId)).thenReturn(Optional.of(storedDraft));
        when(submitResponseFactory
                 .validateDraftVersionNotChanged(eventPayload, storedDraft.getPossessionClaimResponse()))
            .thenReturn(Optional.of(SubmitResponse.<State>builder()
                                        .errors(List.of(RespondToClaimCallbackError.DRAFT_CHANGED))
                                        .build()));

        // when
        SubmitResponse<State> result = underTest.process(eventPayload);

        // then - nothing persisted
        assertThat(result.getErrors()).containsExactly(RespondToClaimCallbackError.DRAFT_CHANGED);
        verify(respondPossessionClaimSubmitService, never()).persistFinalSubmit(anyLong(), any(), any(), any());
    }
}
