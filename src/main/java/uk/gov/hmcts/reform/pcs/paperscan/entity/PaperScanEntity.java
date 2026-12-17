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
import org.hibernate.annotations.NotFound;
import org.hibernate.annotations.NotFoundAction;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;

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

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "case_id")
    private PcsCaseEntity pcsCase;

    @ManyToOne(fetch = LAZY)
    @NotFound(action = NotFoundAction.IGNORE)
    @JoinColumn(name = "document_id")
    private DocumentEntity document;

    @Enumerated(EnumType.STRING)
    private PaperScanStatus status;

    private String operationLocation;

    private String modelId;

    private String failureReason;

    private Instant submittedAt;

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
