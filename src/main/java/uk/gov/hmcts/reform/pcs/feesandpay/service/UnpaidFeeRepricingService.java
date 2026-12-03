package uk.gov.hmcts.reform.pcs.feesandpay.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.payments.response.PaymentServiceResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaim;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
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

import java.util.Objects;
import java.util.Optional;

@Slf4j
@Service
public class UnpaidFeeRepricingService {

    private final FeePaymentRepository feePaymentRepository;
    private final CounterClaimRepository counterClaimRepository;
    private final GenAppRepository genAppRepository;
    private final FeeService feeService;
    private final CounterClaimFeeCalculator counterClaimFeeCalculator;
    private final GenAppFeeCalculator genAppFeeCalculator;
    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    public UnpaidFeeRepricingService(
        FeePaymentRepository feePaymentRepository,
        CounterClaimRepository counterClaimRepository,
        GenAppRepository genAppRepository,
        FeeService feeService,
        CounterClaimFeeCalculator counterClaimFeeCalculator,
        GenAppFeeCalculator genAppFeeCalculator,
        PaymentService paymentService,
        ObjectMapper objectMapper,
        PlatformTransactionManager transactionManager
    ) {
        this.feePaymentRepository = feePaymentRepository;
        this.counterClaimRepository = counterClaimRepository;
        this.genAppRepository = genAppRepository;
        this.feeService = feeService;
        this.counterClaimFeeCalculator = counterClaimFeeCalculator;
        this.genAppFeeCalculator = genAppFeeCalculator;
        this.paymentService = paymentService;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public void repriceUnpaidServiceRequests() {
        for (Integer feePaymentId : feePaymentRepository.findIdsEligibleForFeeRepricing()) {
            try {
                transactionTemplate.executeWithoutResult(status -> reprice(feePaymentId));
            } catch (RuntimeException e) {
                log.error("Failed to reprice fee payment {}", feePaymentId, e);
            }
        }
    }

    private void reprice(Integer feePaymentId) {
        FeePaymentEntity feePayment = feePaymentRepository.findByIdForUpdate(feePaymentId)
            .orElseThrow(() -> new IllegalStateException("Fee payment " + feePaymentId + " was not found"));
        if (feePayment.getPaymentStatus() == PaymentStatus.PAID
            || feePayment.getPaymentStatus() == PaymentStatus.PARTIALLY_PAID) {
            return;
        }
        if (feePayment.getPaymentCallbackHandlerType() == PaymentCallbackHandlerType.ENFORCEMENT) {
            log.info("Skipping fee payment {} because enforcement is not re-priced", feePaymentId);
            return;
        }

        Optional<FeeDetails> updatedFee = currentFee(feePayment);
        if (updatedFee.isEmpty()) {
            log.info(
                "Skipping fee payment {} because general application {} has no fee",
                feePaymentId,
                feePayment.getRelatedEntityId()
            );
            return;
        }

        FeesAndPayTaskData taskData = readTaskData(feePayment);
        if (sameAmountAndCode(taskData.getFeeDetails(), updatedFee.get())) {
            return;
        }

        FeesAndPayTaskData updatedTaskData = taskData.toBuilder().feeDetails(updatedFee.get()).build();
        PaymentServiceResponse response = paymentService.createServiceRequestInPayments(updatedTaskData);
        String newReference = response.getServiceRequestReference();
        String replacedReference = feePayment.getServiceRequestReference();
        log.info(
            "Created service request {} for fee payment {}. Keeping replaced service request {}",
            newReference,
            feePaymentId,
            replacedReference
        );
        feePayment.keepReplacedServiceRequest(replacedReference);
        feePayment.setServiceRequestReference(newReference);
        feePayment.setAmount(updatedFee.get().getFeeAmount());
        feePayment.setTaskData(writeTaskData(updatedTaskData));
        feePaymentRepository.save(feePayment);
    }

    private Optional<FeeDetails> currentFee(FeePaymentEntity feePayment) {
        if (feePayment.getPaymentCallbackHandlerType() == PaymentCallbackHandlerType.CLAIM) {
            return Optional.of(feeService.getFee(FeeType.CASE_ISSUE_FEE));
        }
        if (feePayment.getPaymentCallbackHandlerType() == PaymentCallbackHandlerType.GEN_APP_ISSUE) {
            return genAppFeeCalculator.getApplicationFeeDetails(generalApplication(feePayment));
        }
        return Optional.of(counterClaimFeeCalculator.getFeeDetails(counterClaim(feePayment)));
    }

    private GenAppEntity generalApplication(FeePaymentEntity feePayment) {
        return genAppRepository.findById(feePayment.getRelatedEntityId())
            .orElseThrow(() -> new IllegalStateException(
                "General application " + feePayment.getRelatedEntityId() + " was not found"));
    }

    private CounterClaim counterClaim(FeePaymentEntity feePayment) {
        CounterClaimEntity entity = counterClaimRepository.findById(feePayment.getRelatedEntityId())
            .orElseThrow(() -> new IllegalStateException(
                "Counterclaim " + feePayment.getRelatedEntityId() + " was not found"));
        return CounterClaim.builder()
            .claimType(entity.getClaimType())
            .isClaimAmountKnown(entity.getIsClaimAmountKnown())
            .claimAmount(entity.getClaimAmount())
            .estimatedMaxClaimAmount(entity.getEstimatedMaxClaimAmount())
            .build();
    }

    private FeesAndPayTaskData readTaskData(FeePaymentEntity feePayment) {
        try {
            return objectMapper.readValue(feePayment.getTaskData(), FeesAndPayTaskData.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Fee payment " + feePayment.getId() + " has unreadable task data", e);
        }
    }

    private String writeTaskData(FeesAndPayTaskData taskData) {
        try {
            return objectMapper.writeValueAsString(taskData);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to write fee payment task data", e);
        }
    }

    private static boolean sameAmountAndCode(FeeDetails stored, FeeDetails updated) {
        if (stored == null || stored.getFeeAmount() == null || updated.getFeeAmount() == null) {
            return false;
        }
        return stored.getFeeAmount().compareTo(updated.getFeeAmount()) == 0
            && Objects.equals(stored.getCode(), updated.getCode());
    }

}
