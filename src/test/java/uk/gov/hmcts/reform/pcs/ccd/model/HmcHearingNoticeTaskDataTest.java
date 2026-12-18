package uk.gov.hmcts.reform.pcs.ccd.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData.HearingDay;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDaySchedule;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDetails;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingListingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingUpdate;
import uk.gov.hmcts.reform.pcs.hearings.model.RequestDetails;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HmcHearingNoticeTaskDataTest {

    private static final String CASE_REF = "1234567890123456";
    private static final String HEARING_ID = "2000000123";
    private static final LocalDateTime RECEIVED = LocalDateTime.of(2026, 12, 18, 9, 56, 30);
    private static final LocalDateTime DAY_ONE_START = LocalDateTime.of(2027, 1, 11, 10, 0);
    private static final LocalDateTime DAY_TWO_START = LocalDateTime.of(2027, 1, 12, 14, 0);

    @Test
    void shouldTakeCaseAndHearingIdFromTheMessage() {
        // when
        HmcHearingNoticeTaskData data = HmcHearingNoticeTaskData.from(message(), hearing());

        // then
        assertThat(data.getCaseReference()).isEqualTo(1234567890123456L);
        assertThat(data.getHmcHearingId()).isEqualTo(HEARING_ID);
    }

    @Test
    void shouldListEveryHearingDayEarliestFirstFromTheHmcReplyNotTheMessage() {
        // given
        GetHearingResponse hearing = hearing(
            day(DAY_TWO_START, DAY_TWO_START.plusHours(3), "999999"),
            day(DAY_ONE_START, DAY_ONE_START.plusMinutes(90), "231596"));

        // when
        HmcHearingNoticeTaskData data = HmcHearingNoticeTaskData.from(message(), hearing);

        // then
        assertThat(data.getHearingDays()).containsExactly(
            new HearingDay(DAY_ONE_START, 90, "231596"),
            new HearingDay(DAY_TWO_START, 180, "999999"));
    }

    @Test
    void shouldSkipDaysWithoutAStartTime() {
        // given
        GetHearingResponse hearing = hearing(
            null,
            day(null, null, "111111"),
            day(DAY_TWO_START, DAY_TWO_START.plusHours(1), "231596"));

        // when
        HmcHearingNoticeTaskData data = HmcHearingNoticeTaskData.from(message(), hearing);

        // then
        assertThat(data.getHearingDays()).containsExactly(new HearingDay(DAY_TWO_START, 60, "231596"));
    }

    @Test
    void shouldLeaveDurationNullWhenADayHasNoEndTime() {
        // when
        HmcHearingNoticeTaskData data =
            HmcHearingNoticeTaskData.from(message(), hearing(day(DAY_ONE_START, null, "231596")));

        // then
        assertThat(data.getHearingDays()).containsExactly(new HearingDay(DAY_ONE_START, null, "231596"));
    }

    @Test
    void shouldTakeVersionsAndHearingDetailsFromTheHmcReply() {
        // when
        HmcHearingNoticeTaskData data = HmcHearingNoticeTaskData.from(message(), hearing());

        // then
        assertThat(data.getRequestVersion()).isEqualTo(2);
        assertThat(data.getReceivedDateTime()).isEqualTo(RECEIVED);
        assertThat(data.getHearingTypeKey()).isEqualTo("AAA3-FPH");
        assertThat(data.getHearingChannelKeys()).containsExactly("INTER");
        assertThat(data.getHearingPriority()).isEqualTo("Standard");
    }

    @Test
    void shouldHaveNoHearingDaysWhenNoDayIsListed() {
        // when
        HmcHearingNoticeTaskData data = HmcHearingNoticeTaskData.from(message(), hearing(new HearingDaySchedule[0]));

        // then
        assertThat(data.getHearingDays()).isEmpty();
    }

    @Test
    void shouldLeaveFieldsNullWhenHmcLeftThemOut() {
        // when
        HmcHearingNoticeTaskData data = HmcHearingNoticeTaskData.from(message(), new GetHearingResponse());

        // then
        assertThat(data.getRequestVersion()).isNull();
        assertThat(data.getReceivedDateTime()).isNull();
        assertThat(data.getHearingDays()).isEmpty();
        assertThat(data.getHearingTypeKey()).isNull();
        assertThat(data.getHearingChannelKeys()).isEmpty();
        assertThat(data.getHearingPriority()).isNull();
    }

    @Test
    void shouldSurviveAJsonRoundTripAsTheSchedulerStoresIt() throws Exception {
        // given
        ObjectMapper objectMapper = new JacksonConfiguration().getMapper();
        HmcHearingNoticeTaskData data = HmcHearingNoticeTaskData.from(message(), hearing(
            day(DAY_ONE_START, DAY_ONE_START.plusHours(1), "231596"),
            day(DAY_TWO_START, null, "231596")));

        // when
        HmcHearingNoticeTaskData read = objectMapper.readValue(objectMapper.writeValueAsBytes(data),
                                                               HmcHearingNoticeTaskData.class);

        // then
        assertThat(read).isEqualTo(data);
    }

    @Test
    void shouldHaveNoMissingFieldsWhenEveryMandatoryFieldIsThere() {
        assertThat(HmcHearingNoticeTaskData.from(message(), hearing()).missingFields()).isEmpty();
    }

    @Test
    void shouldListEveryMissingMandatoryField() {
        // given
        HmcHearingNoticeTaskData data = HmcHearingNoticeTaskData.builder()
            .caseReference(1234567890123456L)
            .hmcHearingId(HEARING_ID)
            .hearingTypeKey(" ")
            .hearingChannelKeys(List.of())
            .hearingDays(List.of())
            .build();

        // then
        assertThat(data.missingFields())
            .containsExactly("hearingType", "hearingChannels", "hearingDays", "hearingPriority");
    }

    @Test
    void shouldListAMissingVenueOrDurationOnAnyHearingDay() {
        // given
        HmcHearingNoticeTaskData data = HmcHearingNoticeTaskData.from(message(), hearing(
            day(DAY_ONE_START, DAY_ONE_START.plusHours(1), "231596"),
            day(DAY_TWO_START, null, null)));

        // then
        assertThat(data.missingFields()).containsExactly("venueId", "durationMinutes");
    }

    @Test
    void shouldKeepTheCaseAndHearingIdAndTakeEverythingElseFromANewerHmcReply() {
        // given
        HmcHearingNoticeTaskData stored = HmcHearingNoticeTaskData.from(message(), hearing(new HearingDaySchedule[0]));
        GetHearingResponse newer = hearing(day(DAY_TWO_START, DAY_TWO_START.plusHours(2), "231596"));

        // when
        HmcHearingNoticeTaskData refreshed = stored.withHearing(newer);

        // then
        assertThat(refreshed.getCaseReference()).isEqualTo(1234567890123456L);
        assertThat(refreshed.getHmcHearingId()).isEqualTo(HEARING_ID);
        assertThat(refreshed).isEqualTo(HmcHearingNoticeTaskData.from(message(), newer));
    }

    @Test
    void shouldReadTheRequestVersionNumber() {
        assertThat(HmcHearingNoticeTaskData.requestVersionNumber(new GetHearingResponse())).isNull();
        assertThat(HmcHearingNoticeTaskData.requestVersionNumber(hearing())).isEqualTo(2);
    }

    // The message's next hearing date and venue differ from the listed days, so a test shows which one is used.
    private static HmcHearingResponse message() {
        HmcHearingUpdate update = new HmcHearingUpdate();
        update.setHmcStatus("LISTED");
        update.setHearingListingStatus("FIXED");
        update.setNextHearingDate(LocalDateTime.of(2027, 2, 1, 9, 0));
        update.setHearingVenueId("000000");
        HmcHearingResponse message = new HmcHearingResponse();
        message.setCaseRef(CASE_REF);
        message.setHearingID(HEARING_ID);
        message.setHearingUpdate(update);
        return message;
    }

    private static GetHearingResponse hearing() {
        return hearing(day(DAY_ONE_START, DAY_ONE_START.plusHours(1), "231596"));
    }

    private static GetHearingResponse hearing(HearingDaySchedule... days) {
        RequestDetails requestDetails = new RequestDetails();
        requestDetails.setVersionNumber(2);
        HearingDetails details = new HearingDetails();
        details.setDuration(60);
        details.setHearingType("AAA3-FPH");
        details.setHearingChannels(List.of("INTER"));
        details.setHearingPriorityType("Standard");
        HearingListingResponse hearingResponse = new HearingListingResponse();
        hearingResponse.setRequestVersion(2);
        hearingResponse.setReceivedDateTime(RECEIVED);
        hearingResponse.setHearingDaySchedule(Arrays.asList(days));
        GetHearingResponse hearing = new GetHearingResponse();
        hearing.setRequestDetails(requestDetails);
        hearing.setHearingDetails(details);
        hearing.setHearingResponse(hearingResponse);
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
