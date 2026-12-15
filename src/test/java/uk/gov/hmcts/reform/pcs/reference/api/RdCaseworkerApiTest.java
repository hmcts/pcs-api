package uk.gov.hmcts.reform.pcs.reference.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.reference.api.RdCaseworkerApi.Profile;
import uk.gov.hmcts.reform.pcs.reference.api.RdCaseworkerApi.ProfileRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RdCaseworkerApiTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void usesTheStaffApiJsonContract() throws Exception {
        assertThat(mapper.readTree(mapper.writeValueAsString(new ProfileRequest(List.of("staff-id")))))
            .isEqualTo(mapper.readTree("{\"userIds\":[\"staff-id\"]}"));
        Profile profile = mapper.readValue("""
            {"id":"staff-id","first_name":"Alex","last_name":"Smith","email_id":"alex.smith@example.test",
             "suspended":"false","work_area":[{"service_code":"AAA3","area_of_work":"Civil"}],
             "base_location":[],"role":[],"unknown_field":"ignored"}
            """, Profile.class);
        assertThat(profile.id()).isEqualTo("staff-id");
        assertThat(profile.firstName()).isEqualTo("Alex");
        assertThat(profile.lastName()).isEqualTo("Smith");
        assertThat(profile.email()).isEqualTo("alex.smith@example.test");
        assertThat(profile.workAreas()).singleElement().extracting(RdCaseworkerApi.WorkArea::serviceCode)
            .isEqualTo("AAA3");
    }
}
