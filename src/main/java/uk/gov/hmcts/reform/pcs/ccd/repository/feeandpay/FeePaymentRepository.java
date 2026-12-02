package uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus;

import java.time.LocalDateTime;
import java.util.Collection;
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
     * hold a copy loaded before the lock, and that copy can miss a payment that has since started.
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

    /**
     * Marks this service request as started. A row that is already paid, or that now points at a
     * different service request, is left unchanged. Returns the number of rows updated.
     */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("""
        UPDATE FeePaymentEntity f
        SET f.paymentStatus = :status, f.lastModified = :lastModified
        WHERE f.id = :id
          AND f.serviceRequestReference = :serviceRequestReference
          AND (f.paymentStatus IS NULL OR f.paymentStatus NOT IN :blockedStatuses)
        """)
    int markPaymentStartedIfUnpaid(@Param("id") Integer id,
                                   @Param("serviceRequestReference") String serviceRequestReference,
                                   @Param("status") PaymentStatus status,
                                   @Param("lastModified") LocalDateTime lastModified,
                                   @Param("blockedStatuses") Collection<PaymentStatus> blockedStatuses);

}
