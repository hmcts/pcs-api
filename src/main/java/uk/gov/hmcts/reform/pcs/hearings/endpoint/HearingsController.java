package uk.gov.hmcts.reform.pcs.hearings.endpoint;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import uk.gov.hmcts.reform.pcs.hearings.model.DeleteHearingRequest;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingRequest;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.UpdateHearingRequest;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static uk.gov.hmcts.reform.pcs.hearings.constants.HearingConstants.SERVICE_AUTHORIZATION;

/**
 * This controller will just pass through the input to HMC currently,
 * request and response will change when actual functionality is developed.
 * Every endpoint returns 404 while the HMC integration feature flag is off.
 */
@RestController
@RequestMapping("/hearing")
@Tag(name = "Hearings")
public class HearingsController {

    private final HmcHearingService hmcHearingService;
    private final FeatureToggleService featureToggleService;

    public HearingsController(HmcHearingService hmcHearingService, FeatureToggleService featureToggleService) {
        this.hmcHearingService = hmcHearingService;
        this.featureToggleService = featureToggleService;
    }

    @PostMapping(value = "/", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<HearingResponse> createHearing(
        @RequestHeader(AUTHORIZATION) String authorisation,
        @RequestHeader(SERVICE_AUTHORIZATION) String serviceAuthorization,
        @RequestBody HearingRequest hearingPayload) {
        if (!isHmcIntegrationEnabled()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(hmcHearingService.createHearing(hearingPayload));
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<HearingResponse> updateHearing(
        @RequestHeader(AUTHORIZATION) String authorisation,
        @RequestHeader(SERVICE_AUTHORIZATION) String serviceAuthorization,
        @PathVariable("id") String id,
        @RequestBody UpdateHearingRequest hearingPayload) {
        if (!isHmcIntegrationEnabled()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(hmcHearingService.updateHearing(id, hearingPayload));
    }

    @DeleteMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<HearingResponse> deleteHearing(
        @RequestHeader(AUTHORIZATION) String authorisation,
        @RequestHeader(SERVICE_AUTHORIZATION) String serviceAuthorization,
        @PathVariable("id") String id,
        @RequestBody DeleteHearingRequest hearingDeletePayload) {
        if (!isHmcIntegrationEnabled()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(hmcHearingService.deleteHearing(id, hearingDeletePayload));
    }

    @GetMapping(value = "/{id}")
    ResponseEntity<GetHearingResponse> getHearing(
        @RequestHeader(AUTHORIZATION) String authorisation,
        @RequestHeader(SERVICE_AUTHORIZATION) String serviceAuthorization,
        @PathVariable("id") String id) {
        if (!isHmcIntegrationEnabled()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(hmcHearingService.getHearing(null, id));
    }

    private boolean isHmcIntegrationEnabled() {
        return featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION);
    }
}
