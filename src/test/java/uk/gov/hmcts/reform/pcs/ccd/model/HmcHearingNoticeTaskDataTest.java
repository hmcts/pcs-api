package uk.gov.hmcts.reform.pcs.ccd.model;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDetails;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingUpdate;
import uk.gov.hmcts.reform.pcs.hearings.model.RequestDetails;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HmcHearingNoticeTaskDataTest {

    private static final String CASE_REF = "1234567890123456";
    private static final String HEARING_ID = "2000000123";

    @Test
    void shouldTakeCaseHearingStartAndVenueFromTheMessage() {
        // given
        HmcHearingResponse message = message(LocalDateTime.of(2027, 1, 11, 10, 0), "231596");

        // when
        HmcHearingNoticeTaskData data = HmcHearingNoticeTaskData.from(message, fullHearing());

        // then
        assertThat(data.getCaseReference()).isEqualTo(1234567890123456L);
        assertThat(data.getHmcHearingId()).isEqualTo(HEARING_ID);
        assertThat(data.getHearingStartDateTime()).isEqualTo(LocalDateTime.of(2027, 1, 11, 10, 0));
        assertThat(data.getVenueId()).isEqualTo("231596");
    }

    @Test
    void shouldTakeVersionsAndHearingDetailsFromTheHmcReply() {
        // when
        HmcHearingNoticeTaskData data = HmcHearingNoticeTaskData.from(message(null, null), fullHearing());

        // then
        assertThat(data.getRequestVersion()).isEqualTo(2);
        assertThat(data.getPlannedHearingVersion()).isEqualTo(5);
        assertThat(data.getDurationMinutes()).isEqualTo(60);
        assertThat(data.getHearingTypeKey()).isEqualTo("AAA3-FPH");
        assertThat(data.getHearingChannelKeys()).containsExactly("INTER");
        assertThat(data.getHearingPriority()).isEqualTo("Standard");
    }

    @Test
    void shouldLeaveFieldsNullWhenHmcLeftThemOut() {
        // given
        HmcHearingResponse message = new HmcHearingResponse();
        message.setCaseRef(CASE_REF);
        message.setHearingID(HEARING_ID);

        // when
        HmcHearingNoticeTaskData data = HmcHearingNoticeTaskData.from(message, new GetHearingResponse());

        // then
        assertThat(data.getRequestVersion()).isNull();
        assertThat(data.getPlannedHearingVersion()).isNull();
        assertThat(data.getHearingStartDateTime()).isNull();
        assertThat(data.getVenueId()).isNull();
        assertThat(data.getDurationMinutes()).isNull();
        assertThat(data.getHearingTypeKey()).isNull();
        assertThat(data.getHearingChannelKeys()).isEmpty();
        assertThat(data.getHearingPriority()).isNull();
    }

    @Test
    void shouldReadResponseVersionOnlyWhenHmcSentAHearingResponse() {
        assertThat(HmcHearingNoticeTaskData.responseVersion(new GetHearingResponse())).isNull();
        assertThat(HmcHearingNoticeTaskData.responseVersion(fullHearing())).isEqualTo(5);
    }

    private static HmcHearingResponse message(LocalDateTime nextHearingDate, String venueId) {
        HmcHearingUpdate update = new HmcHearingUpdate();
        update.setHmcStatus("LISTED");
        update.setHearingListingStatus("FIXED");
        update.setNextHearingDate(nextHearingDate);
        update.setHearingVenueId(venueId);
        HmcHearingResponse message = new HmcHearingResponse();
        message.setCaseRef(CASE_REF);
        message.setHearingID(HEARING_ID);
        message.setHearingUpdate(update);
        return message;
    }

    private static GetHearingResponse fullHearing() {
        RequestDetails requestDetails = new RequestDetails();
        requestDetails.setVersionNumber(2);
        HearingDetails details = new HearingDetails();
        details.setDuration(60);
        details.setHearingType("AAA3-FPH");
        details.setHearingChannels(List.of("INTER"));
        details.setHearingPriorityType("Standard");
        HearingResponse hearingResponse = new HearingResponse();
        hearingResponse.setResponseVersion(5);
        GetHearingResponse hearing = new GetHearingResponse();
        hearing.setRequestDetails(requestDetails);
        hearing.setHearingDetails(details);
        hearing.setHearingResponse(hearingResponse);
        return hearing;
    }
}
