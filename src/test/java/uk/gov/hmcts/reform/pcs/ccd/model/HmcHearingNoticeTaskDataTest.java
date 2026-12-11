package uk.gov.hmcts.reform.pcs.ccd.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDaySchedule;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDetails;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingListingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.RequestDetails;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HmcHearingNoticeTaskDataTest {

    private static final long CASE_REFERENCE = 1234567890123456L;
    private static final String HMC_HEARING_ID = "2000000123";
    private static final int PLANNED_VERSION = 3;

    @Test
    void shouldTakeNotificationDataFromHmcGetHearingReply() {
        GetHearingResponse hearing = hearing(
            day(LocalDateTime.of(2027, 1, 11, 10, 0), LocalDateTime.of(2027, 1, 11, 11, 30), "231596"));

        HmcHearingNoticeTaskData data =
            HmcHearingNoticeTaskData.from(CASE_REFERENCE, HMC_HEARING_ID, PLANNED_VERSION, hearing);

        assertThat(data.getCaseReference()).isEqualTo(CASE_REFERENCE);
        assertThat(data.getHmcHearingId()).isEqualTo(HMC_HEARING_ID);
        assertThat(data.getRequestVersion()).isEqualTo(2);
        assertThat(data.getPlannedHearingVersion()).isEqualTo(PLANNED_VERSION);
        assertThat(data.getHearingStartDateTime()).isEqualTo(LocalDateTime.of(2027, 1, 11, 10, 0));
        assertThat(data.getDurationMinutes()).isEqualTo(90);
        assertThat(data.getVenueId()).isEqualTo("231596");
        assertThat(data.getHearingTypeKey()).isEqualTo("AAA3-FPH");
        assertThat(data.getHearingChannelKeys()).containsExactly("INTER", "VID");
        assertThat(data.getHearingPriority()).isEqualTo("Urgent");
    }

    @Test
    void shouldUseEarliestHearingDayWhenHearingRunsOverSeveralDays() {
        GetHearingResponse hearing = hearing(
            day(LocalDateTime.of(2027, 1, 12, 14, 0), LocalDateTime.of(2027, 1, 12, 16, 0), "999999"),
            day(LocalDateTime.of(2027, 1, 11, 10, 0), LocalDateTime.of(2027, 1, 11, 11, 0), "231596"));

        HmcHearingNoticeTaskData data =
            HmcHearingNoticeTaskData.from(CASE_REFERENCE, HMC_HEARING_ID, PLANNED_VERSION, hearing);

        assertThat(data.getHearingStartDateTime()).isEqualTo(LocalDateTime.of(2027, 1, 11, 10, 0));
        assertThat(data.getDurationMinutes()).isEqualTo(60);
        assertThat(data.getVenueId()).isEqualTo("231596");
    }

    @Test
    void shouldLeaveMissingDataNullWhenHmcLeavesItOut() {
        GetHearingResponse hearing = new GetHearingResponse();

        HmcHearingNoticeTaskData data =
            HmcHearingNoticeTaskData.from(CASE_REFERENCE, HMC_HEARING_ID, PLANNED_VERSION, hearing);

        assertThat(data.getCaseReference()).isEqualTo(CASE_REFERENCE);
        assertThat(data.getHmcHearingId()).isEqualTo(HMC_HEARING_ID);
        assertThat(data.getRequestVersion()).isNull();
        assertThat(data.getHearingStartDateTime()).isNull();
        assertThat(data.getDurationMinutes()).isNull();
        assertThat(data.getVenueId()).isNull();
        assertThat(data.getHearingTypeKey()).isNull();
        assertThat(data.getHearingChannelKeys()).isEmpty();
        assertThat(data.getHearingPriority()).isNull();
    }

    @Test
    void shouldLeaveDurationNullWhenHearingDayHasNoEndTime() {
        GetHearingResponse hearing = hearing(day(LocalDateTime.of(2027, 1, 11, 10, 0), null, "231596"));

        HmcHearingNoticeTaskData data =
            HmcHearingNoticeTaskData.from(CASE_REFERENCE, HMC_HEARING_ID, PLANNED_VERSION, hearing);

        assertThat(data.getHearingStartDateTime()).isEqualTo(LocalDateTime.of(2027, 1, 11, 10, 0));
        assertThat(data.getDurationMinutes()).isNull();
    }

    @Test
    void shouldSurviveTheSchedulerJsonRoundTrip() throws Exception {
        ObjectMapper objectMapper = new JacksonConfiguration().getMapper();
        HmcHearingNoticeTaskData data =
            HmcHearingNoticeTaskData.from(CASE_REFERENCE, HMC_HEARING_ID, PLANNED_VERSION, hearing(
                day(LocalDateTime.of(2027, 1, 11, 10, 0), LocalDateTime.of(2027, 1, 11, 11, 0), "231596")));

        String json = objectMapper.writeValueAsString(data);

        assertThat(objectMapper.readValue(json, HmcHearingNoticeTaskData.class)).isEqualTo(data);
    }

    private static GetHearingResponse hearing(HearingDaySchedule... days) {
        RequestDetails requestDetails = new RequestDetails();
        requestDetails.setVersionNumber(2);

        HearingDetails details = new HearingDetails();
        details.setHearingType("AAA3-FPH");
        details.setHearingPriorityType("Urgent");
        details.setHearingChannels(List.of("INTER", "VID"));

        HearingListingResponse listing = new HearingListingResponse();
        listing.setListingStatus("FIXED");
        listing.setHearingDaySchedule(List.of(days));

        GetHearingResponse hearing = new GetHearingResponse();
        hearing.setRequestDetails(requestDetails);
        hearing.setHearingDetails(details);
        hearing.setHearingResponse(listing);
        return hearing;
    }

    private static HearingDaySchedule day(LocalDateTime start, LocalDateTime end, String venueId) {
        HearingDaySchedule day = new HearingDaySchedule();
        day.setHearingStartDateTime(start);
        day.setHearingEndDateTime(end);
        day.setHearingVenueId(venueId);
        return day;
    }
}
