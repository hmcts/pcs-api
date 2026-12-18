package uk.gov.hmcts.reform.pcs.paperscan.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(name = "paper_scan")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaperScanEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Version
    private Integer version;

    private String createdBy;

    /** The case made from the scan, once there is one. */
    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "case_id")
    private PcsCaseEntity pcsCase;

    private UUID documentId;

    private String documentUrl;

    private String documentBinaryUrl;

    private String documentFileName;

    private String documentHashToken;

    @Enumerated(EnumType.STRING)
    private PaperScanStatus status;

    private String operationLocation;

    private String modelId;

    private String failureReason;

    private Instant submittedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    private List<ScanPage> pages;

    @JdbcTypeCode(SqlTypes.JSON)
    private PaperClaimReviewRequest answers;

    private Instant createdAt;

    private Instant extractedAt;

    @OneToMany(mappedBy = "paperScan", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<PaperScanFieldEntity> fields = new ArrayList<>();

    public void replaceFields(List<PaperScanFieldEntity> newFields) {
        fields.clear();
        newFields.forEach(field -> {
            field.setPaperScan(this);
            fields.add(field);
        });
    }
}
