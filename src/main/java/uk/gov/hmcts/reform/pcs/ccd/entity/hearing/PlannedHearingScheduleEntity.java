package uk.gov.hmcts.reform.pcs.ccd.entity.hearing;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static jakarta.persistence.FetchType.LAZY;

/**
 * One day of a planned hearing. Times are UTC, as HMC sends them.
 */
@Entity
@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "planned_hearing_schedule")
public class PlannedHearingScheduleEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = LAZY, optional = false)
    @JoinColumn(name = "planned_hearing_id", nullable = false)
    private PlannedHearingEntity plannedHearing;

    @Column(nullable = false)
    private LocalDateTime plannedStartDatetime;

    @Column(nullable = false)
    private LocalDateTime plannedEndDatetime;

    @Column(nullable = false)
    private Integer plannedDurationMinutes;

    /** HMC's venue ID (an ePIMS ID). */
    @Column(nullable = false)
    private String plannedHearingVenueKey;

    /** HMC's courtroom ID for the day, if List Assist gave one. */
    private String plannedHearingRoomKey;

    @OneToMany(mappedBy = "plannedHearingDay", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<PlannedHearingPartyEntity> parties = new ArrayList<>();

    /** Adds how a party attends this day. */
    public void addParty(PlannedHearingPartyEntity party) {
        party.setPlannedHearingDay(this);
        parties.add(party);
    }
}
