package uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay;

import org.springframework.data.jpa.repository.JpaRepository;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeeRegisterCacheEntity;

import java.util.Optional;

public interface FeeRegisterCacheRepository extends JpaRepository<FeeRegisterCacheEntity, Integer> {
    Optional<FeeRegisterCacheEntity> findByFeeType(String feeType);
}
