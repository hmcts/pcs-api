package uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder;

import com.fasterxml.jackson.annotation.JsonBackReference;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.YesNoNotSure;


import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "enf_writ")
@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class WritEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "enf_application_id", nullable = false)
    @JsonBackReference
    private EnforcementApplicationEntity enfApplication;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private YesNoNotSure defendantInBreathingSpace;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo defendantMissedPayments;

    // NameAndAddressForEviction
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo correctNameAndAddress;

    // Land Registry fees
    /**
     * Not needed in R1.4
     *
     * @deprecated This field is retained only for backwards compatibility.
     */
    @SuppressWarnings("java:S1133")
    @Deprecated
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo haveLandRegistryFeesBeenPaid;

    /**
     * Not needed in R1.4
     *
     * @deprecated This field is retained only for backwards compatibility.
     */
    @SuppressWarnings("java:S1133")
    @Deprecated
    private BigDecimal amountOfLandRegistryFees;


    // Direct fields
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo hasHiredHighCourtEnforcementOfficer;

    private String hceoDetails;

    // LegalCosts
    /**
     * Not needed in R1.4
     *
     * @deprecated This field is retained only for backwards compatibility.
     */
    @SuppressWarnings("java:S1133")
    @Deprecated
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo areLegalCostsToBeClaimed;

    private BigDecimal amountOfLegalCosts;

    // MoneyOwedByDefendants
    private BigDecimal amountOwed;

    // Direct fields
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private YesOrNo hasClaimTransferredToHighCourt;

    @JoinColumn(name = "enf_application_decision_id")
    @OneToOne(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private EnforcementApplicationDecisionEntity enforcementApplicationDecision;

    @Enumerated(EnumType.STRING)
    private LanguageUsed languageUsed;

    private String writNumber;

    @CreationTimestamp
    @Column(updatable = false, nullable = false)
    private Instant created;

    //Payment fields
    /**
     * Not needed in R1.4
     *
     * @deprecated These fields are retained only for backwards compatibility.
     */
    @SuppressWarnings("java:S1133")
    @Deprecated
    private String repaymentChoice;
    /**
     * Not needed in R1.4
     *
     * @deprecated This field is retained only for backwards compatibility.
     */
    @SuppressWarnings("java:S1133")
    @Deprecated
    private BigDecimal amountOfRepaymentCosts;
    /**
     * Not needed in R1.4
     *
     * @deprecated This field is retained only for backwards compatibility.
     */
    @SuppressWarnings("java:S1133")
    @Deprecated
    private String repaymentSummaryMarkdown;

}
