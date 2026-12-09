package uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FeePaymentRepository extends JpaRepository<FeePaymentEntity, Integer> {

    Optional<FeePaymentEntity> findByServiceRequestReference(String serviceRequestReference);

    Optional<FeePaymentEntity> findByRelatedEntityId(UUID relatedEntityId);

    /**
     * Unpaid claim, counterclaim, and general-application payments that already have a service request.
     * Case state is read from the decentralised ccd.case_data table.
     */
    @Query(value = """
        SELECT fp.id FROM fee_payment fp
        JOIN claim c ON c.id = fp.possession_claim_id
        JOIN pcs_case pc ON pc.id = c.case_id
        JOIN ccd.case_data cd ON cd.reference = pc.case_reference
        WHERE fp.service_request_reference IS NOT NULL
          AND (fp.status IS NULL OR fp.status = 'NOT_PAID')
          AND fp.payment_callback_handler_type = 'CLAIM'
          AND cd.state = 'PENDING_CASE_ISSUED'
        UNION
        SELECT fp.id FROM fee_payment fp
        JOIN counter_claim cc ON cc.id = fp.related_entity_id
        WHERE fp.service_request_reference IS NOT NULL
          AND (fp.status IS NULL OR fp.status = 'NOT_PAID')
          AND fp.payment_callback_handler_type = 'COUNTER_CLAIM_ISSUE'
          AND cc.status = 'PENDING_COUNTER_CLAIM_ISSUED'
        UNION
        SELECT fp.id FROM fee_payment fp
        JOIN general_application ga ON ga.id = fp.related_entity_id
        WHERE fp.service_request_reference IS NOT NULL
          AND (fp.status IS NULL OR fp.status = 'NOT_PAID')
          AND fp.payment_callback_handler_type = 'GEN_APP_ISSUE'
          AND ga.state = 'PENDING_GEN_APP_ISSUED'
        """, nativeQuery = true)
    List<Integer> findIdsEligibleForFeeRepricing();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "15000"))
    @Query("select f from FeePaymentEntity f where f.id = :id")
    Optional<FeePaymentEntity> findByIdForUpdate(@Param("id") Integer id);

    /**
     * Adds a write lock on the fee payment row so a duplicate delivery of the same payment webhook
     * waits for the in-flight transaction to commit, rather than reading the same pre-update state.
     * Matches the current service request or any bill replaced by a re-price.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "15000"))
    @Query("""
        select f from FeePaymentEntity f
        where f.serviceRequestReference = :serviceRequestReference
           or exists (
               select r from ReplacedServiceRequestEntity r
               where r.feePayment = f
                 and r.serviceRequestReference = :serviceRequestReference
           )
        """)
    Optional<FeePaymentEntity> findByServiceRequestReferenceForUpdate(
        @Param("serviceRequestReference") String serviceRequestReference);

    @Query("""
        select f.claim.pcsCase.caseReference from FeePaymentEntity f
        where f.serviceRequestReference = :serviceRequestReference
           or exists (
               select r from ReplacedServiceRequestEntity r
               where r.feePayment = f
                 and r.serviceRequestReference = :serviceRequestReference
           )
        """)
    Optional<Long> findCaseReference(@Param("serviceRequestReference") String serviceRequestReference);

    @Query("""
        select case when count(f) > 0 then true else false end from FeePaymentEntity f
        where (f.serviceRequestReference = :serviceRequestReference
            or exists (
                select r from ReplacedServiceRequestEntity r
                where r.feePayment = f
                  and r.serviceRequestReference = :serviceRequestReference
            ))
          and f.paymentStatus = :paymentStatus
          and f.externalReference = :externalReference
        """)
    boolean existsByServiceRequestReferenceAndPaymentStatusAndExternalReference(
        @Param("serviceRequestReference") String serviceRequestReference,
        @Param("paymentStatus") PaymentStatus paymentStatus,
        @Param("externalReference") String externalReference);

}
