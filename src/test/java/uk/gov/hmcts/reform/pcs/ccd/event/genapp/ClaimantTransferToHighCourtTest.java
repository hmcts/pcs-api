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
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.XuiGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;
import uk.gov.hmcts.reform.pcs.ccd.event.EventStates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClaimantTransferToHighCourtTest extends BaseEventTest {

    @Mock
    private StartEventHandler startEventHandler;
    @Mock
    private SubmitEventHandler submitEventHandler;
    @Captor
    private ArgumentCaptor<EventPayload<PCSCase, State>> eventPayloadCaptor;

    @BeforeEach
    void setUp() {
        setEventUnderTest(new ClaimantTransferToHighCourt(startEventHandler, submitEventHandler));
    }

    @Test
    void shouldBeConfiguredForEventStates() {
        assertConfiguredForStates(EventStates.claimantMakeAnApplication());
    }

    @Test
    void shouldBeHiddenFromTheEventList() {
        assertConfiguredAsNeverShow();
    }

    @Test
    void shouldGrantCaseRoleAndGroupAccessClaimantRoles() {
        assertGrants(UserRole.CLAIMANT_SOLICITOR, Permission.CRUD);
        assertGrants(UserRole.GA_CLAIMANT_SOLICITOR, Permission.CRUD);
        assertGrants(UserRole.CLAIMANT, Permission.CRUD);
    }

    @Test
    void shouldNotGrantDefendantRoles() {
        assertThat(configuredEvent.getGrants().keySet())
            .isNotEmpty()
            .doesNotContain(UserRole.DEFENDANT, UserRole.DEFENDANT_SOLICITOR, UserRole.GA_DEFENDANT_SOLICITOR);
    }

    @Test
    void shouldOpenOnTheTransferInformationScreen() {
        assertThat(configuredEvent.getFields().getPageShowConditions()).containsKey("startTransferToHighCourt");
    }

    @Test
    void shouldCallStartEventHandlerAndSetTheApplicationTypeToTransfer() {

        PCSCase caseData = PCSCase.builder().xuiGenAppRequest(XuiGenAppRequest.builder().build()).build();
        when(startEventHandler.start(any())).thenReturn(caseData);


        PCSCase result = callStartHandler(caseData);

        verify(startEventHandler).start(eventPayloadCaptor.capture());
        assertThat(eventPayloadCaptor.getValue().caseData()).isEqualTo(caseData);
        assertThat(result.getXuiGenAppRequest().getApplicationType()).isEqualTo(GenAppType.TRANSFER_TO_HIGH_COURT);
    }

    @Test
    void shouldCallSubmitEventHandler() {

        PCSCase caseData = mock(PCSCase.class);

        callSubmitHandler(caseData);

        verify(submitEventHandler).submit(eventPayloadCaptor.capture());
        assertThat(eventPayloadCaptor.getValue().caseData()).isEqualTo(caseData);
    }

}
