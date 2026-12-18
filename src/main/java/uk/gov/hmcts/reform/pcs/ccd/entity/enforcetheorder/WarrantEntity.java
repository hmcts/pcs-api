package uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder;

import com.fasterxml.jackson.annotation.JsonManagedReference;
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
import jakarta.persistence.OneToMany;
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
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.YesNoNotSure;
import uk.gov.hmcts.reform.pcs.ccd.entity.WarrantReturnEntity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static jakarta.persistence.CascadeType.ALL;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "enf_warrant")
@SuppressWarnings({"java:S1133", "java:S6355"})
public class WarrantEntity {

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

    /**
     * Not needed in R1.4
     *
     * @deprecated This field is retained only for backwards compatibility.
     */
    @Deprecated
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo showPeopleWhoWillBeEvictedPage;

    /**
     * Not needed in R1.4
     *
     * @deprecated This field is retained only for backwards compatibility.
     */
    @Deprecated
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo showPeopleYouWantToEvictPage;

    /**
     * Indicates whether the order is suspended.
     *
     * @deprecated As of release 1.4
     */
    @Deprecated
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo isSuspendedOrder;

    // Additional Information
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo additionalInformationSelect;

    private String additionalInformationDetails;

    // NameAndAddressForEviction
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo correctNameAndAddress;

    // PeopleToEvict
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo evictEveryone;

    // PropertyAccessDetails
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo isDifficultToAccessProperty;

    private String clarificationOnAccessDifficultyText;

    // Legal Costs & Finances
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo areLegalCostsToBeClaimed;

    private BigDecimal amountOfLegalCosts;

    private BigDecimal amountOwed;

    // Land Registry
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private VerticalYesNo haveLandRegistryFeesBeenPaid;

    private BigDecimal amountOfLandRegistryFees;

    // Repayment
    private String repaymentChoice;

    private BigDecimal amountOfRepaymentCosts;

    private String repaymentSummaryMarkdown;

    // Defendants DOB
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "defendants_dob_known")
    private VerticalYesNo defendantsDOBKnown;

    @Column(name = "defendants_dob_details")
    private String defendantsDOBDetails;

    @JoinColumn(name = "enf_application_decision_id")
    @OneToOne(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private EnforcementApplicationDecisionEntity enforcementApplicationDecision;

    @Enumerated(EnumType.STRING)
    private LanguageUsed languageUsed;

    private String warrantNumber;

    @OneToMany(mappedBy = "warrantEntity", fetch = LAZY, cascade = ALL)
    @Builder.Default
    @JsonManagedReference
    private List<WarrantReturnEntity> warrantReturns = new ArrayList<>();

    @CreationTimestamp
    @Column(updatable = false, nullable = false)
    private Instant created;

    public void addWarrantReturn(WarrantReturnEntity warrantReturn) {
        warrantReturns.add(warrantReturn);
        warrantReturn.setWarrantEntity(this);
    }
}
