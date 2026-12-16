package uk.gov.hmcts.reform.pcs.ccd.entity.hearing;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PlannedHearingEntityTest {

    @Test
    void shouldAddTheDaysAndLinkEachToThePlannedHearing() {
        PlannedHearingEntity plannedHearing = new PlannedHearingEntity();
        PlannedHearingScheduleEntity firstDay = day(LocalDateTime.of(2026, 12, 1, 10, 0));
        PlannedHearingScheduleEntity secondDay = day(LocalDateTime.of(2026, 12, 2, 10, 0));

        plannedHearing.addDays(List.of(firstDay, secondDay));

        assertThat(plannedHearing.getSchedule()).containsExactly(firstDay, secondDay);
        assertThat(plannedHearing.getSchedule())
            .allSatisfy(day -> assertThat(day.getPlannedHearing()).isSameAs(plannedHearing));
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
