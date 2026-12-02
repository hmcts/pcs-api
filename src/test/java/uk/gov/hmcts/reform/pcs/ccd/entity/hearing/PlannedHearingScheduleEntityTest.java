package uk.gov.hmcts.reform.pcs.ccd.entity.hearing;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlannedHearingScheduleEntityTest {

    @Test
    void shouldAddAPartyAndLinkItToTheDay() {
        PlannedHearingScheduleEntity day = new PlannedHearingScheduleEntity();
        PlannedHearingPartyEntity party = PlannedHearingPartyEntity.builder()
            .hearingPartyId(1)
            .plannedSubchannelKey("VIDCVP")
            .build();

        day.addParty(party);

        assertThat(day.getParties()).containsExactly(party);
        assertThat(party.getPlannedHearingDay()).isSameAs(day);
    }
}
