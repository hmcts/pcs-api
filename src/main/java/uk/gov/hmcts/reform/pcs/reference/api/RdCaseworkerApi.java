package uk.gov.hmcts.reform.pcs.reference.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import java.util.List;

@FeignClient(name = "rd-caseworker", url = "${rd-caseworker.api-url}")
public interface RdCaseworkerApi {

    @PostMapping(value = "/refdata/case-worker/users/fetchUsersById", consumes = "application/json",
        produces = "application/json")
    List<Profile> getProfiles(@RequestBody ProfileRequest request,
                              @RequestHeader("ServiceAuthorization") String serviceToken,
                              @RequestHeader("Authorization") String idamToken);

    record ProfileRequest(List<String> userIds) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Profile(String id, String firstName, String lastName, @JsonProperty("email_id") String email,
                   String suspended, @JsonProperty("work_area") List<WorkArea> workAreas) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record WorkArea(String serviceCode) {
    }
}
