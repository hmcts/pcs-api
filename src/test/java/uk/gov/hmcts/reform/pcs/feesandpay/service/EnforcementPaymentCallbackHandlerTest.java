package uk.gov.hmcts.reform.pcs.feesandpay.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.RiskProfileEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WritEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.riskassessment.RiskAssessmentScheduler;
import uk.gov.hmcts.reform.pcs.ccd.service.warrantofpossession.WarrantOfPossessionScheduler;
import uk.gov.hmcts.reform.pcs.ccd.service.writofpossession.WritOfPossessionScheduler;
import uk.gov.hmcts.reform.pcs.exception.EnforcementApplicationNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatusCallback;
import uk.gov.hmcts.reform.pcs.notify.service.EnforcementNotificationService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnforcementPaymentCallbackHandlerTest {

    private static final UUID ENFORCEMENT_APPLICATION_ID = UUID.randomUUID();
    private static final long CASE_REFERENCE = 1234567812345678L;

    @Mock
    private EnforcementOrderRepository enforcementOrderRepository;
    @Mock
    private PaymentStatusCallback paymentStatusCallback;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private EnforcementNotificationService enforcementNotificationService;
    @Mock
    private WritOfPossessionScheduler writOfPossessionScheduler;
    @Mock
    private WarrantOfPossessionScheduler warrantOfPossessionScheduler;
    @Mock
    private RiskAssessmentScheduler riskAssessmentScheduler;

    @InjectMocks
    private EnforcementPaymentCallbackHandler underTest;

    @Test
    void shouldMoveEnforcementApplicationToCaseProgressionWhenPaymentIsPaid() {
        EnforcementOrderEntity order = pendingOrder();

        handlePaidPayment();

        assertThat(order.getState()).isEqualTo(EnforcementState.CASE_PROGRESSION);
        verify(enforcementOrderRepository).save(order);
    }

    @Test
    void shouldScheduleTheWritOfPossessionWhenAWritApplicationIsPaid() {
        UUID enforcementApplicationId = UUID.randomUUID();
        EnforcementOrderEntity enforcementOrderEntity = enforcementOrder(
            enforcementApplicationId, EnforcementState.PENDING_CASE_ISSUED);
        enforcementOrderEntity.getPcsCase().setCaseReference(CASE_REFERENCE);
        enforcementOrderEntity.setWritDetails(new WritEntity());
        when(enforcementOrderRepository.findById(enforcementApplicationId))
            .thenReturn(Optional.of(enforcementOrderEntity));
        FeePaymentEntity feePaymentEntity = feePayment(enforcementApplicationId, PaymentStatus.PAID);

        underTest.handle(paymentStatusCallback, feePaymentEntity, null);

        verify(writOfPossessionScheduler).scheduleWritOfPossessionGeneration(CASE_REFERENCE, enforcementApplicationId);
    }

    @Test
    void shouldScheduleTheWarrantAndRiskAssessmentWhenAWarrantApplicationIsPaid() {
        UUID enforcementApplicationId = UUID.randomUUID();
        EnforcementOrderEntity enforcementOrderEntity = enforcementOrder(
            enforcementApplicationId, EnforcementState.PENDING_CASE_ISSUED);
        enforcementOrderEntity.getPcsCase().setCaseReference(CASE_REFERENCE);
        enforcementOrderEntity.setWarrantDetails(new WarrantEntity());
        enforcementOrderEntity.setRiskProfileDetails(new RiskProfileEntity());
        when(enforcementOrderRepository.findById(enforcementApplicationId))
            .thenReturn(Optional.of(enforcementOrderEntity));
        FeePaymentEntity feePaymentEntity = feePayment(enforcementApplicationId, PaymentStatus.PAID);

        underTest.handle(paymentStatusCallback, feePaymentEntity, null);

        verify(warrantOfPossessionScheduler)
            .scheduleWarrantOfPossessionGeneration(CASE_REFERENCE, enforcementApplicationId);
        verify(riskAssessmentScheduler).scheduleRiskAssessmentGeneration(CASE_REFERENCE, enforcementApplicationId);
        verifyNoInteractions(writOfPossessionScheduler);
    }

    @Test
    void shouldNotScheduleTheRiskAssessmentWhenTheWarrantHasNoRiskProfile() {
        UUID enforcementApplicationId = UUID.randomUUID();
        EnforcementOrderEntity enforcementOrderEntity = enforcementOrder(
            enforcementApplicationId, EnforcementState.PENDING_CASE_ISSUED);
        enforcementOrderEntity.getPcsCase().setCaseReference(CASE_REFERENCE);
        enforcementOrderEntity.setWarrantDetails(new WarrantEntity());
        when(enforcementOrderRepository.findById(enforcementApplicationId))
            .thenReturn(Optional.of(enforcementOrderEntity));
        FeePaymentEntity feePaymentEntity = feePayment(enforcementApplicationId, PaymentStatus.PAID);

        underTest.handle(paymentStatusCallback, feePaymentEntity, null);

        verify(warrantOfPossessionScheduler)
            .scheduleWarrantOfPossessionGeneration(CASE_REFERENCE, enforcementApplicationId);
        verifyNoInteractions(riskAssessmentScheduler);
    }

    @Test
    void shouldNotScheduleTheWritOfPossessionWhenAlreadyInCaseProgression() {
        UUID enforcementApplicationId = UUID.randomUUID();
        FeePaymentEntity feePaymentEntity = feePayment(enforcementApplicationId, PaymentStatus.PAID);
        EnforcementOrderEntity enforcementOrderEntity = enforcementOrder(
            enforcementApplicationId, EnforcementState.CASE_PROGRESSION);
        enforcementOrderEntity.setWritDetails(new WritEntity());
        when(enforcementOrderRepository.findById(enforcementApplicationId))
            .thenReturn(Optional.of(enforcementOrderEntity));

        underTest.handle(paymentStatusCallback, feePaymentEntity, null);

        verify(writOfPossessionScheduler, never()).scheduleWritOfPossessionGeneration(anyLong(), any());
    }

    @Test
    void shouldNotChangeStateWhenPaymentIsPaidButStateIsNotPendingCaseIssued() {
        EnforcementOrderEntity order = pendingOrder();
        order.setState(EnforcementState.CASE_PROGRESSION);

        handlePaidPayment();

        verify(enforcementOrderRepository, never()).save(order);
        verifyNoInteractions(enforcementNotificationService);
    }

    @Test
    void shouldNotLookUpEnforcementApplicationWhenPaymentIsNotPaid() {
        underTest.handle(paymentStatusCallback, feePayment(PaymentStatus.NOT_PAID), null);

        verify(enforcementOrderRepository, never()).findById(any());
        verifyNoInteractions(enforcementNotificationService);
    }

    @Test
    void shouldThrowExceptionWhenEnforcementApplicationIsNotFound() {
        when(enforcementOrderRepository.findById(ENFORCEMENT_APPLICATION_ID)).thenReturn(Optional.empty());

        Throwable throwable = catchThrowable(this::handlePaidPayment);

        assertThat(throwable).isInstanceOf(EnforcementApplicationNotFoundException.class);
    }

    @Test
    @DisplayName("A paid application sends the submitted email while the enforcement flag is on")
    void givenPaidAndEnforcementFlagOn_whenHandle_thenSendApplicationSubmittedEmail() {
        EnforcementOrderEntity order = pendingOrder();
        when(featureToggleService.isEnabled(FeatureFlag.ENFORCEMENT)).thenReturn(true);

        handlePaidPayment();

        verify(enforcementNotificationService).sendApplicationSubmittedEmail(order);
    }

    @Test
    @DisplayName("No submitted email is sent while the enforcement flag is off")
    void givenPaidAndEnforcementFlagOff_whenHandle_thenDoNotSendEmail() {
        pendingOrder();
        when(featureToggleService.isEnabled(FeatureFlag.ENFORCEMENT)).thenReturn(false);

        handlePaidPayment();

        verifyNoInteractions(enforcementNotificationService);
    }

    @Test
    @DisplayName("A failure while sending the email does not stop the payment update")
    void givenEmailSendingFails_whenHandle_thenStateIsStillUpdated() {
        EnforcementOrderEntity order = pendingOrder();
        when(featureToggleService.isEnabled(FeatureFlag.ENFORCEMENT)).thenReturn(true);
        doThrow(new IllegalArgumentException("Missing legacy template"))
            .when(enforcementNotificationService).sendApplicationSubmittedEmail(order);

        Throwable throwable = catchThrowable(this::handlePaidPayment);

        assertThat(throwable).isNull();
        assertThat(order.getState()).isEqualTo(EnforcementState.CASE_PROGRESSION);
        verify(enforcementOrderRepository).save(order);
    }

    private EnforcementOrderEntity pendingOrder() {
        EnforcementOrderEntity order = new EnforcementOrderEntity();
        order.setId(ENFORCEMENT_APPLICATION_ID);
        order.setState(EnforcementState.PENDING_CASE_ISSUED);
        when(enforcementOrderRepository.findById(ENFORCEMENT_APPLICATION_ID)).thenReturn(Optional.of(order));
        return order;
    }

    private void handlePaidPayment() {
        underTest.handle(paymentStatusCallback, feePayment(PaymentStatus.PAID), null);
    }

    private static FeePaymentEntity feePayment(PaymentStatus paymentStatus) {
        return feePayment(ENFORCEMENT_APPLICATION_ID, paymentStatus);
    }

    private static FeePaymentEntity feePayment(UUID enforcementApplicationId, PaymentStatus paymentStatus) {
        return FeePaymentEntity.builder()
            .relatedEntityId(enforcementApplicationId)
            .paymentStatus(paymentStatus)
            .build();
    }

    private static EnforcementOrderEntity enforcementOrder(UUID id, EnforcementState state) {
        EnforcementOrderEntity entity = new EnforcementOrderEntity();
        entity.setId(id);
        entity.setState(state);
        entity.setPcsCase(new PcsCaseEntity());
        return entity;
    }
}
