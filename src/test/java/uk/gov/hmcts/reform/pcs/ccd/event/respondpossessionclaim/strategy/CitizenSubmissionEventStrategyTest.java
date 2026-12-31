package uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.strategy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.RespondToClaimCallbackError;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.YesNoNotSure;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantResponses;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.PossessionClaimResponse;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.CounterClaimSubmitConfirmationService;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.RespondPossessionClaimSubmitPersistenceResult;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.RespondPossessionClaimSubmitService;
import uk.gov.hmcts.reform.pcs.exception.DraftNotFoundException;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.model.JourneyType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.respondPossessionClaim;

@ExtendWith(MockitoExtension.class)
class CitizenSubmissionEventStrategyTest {

    private static final String TEST_IDAM_ID = UUID.randomUUID().toString();
    private static final long CASE_REFERENCE = 1234567890L;
    private static final JourneyType JOURNEY_TYPE = JourneyType.CITIZEN;

    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private SubmitResponseFactory submitResponseFactory;
    @Mock
    private RespondPossessionClaimSubmitService respondPossessionClaimSubmitService;
    @Mock
    private CounterClaimSubmitConfirmationService counterClaimSubmitConfirmationService;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private PartyService partyService;
    @Mock
    private EventPayload<PCSCase, State> eventPayload;
    @Mock
    private PartyEntity defendantParty;

    private CitizenSubmissionEventStrategy underTest;

    @BeforeEach
    void setUp() {
        underTest = new CitizenSubmissionEventStrategy(
            draftCaseDataService,
            submitResponseFactory,
            respondPossessionClaimSubmitService,
            counterClaimSubmitConfirmationService,
            partyService,
            securityContextService
        );
        lenient().when(defendantParty.getPcsCase())
            .thenReturn(PcsCaseEntity.builder().claims(List.of(ClaimEntity.builder().build())).build());
    }

    @Test
    void shouldProcessDraft() {
        DefendantResponses responses = DefendantResponses.builder()
            .tenancyTypeConfirmation(YesNoNotSure.YES)
            .rentArrearsAmountConfirmation(YesNoNotSure.NO)
            .build();

        PCSCase caseData = createDraftSaveCaseData(responses);
        final RespondPossessionClaimSubmitPersistenceResult persistenceResult =
            new RespondPossessionClaimSubmitPersistenceResult(
                caseData.getPossessionClaimResponse(), null, null, false);

        stubDraft(caseData);
        when(securityContextService.getCurrentUserId()).thenReturn(TEST_IDAM_ID);
        when(eventPayload.caseReference()).thenReturn(CASE_REFERENCE);
        when(partyService.getPartyEntityByIdamId(TEST_IDAM_ID, CASE_REFERENCE)).thenReturn(defendantParty);
        when(respondPossessionClaimSubmitService.persistFinalSubmit(
            CASE_REFERENCE,
            caseData.getPossessionClaimResponse(),
            defendantParty,
            JOURNEY_TYPE
        )).thenReturn(persistenceResult);
        SubmitResponse<State> submitResponse = SubmitResponse.defaultResponse();
        when(counterClaimSubmitConfirmationService
                 .buildSubmitResponse(CASE_REFERENCE, persistenceResult, defendantParty)).thenReturn(submitResponse);

        underTest.process(eventPayload);

        verify(submitResponseFactory).validate(caseData.getPossessionClaimResponse(), CASE_REFERENCE);
        verify(respondPossessionClaimSubmitService).persistFinalSubmit(
            CASE_REFERENCE,
            caseData.getPossessionClaimResponse(),
            defendantParty,
            JOURNEY_TYPE
        );
        verify(counterClaimSubmitConfirmationService)
            .buildSubmitResponse(CASE_REFERENCE, persistenceResult, defendantParty);
    }

