package uk.gov.hmcts.reform.pcs.ccd.entity.hearing;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PlannedHearingEntityTest {

    @Test
    void shouldReplaceTheDaysAndLinkEachToThePlannedHearing() {
        PlannedHearingEntity plannedHearing = new PlannedHearingEntity();
        plannedHearing.replaceSchedule(List.of(day(LocalDateTime.of(2026, 12, 1, 10, 0))));
        PlannedHearingScheduleEntity relistedDay = day(LocalDateTime.of(2026, 12, 8, 14, 0));

        plannedHearing.replaceSchedule(List.of(relistedDay));

        assertThat(plannedHearing.getSchedule()).containsExactly(relistedDay);
        assertThat(relistedDay.getPlannedHearing()).isSameAs(plannedHearing);
    }

    @Test
    void shouldClearTheDaysWhenGivenNone() {
        PlannedHearingEntity plannedHearing = new PlannedHearingEntity();
        plannedHearing.replaceSchedule(List.of(day(LocalDateTime.of(2026, 12, 1, 10, 0))));

        plannedHearing.replaceSchedule(List.of());

        assertThat(plannedHearing.getSchedule()).isEmpty();
    }

    @Test
    void shouldKeepTheDaysWhenGivenItsOwnSchedule() {
        PlannedHearingEntity plannedHearing = new PlannedHearingEntity();
        PlannedHearingScheduleEntity day = day(LocalDateTime.of(2026, 12, 1, 10, 0));
        plannedHearing.replaceSchedule(List.of(day));

        plannedHearing.replaceSchedule(plannedHearing.getSchedule());

        assertThat(plannedHearing.getSchedule()).containsExactly(day);
    }

    private static PlannedHearingScheduleEntity day(LocalDateTime start) {
        return PlannedHearingScheduleEntity.builder()
            .plannedStartDatetime(start)
            .plannedEndDatetime(start.plusHours(1))
            .plannedDurationMinutes(60)
            .plannedHearingVenueKey("231596")
            .build();
    }
}
