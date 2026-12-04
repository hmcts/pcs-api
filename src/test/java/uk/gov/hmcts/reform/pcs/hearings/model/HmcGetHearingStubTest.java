package uk.gov.hmcts.reform.pcs.hearings.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;

import java.io.File;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

class HmcGetHearingStubTest {

    private static final File STUB = new File("wiremock/mappings/hmc/get-hearing.json");

    private final ObjectMapper objectMapper = new JacksonConfiguration().getMapper();

    @Test
    void shouldReadTheWiremockHmcGetHearingReply() throws IOException {
        JsonNode body = objectMapper.readTree(STUB).path("response").path("jsonBody");

        GetHearingResponse response = objectMapper.treeToValue(body, GetHearingResponse.class);

        assertThat(response.getRequestDetails().getVersionNumber()).isEqualTo(1);
        assertThat(response.getHearingDetails().getHearingType()).isEqualTo("AAA3-FPH");
        assertThat(response.getHearingDetails().getHearingPriorityType()).isEqualTo("Standard");
        assertThat(response.getHearingDetails().getHearingChannels()).containsExactly("INTER");
        assertThat(response.getCaseDetails().getCaseRef()).isEqualTo("1234567890123456");
        assertThat(response.getPartyDetails()).extracting(PartyDetails::getPartyID).containsExactly("P1", "P2");
        assertThat(response.getHearingResponse().getRequestVersion()).isEqualTo(1);
    }
}
