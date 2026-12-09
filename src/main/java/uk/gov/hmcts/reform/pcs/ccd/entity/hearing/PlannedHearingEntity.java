package uk.gov.hmcts.reform.pcs.ccd.entity.hearing;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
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
 * What List Assist scheduled for a hearing requested through HMC, as opposed to what was asked for.
 * A hearing has one, updated as the listing changes.
 */
@Entity
@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "planned_hearing")
public class PlannedHearingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = LAZY, optional = false)
    @JoinColumn(name = "case_hearing_id", nullable = false, unique = true)
    private HearingEntity hearing;

    private Integer pcsPlannedHearingVersion;

    /** The hearing response this listing came from (no hearing_response table yet). */
    private UUID hearingResponseId;

    /** DRAFT, FIXED, PROV or CNCL, by listing_status key. */
    private String listingStatusKey;

    /** List Assist's case status for the listing (no case_status table yet). */
    private String listingCaseStatusKey;

    private Boolean sendAmendNotificationFlag;

    private Boolean isIntegratedFlag;

    /** Why the planned hearing was cancelled, by case_management_cancellation_reason key. */
    private String plannedHearingCancellationReasonKey;

    private LocalDateTime plannedHearingCancellationDatetime;

    @OneToMany(mappedBy = "plannedHearing", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("plannedStartDatetime")
    @Builder.Default
    private List<PlannedHearingScheduleEntity> schedule = new ArrayList<>();

    /** Replaces the hearing days with the given ones: a relisting can add, move or drop days. */
    public void replaceSchedule(List<PlannedHearingScheduleEntity> days) {
        schedule.clear();
        days.forEach(day -> {
            day.setPlannedHearing(this);
            schedule.add(day);
        });
    }
}