    @Test
    void recordsTheHistorySummaryAndComment() {
        // given
        PCSCase caseData = createDraftSaveCaseData(DefendantResponses.builder().build());
        final RespondPossessionClaimSubmitPersistenceResult persistenceResult =
            new RespondPossessionClaimSubmitPersistenceResult(
                caseData.getPossessionClaimResponse(), null, null, false);
        final ClaimEntity mainClaim = ClaimEntity.builder().build();
        final UUID defendantId = UUID.randomUUID();

        stubDraft(caseData);
        when(securityContextService.getCurrentUserId()).thenReturn(TEST_IDAM_ID);
        when(eventPayload.caseReference()).thenReturn(CASE_REFERENCE);
        when(partyService.getPartyEntityByIdamId(TEST_IDAM_ID, CASE_REFERENCE)).thenReturn(defendantParty);
        when(defendantParty.getPcsCase()).thenReturn(PcsCaseEntity.builder().claims(List.of(mainClaim)).build());
        when(defendantParty.getId()).thenReturn(defendantId);
        when(partyService.getPartyLabel(mainClaim, defendantId)).thenReturn("Defendant 1");
        when(respondPossessionClaimSubmitService.persistFinalSubmit(
            CASE_REFERENCE, caseData.getPossessionClaimResponse(), defendantParty, JOURNEY_TYPE))
            .thenReturn(persistenceResult);
        when(counterClaimSubmitConfirmationService
                 .buildSubmitResponse(CASE_REFERENCE, persistenceResult, defendantParty))
            .thenReturn(SubmitResponse.defaultResponse());

        // when
        SubmitResponse<State> result = underTest.process(eventPayload);

        // then
        assertThat(result.getEventMetadata().getSummary()).isEqualTo("Response submitted by Defendant 1");
        assertThat(result.getEventMetadata().getDescription()).isEqualTo("Submitted by the defendant");
    }

