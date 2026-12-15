package uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "fee_register_cache")
public class FeeRegisterCacheEntity {

    @Id
    @Column(name = "fee_type", length = 50)
    private String feeType;

    @Column(name = "fee_code", nullable = false, length = 50)
    private String feeCode;

    @Column(name = "fee_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal feeAmount;

    @Column(name = "fee_version", nullable = false)
    private Integer feeVersion;

    @Column(length = 255)
    private String description;

    @Column(name = "last_refreshed", nullable = false)
    private LocalDateTime lastRefreshed;

}
