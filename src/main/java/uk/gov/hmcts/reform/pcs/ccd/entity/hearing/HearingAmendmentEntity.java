package uk.gov.hmcts.reform.pcs.ccd.entity.hearing;

import com.fasterxml.jackson.annotation.JsonBackReference;
import jakarta.persistence.Entity;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static jakarta.persistence.FetchType.LAZY;

/** An amendment staff made to a hearing, with the reason they gave and the details it changed. */
@Entity
@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "hearing_amendment")
public class HearingAmendmentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "hearing_id")
    @JsonBackReference
    private HearingEntity hearing;

    private String changeReasonKey;

    private String reason;

    private String amendedBy;

    private Instant amendedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Builder.Default
    private List<Change> changes = new ArrayList<>();

    /** A hearing detail the amendment changed, as staff saw it before and after. */
    public record Change(String field, String before, String after) {
    }
}
