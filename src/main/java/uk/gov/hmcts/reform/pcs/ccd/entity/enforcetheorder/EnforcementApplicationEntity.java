package uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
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
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DraftCaseDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static jakarta.persistence.CascadeType.ALL;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(name = "enf_application")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EnforcementApplicationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 30)
    private EnforcementState state;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "pcs_case_id", nullable = false)
    @JsonBackReference
    private PcsCaseEntity pcsCase;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "enforcement_order")
    private EnforcementOrder enforcementOrder;

    @OneToOne(mappedBy = "enfApplication", cascade = ALL)
    private RiskProfileEntity riskProfileDetails;

    @OneToOne(mappedBy = "enfApplication", cascade = ALL)
    private WarrantEntity warrantDetails;

    @OneToOne(mappedBy = "enfApplication", cascade = ALL)
    private WritEntity writDetails;

    @Column(name = "bailiff_date")
    private LocalDateTime bailiffDate;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "last_modified_at", nullable = false)
    private Instant lastModifiedAt;

    private Integer rank;

    /** IDAM id of the user who last saved or submitted the application. */
    @Column(name = "last_saved_by_user_id")
    private String lastSavedByUserId;

    @Column(name = "last_saved_by_email")
    private String lastSavedByEmail;

    @Column(name = "last_saved_by_first_name")
    private String lastSavedByFirstName;

    @Column(name = "last_saved_by_last_name")
    private String lastSavedByLastName;

    /** When the draft reminder email was last sent. Written by a bulk update so it does not move lastModifiedAt. */
    @Column(name = "draft_reminder_sent_at")
    private Instant draftReminderSentAt;

    @OneToOne(mappedBy = "enfApplication", cascade = ALL)
    private WarrantOfRestitutionEntity warrantOfRestitutionDetails;

    @OneToOne(mappedBy = "enfApplication", cascade = ALL)
    private WritOfRestitutionEntity writOfRestitutionDetails;

    @OneToOne(fetch = LAZY)
    @JoinColumn(name = "sot_id")
    @JsonBackReference
    private StatementOfTruthEntity statementOfTruth;

    @OneToMany(mappedBy = "enfApplication", fetch = LAZY, cascade = ALL, orphanRemoval = true)
    @Builder.Default
    @JsonManagedReference
    private List<SelectedDefendantEntity> selectedDefendants = new ArrayList<>();

    @OneToMany(mappedBy = "enfApplication", fetch = LAZY, cascade = ALL, orphanRemoval = true)
    @Builder.Default
    @JsonManagedReference
    private List<DocumentEntity> documents = new ArrayList<>();

    @OneToOne(fetch = LAZY)
    @JoinColumn(name = "draft_case_data_id")
    @JsonBackReference
    private DraftCaseDataEntity draftCaseData;

    public void addDocuments(List<DocumentEntity> documents) {
        for (DocumentEntity document : documents) {
            document.setEnfApplication(this);
            if (document.getPcsCase() == null) {
                document.setPcsCase(pcsCase);
            }
            this.documents.add(document);
        }
    }

    public void addSelectedDefendants(List<SelectedDefendantEntity> selectedDefendants) {
        for (SelectedDefendantEntity selectedDefendant : selectedDefendants) {
            selectedDefendant.setEnfApplication(this);
            this.selectedDefendants.add(selectedDefendant);
        }
    }
}
