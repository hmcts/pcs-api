package uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeeRegisterCacheEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface FeeRegisterCacheRepository extends JpaRepository<FeeRegisterCacheEntity, String> {

    @Modifying
    @Query(value = """
        INSERT INTO fee_register_cache
            (fee_type, fee_code, fee_amount, fee_version, description, last_refreshed)
        VALUES
            (:feeType, :feeCode, :feeAmount, :feeVersion, :description, :lastRefreshed)
        ON CONFLICT (fee_type) DO UPDATE SET
            fee_code = EXCLUDED.fee_code,
            fee_amount = EXCLUDED.fee_amount,
            fee_version = EXCLUDED.fee_version,
            description = EXCLUDED.description,
            last_refreshed = EXCLUDED.last_refreshed
        """, nativeQuery = true)
    void upsert(
        @Param("feeType") String feeType,
        @Param("feeCode") String feeCode,
        @Param("feeAmount") BigDecimal feeAmount,
        @Param("feeVersion") Integer feeVersion,
        @Param("description") String description,
        @Param("lastRefreshed") LocalDateTime lastRefreshed
    );

}
