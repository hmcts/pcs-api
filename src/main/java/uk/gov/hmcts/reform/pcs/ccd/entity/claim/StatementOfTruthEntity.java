package uk.gov.hmcts.reform.pcs.ccd.entity.claim;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;

import java.time.LocalDateTime;

import static jakarta.persistence.CascadeType.ALL;

@Entity
@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "statement_of_truth")
public class StatementOfTruthEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @OneToOne
    @JsonBackReference
    private ClaimEntity claim;

    @OneToOne(mappedBy = "statementOfTruth", cascade = ALL)
    @JsonBackReference
    private DefendantResponseEntity defendantResponse;

    @OneToOne(mappedBy = "statementOfTruth", cascade = ALL)
    @JsonManagedReference
    private EnforcementApplicationEntity enforcementApplication;

    @Enumerated(EnumType.STRING)
    private StatementOfTruthCompletedBy completedBy;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private YesOrNo accepted;

    private String fullName;

    private String firmName;

    private String positionHeld;

    private LocalDateTime completedDate;

    @JsonIgnore
    public boolean isCompletedByLegalRepresentative() {
        return completedBy == StatementOfTruthCompletedBy.LEGAL_REPRESENTATIVE;
    }

}
