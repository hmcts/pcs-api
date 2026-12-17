package uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder;

import com.fasterxml.jackson.annotation.JsonBackReference;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uk.gov.hmcts.reform.pcs.ccd.domain.YesNoNotSure;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.VulnerableCategory;

import java.util.HashSet;
import java.util.Set;

import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(name = "enf_risk_profile")
@Getter
@Setter
public class RiskProfileEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @OneToOne(fetch = LAZY)
    @JoinColumn(name = "enf_application_id", nullable = false)
    @JsonBackReference
    private EnforcementApplicationEntity enfApplication;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private YesNoNotSure anyRiskToBailiff;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private YesNoNotSure vulnerablePeoplePresent;

    @Enumerated(EnumType.STRING)
    private VulnerableCategory vulnerableCategory;

    private String vulnerableReasonText;

    private String violentDetails;

    private String firearmsDetails;

    private String criminalDetails;

    private String verbalThreatsDetails;

    private String protestGroupDetails;

    private String policeSocialServicesDetails;

    private String animalsDetails;

    @ElementCollection(fetch = LAZY)
    @CollectionTable(name = "enf_risk_category", joinColumns = @JoinColumn(name = "risk_profile_id"))
    @Column(name = "category", nullable = false)
    @Enumerated(EnumType.STRING)
    private Set<RiskCategory> riskCategories = new HashSet<>();
}
