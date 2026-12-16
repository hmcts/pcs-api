package uk.gov.hmcts.reform.pcs.ccd.event.genapp;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;
import uk.gov.hmcts.reform.pcs.ccd.event.EventStates;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenClaimantEventAccess;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MakeAnApplicationTest extends BaseEventTest {

    @Mock
    private StartEventHandler startEventHandler;
    @Mock
    private SubmitEventHandler submitEventHandler;
    @Mock
    private CitizenClaimantEventAccess citizenClaimantEventAccess;
    @Captor
    private ArgumentCaptor<EventPayload<PCSCase, State>> eventPayloadCaptor;

    @BeforeEach
    void setUp() {
        MakeAnApplication underTest = new MakeAnApplication(
            startEventHandler, submitEventHandler, citizenClaimantEventAccess);

        setEventUnderTest(underTest);
    }

    @Test
    void shouldBeConfiguredForEventStates() {
        assertConfiguredForStates(EventStates.makeAnApplication());
    }

    @Test
    void shouldNotBeAvailableWhileTheClaimAwaitsItsFee() {
        assertThat(EventStates.makeAnApplication())
            .doesNotContain(State.AWAITING_SUBMISSION_TO_HMCTS)
            .doesNotContain(State.PENDING_CASE_ISSUED)
            .contains(State.CASE_ISSUED);
    }

    @Test
    void shouldGrantDefendantsAndTheirRepresentatives() {
        assertGrants(UserRole.DEFENDANT, Permission.CRUD);
        assertGrants(UserRole.DEFENDANT_SOLICITOR, Permission.CRUD);
        assertGrants(UserRole.GA_DEFENDANT_SOLICITOR, Permission.CRUD);
    }

    @Test
    void shouldGrantTheCitizenClaimantButNotTheCaseCreator() {
        assertGrants(UserRole.CITIZEN, Permission.CRUD);
        assertThat(configuredEvent.getGrants().asMap()).doesNotContainKey(UserRole.CREATOR);
    }

    @Test
    void shouldCallStartEventHandler() {
        // Given
        PCSCase caseData = mock(PCSCase.class);

        // When
        callStartHandler(caseData);

        // Then
        verify(citizenClaimantEventAccess).requireAllowed(TEST_CASE_REFERENCE);
        verify(startEventHandler).start(eventPayloadCaptor.capture());
        assertThat(eventPayloadCaptor.getValue().caseData()).isEqualTo(caseData);
    }

    @Test
    void shouldRefuseToStartForAUserTheClaimantAccessRefuses() {
        // Given
        PCSCase caseData = mock(PCSCase.class);
        doThrow(new CaseAccessException("CASE_ACCESS_DENIED"))
            .when(citizenClaimantEventAccess).requireAllowed(TEST_CASE_REFERENCE);

        // When / Then
        assertThatThrownBy(() -> callStartHandler(caseData))
            .isInstanceOf(CaseAccessException.class)
            .hasMessage("CASE_ACCESS_DENIED");
        verifyNoInteractions(startEventHandler);
    }

    @Test
    void shouldCallSubmitEventHandler() {
        // Given
        PCSCase caseData = mock(PCSCase.class);
        when(citizenClaimantEventAccess.refusal(TEST_CASE_REFERENCE)).thenReturn(Optional.empty());

        // When
        callSubmitHandler(caseData);

        // Then
        verify(submitEventHandler).submit(eventPayloadCaptor.capture());
        assertThat(eventPayloadCaptor.getValue().caseData()).isEqualTo(caseData);
    }

    @Test
    void shouldRefuseToSubmitForAUserTheClaimantAccessRefuses() {
        // Given
        PCSCase caseData = mock(PCSCase.class);
        when(citizenClaimantEventAccess.refusal(TEST_CASE_REFERENCE)).thenReturn(Optional.of("CASE_ACCESS_DENIED"));

        // When
        SubmitResponse<State> response = callSubmitHandler(caseData);

        // Then
        assertThat(response.getErrors()).containsExactly("CASE_ACCESS_DENIED");
        verify(submitEventHandler, never()).submit(any());
    }

}
