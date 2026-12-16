package uk.gov.hmcts.reform.pcs.feesandpay.event;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.SchedulableInstance;
import com.github.kagkarlsson.scheduler.task.TaskDescriptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Captor;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;
import uk.gov.hmcts.reform.pcs.ccd.event.claim.ClaimWaTaskService;
import uk.gov.hmcts.reform.pcs.ccd.event.genapp.GenAppWaTaskService;
import uk.gov.hmcts.reform.pcs.ccd.model.AccessCodeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.model.FeePaymentStatusChangeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.service.DefendantAccessCodeService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormScheduler;
import uk.gov.hmcts.reform.pcs.ccd.task.FeePaymentPaidNotificationTaskComponent;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.CTSC_ADMIN;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.CTSC_TEAM_LEADER;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.HEARING_CENTRE_ADMIN;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.HEARING_CENTRE_TEAM_LEADER;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.JUDGE;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.LEADERSHIP_JUDGE;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.WLU_ADMIN;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.WLU_TEAM_LEADER;
import static uk.gov.hmcts.reform.pcs.ccd.task.AccessCodeGenerationComponent.ACCESS_CODE_TASK_DESCRIPTOR;

@ExtendWith(MockitoExtension.class)
class ClaimIssuePaymentTest extends BaseEventTest {

    private static final Integer FEE_PAYMENT_ID = 42;

    @Mock
    private SchedulerClient schedulerClient;
    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private ClaimFormScheduler claimFormScheduler;
    @Mock
    private DefendantAccessCodeService defendantAccessCodeService;
    @Mock
    private ClaimWaTaskService claimWaTaskService;
    @Mock
    private GenAppWaTaskService genAppWaTaskService;

    @Captor
    private ArgumentCaptor<SchedulableInstance<?>> schedulableInstanceCaptor;

    @InjectMocks
    private ClaimIssuePayment paymentEvent;

