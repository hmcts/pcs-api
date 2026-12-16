package uk.gov.hmcts.reform.pcs.hearings.model;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class GetHearingResponseTest {

    private final ObjectMapper objectMapper = new ObjectMapper()
        .findAndRegisterModules()
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    @Test
    void shouldReadListingDetailsFromHmcGetHearingReply() throws Exception {
        String json = """
            {
              "hearingDetails": {
                "hearingType": "AAA3-DIS",
                "hearingPriorityType": "Standard",
                "hearingChannels": ["INTER", "VID"]
              },
              "hearingResponse": {
                "listAssistTransactionID": "LA-123",
                "laCaseStatus": "LISTED",
                "listingStatus": "FIXED",
                "receivedDateTime": "2026-11-30T09:15:00",
                "requestVersion": 2,
                "hearingDaySchedule": [
                  {
                    "hearingStartDateTime": "2026-12-01T10:00:00",
                    "hearingEndDateTime": "2026-12-01T11:00:00",
                    "hearingVenueId": "231596"
                  },
                  {
                    "hearingStartDateTime": "2026-12-02T10:00:00",
                    "hearingEndDateTime": "2026-12-02T12:00:00",
                    "hearingVenueId": "231596"
                  }
                ]
              }
            }
            """;

        GetHearingResponse response = objectMapper.readValue(json, GetHearingResponse.class);

        assertThat(response.getHearingDetails().getHearingChannels()).containsExactly("INTER", "VID");

        HearingListingResponse listing = response.getHearingResponse();
        assertThat(listing.getListAssistTransactionId()).isEqualTo("LA-123");
        assertThat(listing.getListingStatus()).isEqualTo("FIXED");
        assertThat(listing.getRequestVersion()).isEqualTo(2);
        assertThat(listing.getHearingDaySchedule()).hasSize(2);

        HearingDaySchedule firstDay = listing.getHearingDaySchedule().getFirst();
        assertThat(firstDay.getHearingStartDateTime()).isEqualTo(LocalDateTime.of(2026, 12, 1, 10, 0));
        assertThat(firstDay.getHearingEndDateTime()).isEqualTo(LocalDateTime.of(2026, 12, 1, 11, 0));
        assertThat(firstDay.getHearingVenueId()).isEqualTo("231596");
    }
}
