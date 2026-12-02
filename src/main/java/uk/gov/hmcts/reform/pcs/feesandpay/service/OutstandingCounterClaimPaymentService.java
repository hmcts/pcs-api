package uk.gov.hmcts.reform.pcs.feesandpay.service;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.CounterClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeePaymentRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.DefendantAccessValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.CounterClaimFeeCalculator;
import uk.gov.hmcts.reform.pcs.exception.FeePaymentNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.OutstandingCounterClaimPayment;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * Resolves outstanding (unpaid) counterclaim fee payment details for a defendant.
 * Used by the citizen dashboard notification and fee-screen resume API.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class OutstandingCounterClaimPaymentService {

    private final CounterClaimRepository counterClaimRepository;
    private final FeePaymentRepository feePaymentRepository;
    private final PcsCaseService pcsCaseService;
    private final DefendantAccessValidator defendantAccessValidator;
    private final CounterClaimFeeCalculator counterClaimFeeCalculator;
    private final PaymentService paymentService;
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public Optional<OutstandingCounterClaimPayment> findOutstandingPaymentForParty(long caseReference, UUID partyId) {
        if (partyId == null) {
            return Optional.empty();
        }

        return findPendingPayment(caseReference, partyId)
            .map(pending -> toOutstandingPayment(pending.feePayment(), pending.counterClaim()));
    }

    @Transactional
    public OutstandingCounterClaimPayment getOutstandingForDefendant(long caseReference, String idamUserId) {
        PcsCaseEntity caseEntity = pcsCaseService.loadCase(caseReference);
        PartyEntity defendant = defendantAccessValidator.validateAndGetDefendant(caseEntity, idamUserId);

        PendingPayment pending = findPendingPayment(caseReference, defendant.getId())
            .orElseThrow(() -> new FeePaymentNotFoundException(
                "No outstanding counterclaim payment found for case " + caseReference
            ));
        alignWithCurrentFee(pending.counterClaim(), pending.feePayment());
        return toOutstandingPayment(pending.feePayment(), pending.counterClaim());
    }

    private Optional<PendingPayment> findPendingPayment(long caseReference, UUID partyId) {
        return counterClaimRepository
            .findFirstByPcsCaseCaseReferenceAndPartyIdAndStatusOrderByClaimSubmittedDateDesc(
                caseReference,
                partyId,
                CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED
            )
            .filter(this::isPaymentRequired)
            .flatMap(counterClaim -> feePaymentRepository.findByRelatedEntityId(counterClaim.getId())
                .filter(this::hasPayableServiceRequest)
                .map(feePayment -> new PendingPayment(counterClaim, feePayment)));
    }

    private void alignWithCurrentFee(CounterClaimEntity counterClaim, FeePaymentEntity feePayment) {
        if (counterClaim.getClaimType() == null) {
            return;
        }
        FeeDetails current;
        try {
            current = counterClaimFeeCalculator.getFeeDetails(toFeeLookupClaim(counterClaim));
        } catch (RuntimeException e) {
            log.warn("Could not look up the current counterclaim fee. The stored service request will be used", e);
            return;
        }
        if (current.getFeeAmount() == null
            || feePayment.getAmount() == null
            || current.getFeeAmount().compareTo(feePayment.getAmount()) == 0) {
            return;
        }
        try {
            paymentService.replaceUnpaidServiceRequest(feePayment, current);
        } catch (RuntimeException e) {
            log.warn("Could not replace the counterclaim service request. The stored one will be used", e);
            return;
        }
        entityManager.refresh(feePayment);
    }

    private static CounterClaim toFeeLookupClaim(CounterClaimEntity counterClaim) {
        return CounterClaim.builder()
            .claimType(counterClaim.getClaimType())
            .isClaimAmountKnown(counterClaim.getIsClaimAmountKnown())
            .claimAmount(counterClaim.getClaimAmount())
            .estimatedMaxClaimAmount(counterClaim.getEstimatedMaxClaimAmount())
            .build();
    }

    private static OutstandingCounterClaimPayment toOutstandingPayment(FeePaymentEntity feePayment,
                                                                       CounterClaimEntity counterClaim) {
        return OutstandingCounterClaimPayment.builder()
            .serviceRequestReference(feePayment.getServiceRequestReference())
            .feeAmount(feePayment.getAmount())
            .counterClaimAmountInPence(toCounterClaimAmountInPence(counterClaim))
            .counterClaimType(toCounterClaimType(counterClaim))
            .build();
    }

    private static String toCounterClaimType(CounterClaimEntity counterClaim) {
        CounterClaimType claimType = counterClaim.getClaimType();
        return claimType != null ? claimType.name() : null;
    }

    private static String toCounterClaimAmountInPence(CounterClaimEntity counterClaim) {
        if (counterClaim.getClaimType() == CounterClaimType.SOMETHING_ELSE) {
            return null;
        }

        BigDecimal amountInPounds = null;
        if (counterClaim.getIsClaimAmountKnown() == VerticalYesNo.YES) {
            amountInPounds = counterClaim.getClaimAmount();
        } else if (counterClaim.getIsClaimAmountKnown() == VerticalYesNo.NO) {
            amountInPounds = counterClaim.getEstimatedMaxClaimAmount();
        }

        if (amountInPounds == null) {
            return null;
        }

        return amountInPounds.movePointRight(2).toPlainString();
    }

    private boolean isPaymentRequired(CounterClaimEntity counterClaim) {
        return !StringUtils.hasText(counterClaim.getHwfReferenceNumber());
    }

    private boolean hasPayableServiceRequest(FeePaymentEntity feePayment) {
        String serviceRequestReference = feePayment.getServiceRequestReference();
        return serviceRequestReference != null
            && !serviceRequestReference.isBlank()
            && feePayment.getAmount() != null;
    }

    private record PendingPayment(CounterClaimEntity counterClaim, FeePaymentEntity feePayment) {
    }
}
