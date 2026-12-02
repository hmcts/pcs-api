package uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay;

import org.springframework.data.jpa.repository.JpaRepository;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentSupersededReferenceEntity;

import java.util.Optional;

public interface FeePaymentSupersededReferenceRepository
    extends JpaRepository<FeePaymentSupersededReferenceEntity, Integer> {

    Optional<FeePaymentSupersededReferenceEntity> findByServiceRequestReference(String serviceRequestReference);

}
