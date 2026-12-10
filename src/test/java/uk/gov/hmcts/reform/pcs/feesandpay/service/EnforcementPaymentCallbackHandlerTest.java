package uk.gov.hmcts.reform.pcs.feesandpay.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnforcementPaymentCallbackHandlerTest {

    private static final UUID ENFORCEMENT_APPLICATION_ID = UUID.randomUUID();

    @Mock
    private EnforcementOrderRepository enforcementOrderRepository;
    @Mock
    private PaymentStatusCallback paymentStatusCallback;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private EnforcementNotificationService enforcementNotificationService;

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
        return FeePaymentEntity.builder()
            .relatedEntityId(ENFORCEMENT_APPLICATION_ID)
            .paymentStatus(paymentStatus)
            .build();
    }
}
