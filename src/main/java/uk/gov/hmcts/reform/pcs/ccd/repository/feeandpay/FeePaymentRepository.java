package uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FeePaymentRepository extends JpaRepository<FeePaymentEntity, Integer> {

    Optional<FeePaymentEntity> findByServiceRequestReference(String serviceRequestReference);

    Optional<FeePaymentEntity> findByRelatedEntityId(UUID relatedEntityId);

    /**
     * Adds a write lock on the fee payment row so a duplicate delivery of the same payment webhook
     * waits for the in-flight transaction to commit, rather than reading the same pre-update state.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "15000"))
    @Query("select f from FeePaymentEntity f where f.serviceRequestReference = :serviceRequestReference")
    Optional<FeePaymentEntity> findByServiceRequestReferenceForUpdate(
        @Param("serviceRequestReference") String serviceRequestReference);

    /**
     * Locks the fee payment row. The caller refreshes it afterwards: this transaction may already
     * hold a copy loaded before the lock, and that copy can miss a change made by another request.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "15000"))
    @Query("select f from FeePaymentEntity f where f.id = :id")
    Optional<FeePaymentEntity> findByIdForUpdate(@Param("id") Integer id);

    @Query("select f.claim.pcsCase.caseReference from FeePaymentEntity f "
        + "where f.serviceRequestReference = :serviceRequestReference")
    Optional<Long> findCaseReference(@Param("serviceRequestReference") String serviceRequestReference);

    boolean existsByServiceRequestReferenceAndPaymentStatusAndExternalReference(
        String serviceRequestReference, PaymentStatus paymentStatus, String externalReference);

    @Query("""
        select f from FeePaymentEntity f
        where f.paymentCallbackHandlerType = :handlerType
          and f.claim.claimIssuedDate is null
          and f.helpWithFees is null
          and (f.paymentStatus is null or f.paymentStatus = :notPaid)
          and f.serviceRequestReference is not null
          and f.serviceRequestReference <> ''
          and f.amount is not null
        """)
    List<FeePaymentEntity> findUnpaidUnissuedClaimPayments(
        @Param("handlerType") PaymentCallbackHandlerType handlerType,
        @Param("notPaid") PaymentStatus notPaid);

    @Query("""
        select f from FeePaymentEntity f, CounterClaimEntity c
        where f.relatedEntityId = c.id
          and f.paymentCallbackHandlerType = :handlerType
          and c.status = :pending
          and (c.hwfReferenceNumber is null or c.hwfReferenceNumber = '')
          and (f.paymentStatus is null or f.paymentStatus = :notPaid)
          and f.serviceRequestReference is not null
          and f.serviceRequestReference <> ''
          and f.amount is not null
        """)
    List<FeePaymentEntity> findUnpaidPendingCounterClaimPayments(
        @Param("handlerType") PaymentCallbackHandlerType handlerType,
        @Param("pending") CounterClaimState pending,
        @Param("notPaid") PaymentStatus notPaid);

    @Query("""
        select f from FeePaymentEntity f, GenAppEntity g
        where f.relatedEntityId = g.id
          and f.paymentCallbackHandlerType = :handlerType
          and g.state = :pending
          and (f.paymentStatus is null or f.paymentStatus = :notPaid)
          and f.serviceRequestReference is not null
          and f.serviceRequestReference <> ''
          and f.amount is not null
        """)
    List<FeePaymentEntity> findUnpaidPendingGeneralApplicationPayments(
        @Param("handlerType") PaymentCallbackHandlerType handlerType,
        @Param("pending") GenAppState pending,
        @Param("notPaid") PaymentStatus notPaid);

}
