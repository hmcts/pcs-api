package uk.gov.hmcts.reform.pcs.paperscan.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanRegion;

import java.util.List;
import java.util.UUID;

import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(name = "paper_scan_field")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaperScanFieldEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "paper_scan_id")
    private PaperScanEntity paperScan;

    private String fieldKey;

    private String printedLabel;

    private String extractedText;

    private Double confidence;

    private Integer pageNumber;

    @JdbcTypeCode(SqlTypes.JSON)
    private List<ScanRegion> regions;

    @Enumerated(EnumType.STRING)
    private FieldOutcome outcome;
}
