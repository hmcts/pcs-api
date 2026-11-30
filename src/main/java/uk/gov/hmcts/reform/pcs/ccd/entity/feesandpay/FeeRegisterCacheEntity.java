package uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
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
@Table(name = "fee_register_cache")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FeeRegisterCacheEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    private String feeType;
    private BigDecimal rangeFrom;
    private BigDecimal rangeTo;
    private String feeCode;
    private String description;
    private BigDecimal feeAmount;
    private Integer feeVersion;
    private LocalDateTime lastRefreshed;
    
}
