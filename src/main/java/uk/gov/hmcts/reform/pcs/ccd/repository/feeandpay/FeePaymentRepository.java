package uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus;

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

    @Query("select f.claim.pcsCase.caseReference from FeePaymentEntity f "
        + "where f.serviceRequestReference = :serviceRequestReference")
    Optional<Long> findCaseReference(@Param("serviceRequestReference") String serviceRequestReference);

    boolean existsByServiceRequestReferenceAndPaymentStatusAndExternalReference(
        String serviceRequestReference, PaymentStatus paymentStatus, String externalReference);

    /**
     * Removes the fee payments raised for an entity that were never paid. Paid rows are kept as the record of payment.
     */
    @Modifying
    @Query("""
        DELETE FROM FeePaymentEntity f
        WHERE f.relatedEntityId = :relatedEntityId
          AND (f.paymentStatus IS NULL OR f.paymentStatus <> :paidStatus)
        """)
    int deleteUnpaidByRelatedEntityId(@Param("relatedEntityId") UUID relatedEntityId,
                                      @Param("paidStatus") PaymentStatus paidStatus);
}
