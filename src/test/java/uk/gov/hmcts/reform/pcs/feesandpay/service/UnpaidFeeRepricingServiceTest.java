package uk.gov.hmcts.reform.pcs.feesandpay.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import uk.gov.hmcts.reform.payments.response.PaymentServiceResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimType;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.ReplacedServiceRequestEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.CounterClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.GenAppRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeePaymentRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppFeeCalculator;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.CounterClaimFeeCalculator;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeesAndPayTaskData;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UnpaidFeeRepricingServiceTest {

    private static final int FEE_PAYMENT_ID = 7;

    @Mock
    private FeePaymentRepository feePaymentRepository;
    @Mock
    private CounterClaimRepository counterClaimRepository;
    @Mock
    private GenAppRepository genAppRepository;
    @Mock
    private FeeService feeService;
    @Mock
    private CounterClaimFeeCalculator counterClaimFeeCalculator;
    @Mock
    private GenAppFeeCalculator genAppFeeCalculator;
    @Mock
    private PaymentService paymentService;
    @Mock
    private ObjectMapper objectMapper;
    @Mock
    private PlatformTransactionManager transactionManager;

    private UnpaidFeeRepricingService underTest;

    @BeforeEach
    void setUp() {
        when(transactionManager.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
        underTest = new UnpaidFeeRepricingService(
            feePaymentRepository,
            counterClaimRepository,
            genAppRepository,
            feeService,
            counterClaimFeeCalculator,
            genAppFeeCalculator,
            paymentService,
            objectMapper,
            transactionManager
        );
    }

    @Test
    void shouldSkipAPaidRow() throws Exception {
        FeePaymentEntity feePayment = claimPayment(PaymentStatus.PAID, "SR-OLD");
        eligible(feePayment);

        underTest.repriceUnpaidServiceRequests();

        verify(objectMapper, never()).readValue(anyString(), eq(FeesAndPayTaskData.class));
        verify(paymentService, never()).createServiceRequestInPayments(any());
        assertThat(feePayment.getServiceRequestReference()).isEqualTo("SR-OLD");
    }

    @Test
    void shouldSkipWhenTheAmountAndFeeCodeAlreadyMatch() throws Exception {
        FeePaymentEntity feePayment = claimPayment(null, "SR-OLD");
        eligible(feePayment);
        when(objectMapper.readValue(feePayment.getTaskData(), FeesAndPayTaskData.class))
            .thenReturn(taskData(fee("FEE0412", "404.00", 4), PaymentCallbackHandlerType.CLAIM));
        when(feeService.getFee(FeeType.CASE_ISSUE_FEE)).thenReturn(fee("FEE0412", "404.00", 5));

        underTest.repriceUnpaidServiceRequests();

        verify(paymentService, never()).createServiceRequestInPayments(any());
        assertThat(feePayment.getServiceRequestReference()).isEqualTo("SR-OLD");
    }

    @Test
    void shouldReplaceTheServiceRequestWhenTheClaimFeeChanges() throws Exception {
        FeePaymentEntity feePayment = claimPayment(PaymentStatus.NOT_PAID, "SR-OLD");
        feePayment.keepReplacedServiceRequest("SR-OLDER");
        FeesAndPayTaskData stored = taskData(fee("FEE0412", "404.00", 4), PaymentCallbackHandlerType.CLAIM);
        FeeDetails updated = fee("FEE0412", "455.00", 5);
        eligible(feePayment);
        when(objectMapper.readValue(feePayment.getTaskData(), FeesAndPayTaskData.class)).thenReturn(stored);
        when(feeService.getFee(FeeType.CASE_ISSUE_FEE)).thenReturn(updated);
        when(objectMapper.writeValueAsString(any())).thenReturn("{\"fee\":455}");
        when(paymentService.createServiceRequestInPayments(any())).thenReturn(
            PaymentServiceResponse.builder().serviceRequestReference("SR-NEW").build());

        underTest.repriceUnpaidServiceRequests();

        assertThat(feePayment.getServiceRequestReference()).isEqualTo("SR-NEW");
        assertThat(feePayment.getReplacedServiceRequests())
            .extracting(ReplacedServiceRequestEntity::getServiceRequestReference)
            .containsExactly("SR-OLDER", "SR-OLD");
        assertThat(feePayment.getAmount()).isEqualByComparingTo("455.00");
        assertThat(feePayment.getTaskData()).isEqualTo("{\"fee\":455}");
        verify(feePaymentRepository).save(feePayment);
    }

    @Test
    void shouldPriceACounterclaimFromTheSavedAmount() throws Exception {
        UUID counterclaimId = UUID.randomUUID();
        FeePaymentEntity feePayment = FeePaymentEntity.builder()
            .id(FEE_PAYMENT_ID)
            .serviceRequestReference("SR-CC")
            .taskData("{}")
            .paymentCallbackHandlerType(PaymentCallbackHandlerType.COUNTER_CLAIM_ISSUE)
            .relatedEntityId(counterclaimId)
            .build();
        CounterClaimEntity counterclaim = CounterClaimEntity.builder()
            .id(counterclaimId)
            .claimType(CounterClaimType.PAYMENT_OR_COMPENSATION)
            .isClaimAmountKnown(VerticalYesNo.YES)
            .claimAmount(new BigDecimal("2500.00"))
            .build();
        eligible(feePayment);
        when(objectMapper.readValue(feePayment.getTaskData(), FeesAndPayTaskData.class))
            .thenReturn(taskData(fee("FEE0001", "100.00", 1), PaymentCallbackHandlerType.COUNTER_CLAIM_ISSUE));
        when(counterClaimRepository.findById(counterclaimId)).thenReturn(Optional.of(counterclaim));
        when(counterClaimFeeCalculator.getFeeDetails(any())).thenReturn(fee("FEE0002", "150.00", 2));
        when(objectMapper.writeValueAsString(any())).thenReturn("{\"fee\":150}");
        when(paymentService.createServiceRequestInPayments(any())).thenReturn(
            PaymentServiceResponse.builder().serviceRequestReference("SR-CC-NEW").build());

        underTest.repriceUnpaidServiceRequests();

        ArgumentCaptor<CounterClaim> priced = ArgumentCaptor.forClass(CounterClaim.class);
        verify(counterClaimFeeCalculator).getFeeDetails(priced.capture());
        assertThat(priced.getValue().getClaimType()).isEqualTo(CounterClaimType.PAYMENT_OR_COMPENSATION);
        assertThat(priced.getValue().getIsClaimAmountKnown()).isEqualTo(VerticalYesNo.YES);
        assertThat(priced.getValue().getClaimAmount()).isEqualByComparingTo("2500.00");
        assertThat(feePayment.getServiceRequestReference()).isEqualTo("SR-CC-NEW");
        assertThat(feePayment.getReplacedServiceRequests())
            .extracting(ReplacedServiceRequestEntity::getServiceRequestReference)
            .containsExactly("SR-CC");
    }

    @Test
    void shouldLeaveAGeneralApplicationUnchangedWhenItHasNoFee() throws Exception {
        UUID genAppId = UUID.randomUUID();
        FeePaymentEntity feePayment = genAppPayment(genAppId, "SR-GA");
        GenAppEntity genApp = GenAppEntity.builder().id(genAppId).build();
        eligible(feePayment);
        when(genAppRepository.findById(genAppId)).thenReturn(Optional.of(genApp));
        when(genAppFeeCalculator.getApplicationFeeDetails(genApp)).thenReturn(Optional.empty());

        underTest.repriceUnpaidServiceRequests();

        verify(objectMapper, never()).readValue(anyString(), eq(FeesAndPayTaskData.class));
        verify(paymentService, never()).createServiceRequestInPayments(any());
        assertThat(feePayment.getServiceRequestReference()).isEqualTo("SR-GA");
        assertThat(feePayment.getReplacedServiceRequests()).isEmpty();
        verify(feePaymentRepository, never()).save(any());
    }

    @Test
    void shouldReplaceTheServiceRequestWhenTheGeneralApplicationFeeChanges() throws Exception {
        UUID genAppId = UUID.randomUUID();
        FeePaymentEntity feePayment = genAppPayment(genAppId, "SR-GA");
        GenAppEntity genApp = GenAppEntity.builder().id(genAppId).build();
        FeeDetails updated = fee("FEE0003", "313.00", 2);
        eligible(feePayment);
        when(genAppRepository.findById(genAppId)).thenReturn(Optional.of(genApp));
        when(genAppFeeCalculator.getApplicationFeeDetails(genApp)).thenReturn(Optional.of(updated));
        when(objectMapper.readValue(feePayment.getTaskData(), FeesAndPayTaskData.class))
            .thenReturn(taskData(fee("FEE0003", "275.00", 1), PaymentCallbackHandlerType.GEN_APP_ISSUE));
        when(objectMapper.writeValueAsString(any())).thenReturn("{\"fee\":313}");
        when(paymentService.createServiceRequestInPayments(any())).thenReturn(
            PaymentServiceResponse.builder().serviceRequestReference("SR-GA-NEW").build());

        underTest.repriceUnpaidServiceRequests();

        assertThat(feePayment.getServiceRequestReference()).isEqualTo("SR-GA-NEW");
        assertThat(feePayment.getReplacedServiceRequests())
            .extracting(ReplacedServiceRequestEntity::getServiceRequestReference)
            .containsExactly("SR-GA");
        assertThat(feePayment.getAmount()).isEqualByComparingTo("313.00");
        verify(feePaymentRepository).save(feePayment);
    }

    @Test
    void shouldLeaveEnforcementUnchanged() {
        FeePaymentEntity feePayment = FeePaymentEntity.builder()
            .id(FEE_PAYMENT_ID)
            .serviceRequestReference("SR-ENF")
            .taskData("{}")
            .paymentCallbackHandlerType(PaymentCallbackHandlerType.ENFORCEMENT)
            .build();
        eligible(feePayment);

        underTest.repriceUnpaidServiceRequests();

        verify(paymentService, never()).createServiceRequestInPayments(any());
        verify(genAppFeeCalculator, never()).getApplicationFeeDetails(any(GenAppEntity.class));
        assertThat(feePayment.getServiceRequestReference()).isEqualTo("SR-ENF");
    }

    @Test
    void shouldLeaveTheRowWhenCreatingTheServiceRequestFails() throws Exception {
        FeePaymentEntity feePayment = claimPayment(null, "SR-OLD");
        eligible(feePayment);
        when(objectMapper.readValue(feePayment.getTaskData(), FeesAndPayTaskData.class))
            .thenReturn(taskData(fee("FEE0412", "404.00", 4), PaymentCallbackHandlerType.CLAIM));
        when(feeService.getFee(FeeType.CASE_ISSUE_FEE)).thenReturn(fee("FEE0412", "455.00", 5));
        when(paymentService.createServiceRequestInPayments(any())).thenThrow(new IllegalStateException("Pay is down"));

        underTest.repriceUnpaidServiceRequests();

        assertThat(feePayment.getServiceRequestReference()).isEqualTo("SR-OLD");
        assertThat(feePayment.getReplacedServiceRequests()).isEmpty();
        verify(feePaymentRepository, never()).save(any());
    }

    private void eligible(FeePaymentEntity feePayment) {
        when(feePaymentRepository.findIdsEligibleForFeeRepricing()).thenReturn(List.of(FEE_PAYMENT_ID));
        when(feePaymentRepository.findByIdForUpdate(FEE_PAYMENT_ID)).thenReturn(Optional.of(feePayment));
    }

    private static FeePaymentEntity genAppPayment(UUID genAppId, String reference) {
        return FeePaymentEntity.builder()
            .id(FEE_PAYMENT_ID)
            .serviceRequestReference(reference)
            .taskData("{}")
            .paymentCallbackHandlerType(PaymentCallbackHandlerType.GEN_APP_ISSUE)
            .relatedEntityId(genAppId)
            .build();
    }

    private static FeePaymentEntity claimPayment(PaymentStatus status, String reference) {
        return FeePaymentEntity.builder()
            .id(FEE_PAYMENT_ID)
            .paymentStatus(status)
            .serviceRequestReference(reference)
            .taskData("{}")
            .paymentCallbackHandlerType(PaymentCallbackHandlerType.CLAIM)
            .build();
    }

    private static FeesAndPayTaskData taskData(FeeDetails feeDetails, PaymentCallbackHandlerType handlerType) {
        return FeesAndPayTaskData.builder()
            .feeDetails(feeDetails)
            .caseReference(100L)
            .ccdCaseNumber("100")
            .responsiblePartyName("Claimant")
            .paymentCallbackHandlerType(handlerType)
            .build();
    }

    private static FeeDetails fee(String code, String amount, int version) {
        return FeeDetails.builder()
            .code(code)
            .description("Fee")
            .feeAmount(new BigDecimal(amount))
            .version(version)
            .build();
    }

}
