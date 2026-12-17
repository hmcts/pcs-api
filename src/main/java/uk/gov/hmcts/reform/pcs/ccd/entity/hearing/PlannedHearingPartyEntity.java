package uk.gov.hmcts.reform.pcs.ccd.entity.hearing;

import jakarta.persistence.Column;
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

import java.util.UUID;

import static jakarta.persistence.FetchType.LAZY;

/**
 * How one party attends one planned hearing day (in person, video, ...), as List Assist planned it.
 */
@Entity
@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "planned_hearing_party")
public class PlannedHearingPartyEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "planned_hearing_party_id")
    private UUID id;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(name = "planned_hearing_schedule_id", nullable = false)
    private PlannedHearingScheduleEntity plannedHearingDay;

    /** The hearing_party row (no entity maps that table yet). */
    @Column(nullable = false)
    private Integer hearingPartyId;

    /** The party's attendance method, by hearing_subchannel key. */
    @Column(nullable = false)
    private String plannedSubchannelKey;
}
