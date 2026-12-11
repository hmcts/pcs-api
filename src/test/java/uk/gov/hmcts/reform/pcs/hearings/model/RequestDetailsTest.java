package uk.gov.hmcts.reform.pcs.hearings.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RequestDetailsTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldNotSendAStatusWhenCreatingOrUpdatingAHearing() throws Exception {
        RequestDetails requestDetails = new RequestDetails();
        requestDetails.setVersionNumber(1);

        assertThat(objectMapper.writeValueAsString(requestDetails)).isEqualTo("{\"versionNumber\":1}");
    }

    @Test
    void shouldReadTheStatusFromHmcsReply() throws Exception {
        RequestDetails requestDetails =
            objectMapper.readValue("{\"versionNumber\":2,\"status\":\"LISTED\"}", RequestDetails.class);

        assertThat(requestDetails.getStatus()).isEqualTo("LISTED");
        assertThat(requestDetails.getVersionNumber()).isEqualTo(2);
    }
}
