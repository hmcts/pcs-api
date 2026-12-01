package uk.gov.hmcts.reform.pcs.reference.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import java.time.LocalDate;
import java.util.List;

@FeignClient(name = "rd-judicial", url = "${rd-judicial.api-url}")
public interface RdJudicialApi {

    @PostMapping(value = "/refdata/judicial/users", consumes = "application/json",
        produces = "application/vnd.jrd.api+json;Version=2.0")
    List<Profile> getProfiles(@RequestBody ProfileRequest request,
                              @RequestHeader("ServiceAuthorization") String serviceToken,
                              @RequestHeader("Authorization") String idamToken);

    record ProfileRequest(@JsonProperty("sidam_ids") List<String> sidamIds) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Profile(String sidamId, String title, String fullName, String knownAs, String surname,
                   String activeFlag, String deletedFlag, List<Appointment> appointments) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Appointment(String appointment, String isPrincipalAppointment, String epimmsId, LocalDate startDate,
                       LocalDate endDate) {
    }
}