    @Test
    void shouldThrowExceptionWhenNoDraftFound() {
        when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim))
            .thenReturn(Optional.empty());
        when(eventPayload.caseReference()).thenReturn(CASE_REFERENCE);
        when(securityContextService.getCurrentUserId()).thenReturn(TEST_IDAM_ID);

        assertThat(assertThrows(
            DraftNotFoundException.class,
            () -> underTest.process(eventPayload)
        )).hasMessage(String.format("No draft found for this case reference %s, eventId %s, and user ",
                                    CASE_REFERENCE, respondPossessionClaim));

        verify(submitResponseFactory, never()).validate(any(), anyLong());
        verify(respondPossessionClaimSubmitService, never()).persistFinalSubmit(anyLong(), any(), any(), any());
        verify(counterClaimSubmitConfirmationService, never()).buildSubmitResponse(anyLong(), any(), any());
    }

    @Test
    void shouldReturnValidationErrors() {
        DefendantResponses responses = DefendantResponses.builder()
            .tenancyTypeConfirmation(YesNoNotSure.YES)
            .rentArrearsAmountConfirmation(YesNoNotSure.NO)
            .build();

        PossessionClaimResponse possessionClaimResponse = PossessionClaimResponse.builder()
            .defendantResponses(responses)
            .build();

        PCSCase caseData = PCSCase.builder()
            .possessionClaimResponse(possessionClaimResponse)
            .build();

        stubDraft(caseData);

        SubmitResponse<State> submitResponse = SubmitResponse.<State>builder()
            .errors(List.of("error"))
            .build();

        when(securityContextService.getCurrentUserId()).thenReturn(TEST_IDAM_ID);
        when(submitResponseFactory.validate(possessionClaimResponse, CASE_REFERENCE))
            .thenReturn(Optional.of(submitResponse));
        when(eventPayload.caseReference()).thenReturn(CASE_REFERENCE);

        underTest.process(eventPayload);

        verify(respondPossessionClaimSubmitService, never()).persistFinalSubmit(anyLong(), any(), any(), any());
        verify(counterClaimSubmitConfirmationService, never()).buildSubmitResponse(anyLong(), any(), any());
    }

    @Test
    void shouldThrowExceptionWhenCurrentUserIdamIdIsNull() {
        when(securityContextService.getCurrentUserId()).thenReturn(null);

        assertThatThrownBy(() -> underTest.process(eventPayload))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Current user IDAM ID is null");

        verify(submitResponseFactory, never()).validate(any(), anyLong());
        verify(respondPossessionClaimSubmitService, never()).persistFinalSubmit(anyLong(), any(), any(), any());
        verify(counterClaimSubmitConfirmationService, never()).buildSubmitResponse(anyLong(), any(), any());
    }

    private void stubDraft(PCSCase draft) {
        when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim))
            .thenReturn(Optional.of(draft));
    }

    private PCSCase createDraftSaveCaseData(DefendantResponses responses) {
        PossessionClaimResponse response = PossessionClaimResponse.builder()
            .defendantResponses(responses != null ? responses : DefendantResponses.builder().build())
            .build();

        return PCSCase.builder()
            .possessionClaimResponse(response)
            .build();
    }

    @Test
    void supports_WithCitizenUser_ReturnsTrue() {
        assertThat(underTest.supports(List.of(UserRole.CITIZEN.getRole()))).isTrue();
    }

    @Test
    void supports_WithNonCitizenUser_ReturnsFalse() {
        assertThat(underTest.supports(List.of(UserRole.DEFENDANT_SOLICITOR.getRole()))).isFalse();
    }

    // ----- HDPI-8866 W05: the declaration must be bound to the reviewed draft -----

    @Test
    void shouldRejectSubmitWhenDraftChangedSinceReview() {
        PCSCase storedDraft = createDraftSaveCaseData(null);
        storedDraft.getPossessionClaimResponse().setDraftVersion(5L);
        stubDraft(storedDraft);
        when(securityContextService.getCurrentUserId()).thenReturn(TEST_IDAM_ID);
        when(eventPayload.caseReference()).thenReturn(CASE_REFERENCE);
        SubmitResponse<State> rejected = SubmitResponse.<State>builder()
            .errors(List.of(RespondToClaimCallbackError.DRAFT_CHANGED))
            .build();
        when(submitResponseFactory
                 .validateDraftVersionNotChanged(eventPayload, storedDraft.getPossessionClaimResponse()))
            .thenReturn(Optional.of(rejected));

        SubmitResponse<State> result = underTest.process(eventPayload);

        assertThat(result.getErrors()).containsExactly(RespondToClaimCallbackError.DRAFT_CHANGED);
        verify(respondPossessionClaimSubmitService, never()).persistFinalSubmit(anyLong(), any(), any(), any());
    }

    @Test
    void shouldSubmitWhenReviewedDraftVersionMatchesStoredDraft() {
        PCSCase storedDraft = createDraftSaveCaseData(null);
        storedDraft.getPossessionClaimResponse().setDraftVersion(5L);
        stubDraft(storedDraft);
        RespondPossessionClaimSubmitPersistenceResult persistenceResult =
            new RespondPossessionClaimSubmitPersistenceResult(
                storedDraft.getPossessionClaimResponse(), null, null, false);
        when(securityContextService.getCurrentUserId()).thenReturn(TEST_IDAM_ID);
        when(eventPayload.caseReference()).thenReturn(CASE_REFERENCE);
        when(partyService.getPartyEntityByIdamId(TEST_IDAM_ID, CASE_REFERENCE)).thenReturn(defendantParty);
        when(respondPossessionClaimSubmitService.persistFinalSubmit(
            CASE_REFERENCE, storedDraft.getPossessionClaimResponse(), defendantParty, JOURNEY_TYPE))
            .thenReturn(persistenceResult);
        when(counterClaimSubmitConfirmationService
                 .buildSubmitResponse(CASE_REFERENCE, persistenceResult, defendantParty))
            .thenReturn(SubmitResponse.defaultResponse());

        underTest.process(eventPayload);

        verify(submitResponseFactory)
            .validateDraftVersionNotChanged(eventPayload, storedDraft.getPossessionClaimResponse());
        verify(respondPossessionClaimSubmitService).persistFinalSubmit(
            CASE_REFERENCE, storedDraft.getPossessionClaimResponse(), defendantParty, JOURNEY_TYPE);
    }
}
