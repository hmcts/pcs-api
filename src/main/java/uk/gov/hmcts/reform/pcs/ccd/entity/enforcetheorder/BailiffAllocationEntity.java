package uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** One period of allocation to a staff identity; display details are resolved from Reference Data. */
@Entity
@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "bailiff_allocation")
public class BailiffAllocationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "enf_warrant_id", nullable = false)
    private WarrantEntity enfWarrant;

    @Column(name = "allocated_bailiff", nullable = false, columnDefinition = "text")
    private String allocatedBailiff;

    @Column(name = "start_date", nullable = false, updatable = false)
    private Instant startDate;

    @Column(name = "end_date")
    private Instant endDate;
}