    @BeforeEach
    void setUp() {
        setEventUnderTest(paymentEvent);
        lenient().when(pcsCaseService.retrieveClaimEntity(TEST_CASE_REFERENCE)).thenReturn(new ClaimEntity());
        // Default: no defendants need a code (tests that schedule override this).
        lenient().when(defendantAccessCodeService.findDefendantPartyIdsNeedingAccessCode(anyLong()))
            .thenReturn(List.of());
        lenient().when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseWithClaimFeePayment());
    }

    @Test
    void shouldConfigurePaymentConfirmationWithoutCcdCallbacks() {
        assertThat(configuredEvent.getStartHandler()).isNull();
        assertThat(configuredEvent.getSubmitHandler()).isNull();
        assertConfiguredAsNeverShow();
    }

    @Test
    void shouldScheduleClaimIssuedNotificationWhenDateIssuedNotSet() {
        paymentEvent.issue(TEST_CASE_REFERENCE, State.PENDING_CASE_ISSUED.name());

        List<SchedulableInstance<?>> scheduled =
            getScheduledTasks(FeePaymentPaidNotificationTaskComponent.FEE_PAYMENT_PAID_TASK_DESCRIPTOR);
        assertThat(scheduled).hasSize(1);
        FeePaymentStatusChangeTaskData data =
            (FeePaymentStatusChangeTaskData) scheduled.getFirst().getTaskInstance().getData();
        assertThat(data.getFeePaymentId()).isEqualTo(FEE_PAYMENT_ID);
    }

    @Test
    void shouldScheduleOneAccessCodeLetterTaskPerDefendantOnCaseIssued() {
        UUID defendantOne = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID defendantTwo = UUID.fromString("22222222-2222-2222-2222-222222222222");
        when(defendantAccessCodeService.findDefendantPartyIdsNeedingAccessCode(TEST_CASE_REFERENCE))
            .thenReturn(List.of(defendantOne, defendantTwo));

        paymentEvent.issue(TEST_CASE_REFERENCE, State.PENDING_CASE_ISSUED.name());

        List<SchedulableInstance<?>> accessCodeTasks = getScheduledTasks(ACCESS_CODE_TASK_DESCRIPTOR);
        assertThat(accessCodeTasks).hasSize(2);

        assertThat(accessCodeTasks).extracting(instance -> instance.getTaskInstance().getId())
            .containsExactlyInAnyOrder(
                TEST_CASE_REFERENCE + ":" + defendantOne,
                TEST_CASE_REFERENCE + ":" + defendantTwo);

        assertThat(accessCodeTasks)
            .extracting(instance -> (AccessCodeTaskData) instance.getTaskInstance().getData())
            .allSatisfy(data ->
                assertThat(data.getCaseReference()).isEqualTo(String.valueOf(TEST_CASE_REFERENCE)))
            .extracting(AccessCodeTaskData::getDefendantPartyId)
            .containsExactlyInAnyOrder(defendantOne.toString(), defendantTwo.toString());

        assertThat(schedulableInstanceCaptor.getAllValues())
            .filteredOn(instance -> FeePaymentPaidNotificationTaskComponent.FEE_PAYMENT_PAID_TASK_DESCRIPTOR
                .getTaskName().equals(instance.getTaskName()))
            .hasSize(1);
    }

    @Test
    void shouldScheduleOnlyClaimIssuedNotificationWhenNoDefendantsNeedAccessCode() {
        when(defendantAccessCodeService.findDefendantPartyIdsNeedingAccessCode(TEST_CASE_REFERENCE))
            .thenReturn(List.of());

        paymentEvent.issue(TEST_CASE_REFERENCE, State.PENDING_CASE_ISSUED.name());

        verify(pcsCaseService).setCaseIssuedDate(TEST_CASE_REFERENCE);
        List<SchedulableInstance<?>> scheduled =
            getScheduledTasks(FeePaymentPaidNotificationTaskComponent.FEE_PAYMENT_PAID_TASK_DESCRIPTOR);
        assertThat(scheduled).hasSize(1);
        assertThat(schedulableInstanceCaptor.getAllValues())
            .filteredOn(instance -> ACCESS_CODE_TASK_DESCRIPTOR.getTaskName().equals(instance.getTaskName()))
            .isEmpty();
    }

    @Test
    void shouldSkipClaimIssuedNotificationWhenNoClaimFeePaymentFound() {
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseWithoutFeePayments());

        paymentEvent.issue(TEST_CASE_REFERENCE, State.PENDING_CASE_ISSUED.name());

        verify(pcsCaseService).setCaseIssuedDate(TEST_CASE_REFERENCE);
        verify(schedulerClient, never()).scheduleIfNotExists(any());
    }

    @Test
    void shouldIssueAClaimWithoutAPaymentConfirmation() {
        paymentEvent.issueClaim(TEST_CASE_REFERENCE);

        verify(pcsCaseService).setCaseIssuedDate(TEST_CASE_REFERENCE);
        verify(claimFormScheduler).scheduleClaimFormGeneration(TEST_CASE_REFERENCE);
        verify(claimWaTaskService).createTasksForIssuedClaim(TEST_CASE_REFERENCE);
    }

    @Test
    void shouldCreateTheTasksHeldBackForApplicationsMadeBeforeIssue() {
        PcsCaseEntity pcsCase = pcsCaseWithClaimFeePayment();
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCase);

        paymentEvent.issueClaim(TEST_CASE_REFERENCE);

        verify(genAppWaTaskService).createTasksHeldBackUntilClaimIssued(pcsCase);
    }

    @Test
    void shouldNotIssueAClaimIssuedAlready() {
        ClaimEntity claim = new ClaimEntity();
        claim.setClaimIssuedDate(LocalDateTime.of(2026, 1, 1, 9, 0));
        when(pcsCaseService.retrieveClaimEntity(TEST_CASE_REFERENCE)).thenReturn(claim);

        paymentEvent.issueClaim(TEST_CASE_REFERENCE);

        verify(pcsCaseService, never()).setCaseIssuedDate(TEST_CASE_REFERENCE);
        verify(claimWaTaskService, never()).createTasksForIssuedClaim(TEST_CASE_REFERENCE);
        verify(genAppWaTaskService, never()).createTasksHeldBackUntilClaimIssued(any());
    }

    @Test
    void shouldCreateWaTasks() {
        paymentEvent.issue(TEST_CASE_REFERENCE, State.PENDING_CASE_ISSUED.name());

        verify(claimWaTaskService).createTasksForIssuedClaim(TEST_CASE_REFERENCE);
    }

    @Test
    void shouldSkipIssueTasksWhenClaimAlreadyIssued() {
        ClaimEntity claim = new ClaimEntity();
        claim.setClaimIssuedDate(LocalDateTime.of(2026, 1, 1, 9, 0));
        when(pcsCaseService.retrieveClaimEntity(TEST_CASE_REFERENCE)).thenReturn(claim);

        paymentEvent.issue(TEST_CASE_REFERENCE, State.CASE_ISSUED.name());

        verify(pcsCaseService, never()).setCaseIssuedDate(TEST_CASE_REFERENCE);
        verify(pcsCaseService, never()).loadCase(anyLong());
        verify(schedulerClient, never()).scheduleIfNotExists(any());
        verify(claimWaTaskService, never()).createTasksForIssuedClaim(TEST_CASE_REFERENCE);
    }

    @Test
    void shouldGrantReadAccessToInternalServiceRequestRoles() {
        assertThat(configuredEvent.getGrants().get(CTSC_ADMIN)).contains(Permission.R);
        assertThat(configuredEvent.getGrants().get(CTSC_TEAM_LEADER)).contains(Permission.R);
        assertThat(configuredEvent.getGrants().get(HEARING_CENTRE_ADMIN)).contains(Permission.R);
        assertThat(configuredEvent.getGrants().get(HEARING_CENTRE_TEAM_LEADER)).contains(Permission.R);
        assertThat(configuredEvent.getGrants().get(JUDGE)).contains(Permission.R);
        assertThat(configuredEvent.getGrants().get(LEADERSHIP_JUDGE)).contains(Permission.R);
        assertThat(configuredEvent.getGrants().get(WLU_ADMIN)).contains(Permission.R);
        assertThat(configuredEvent.getGrants().get(WLU_TEAM_LEADER)).contains(Permission.R);
    }

    @Test
    void shouldIssueClaimAsSystemEventWhenPendingCaseIssued() {
        SystemEventResult result = paymentEvent.issue(TEST_CASE_REFERENCE, State.PENDING_CASE_ISSUED.name());

        assertThat(result).isEqualTo(SystemEventResult.withStateTransition(
            "claimIssuePayment", "Payment Confirmation", State.CASE_ISSUED));
        verify(claimFormScheduler).scheduleClaimFormGeneration(TEST_CASE_REFERENCE);
        verify(pcsCaseService).setCaseIssuedDate(TEST_CASE_REFERENCE);
    }

    @Test
    void shouldRejectSystemEventIssueOutsidePermittedStates() {
        assertThatThrownBy(() -> paymentEvent.issue(TEST_CASE_REFERENCE, State.AWAITING_SUBMISSION_TO_HMCTS.name()))
            .isInstanceOf(IllegalStateException.class);

        verify(pcsCaseService, never()).setCaseIssuedDate(TEST_CASE_REFERENCE);
    }

    private PcsCaseEntity pcsCaseWithClaimFeePayment() {
        ClaimEntity claimEntity = new ClaimEntity();
        claimEntity.setFeePayments(new ArrayList<>(List.of(
            FeePaymentEntity.builder()
                .id(FEE_PAYMENT_ID)
                .paymentCallbackHandlerType(PaymentCallbackHandlerType.CLAIM)
                .build()
        )));

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(TEST_CASE_REFERENCE)
            .build();
        pcsCaseEntity.setClaims(new ArrayList<>(List.of(claimEntity)));
        return pcsCaseEntity;
    }

    private PcsCaseEntity pcsCaseWithoutFeePayments() {
        ClaimEntity claimEntity = new ClaimEntity();
        claimEntity.setFeePayments(new ArrayList<>());

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(TEST_CASE_REFERENCE)
            .build();
        pcsCaseEntity.setClaims(new ArrayList<>(List.of(claimEntity)));
        return pcsCaseEntity;
    }

    @SuppressWarnings("SameParameterValue")
    private List<SchedulableInstance<?>> getScheduledTasks(TaskDescriptor<?> taskDescriptor) {
        verify(schedulerClient, atLeast(0)).scheduleIfNotExists(schedulableInstanceCaptor.capture());
        return schedulableInstanceCaptor.getAllValues().stream()
            .filter(schedulableInstance -> schedulableInstance.getTaskName().equals(taskDescriptor.getTaskName()))
            .toList();
    }
}
