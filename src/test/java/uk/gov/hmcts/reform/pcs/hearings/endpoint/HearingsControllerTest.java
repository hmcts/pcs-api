package uk.gov.hmcts.reform.pcs.hearings.endpoint;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import uk.gov.hmcts.reform.pcs.hearings.model.DeleteHearingRequest;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingRequest;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.UpdateHearingRequest;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HearingsControllerTest {

    @Mock
    private HmcHearingService hmcHearingService;
    @Mock
    private FeatureToggleService featureToggleService;

    @InjectMocks
    private HearingsController hearingsController;

    private static final String AUTH_HEADER = "Bearer token";
    private static final String SERVICE_AUTH_HEADER = "ServiceAuthToken";

    @BeforeEach
    void setUp() {
        lenient().when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
    }

    @Test
    void shouldCreateHearing() {
        HearingRequest request = new HearingRequest();
        HearingResponse response = new HearingResponse();

        when(hmcHearingService.createHearing(request)).thenReturn(response);

        ResponseEntity<HearingResponse> result =
            hearingsController.createHearing(AUTH_HEADER, SERVICE_AUTH_HEADER, request);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).isEqualTo(response);
        verify(hmcHearingService).createHearing(request);
    }

    @Test
    void shouldUpdateHearing() {
        UpdateHearingRequest request = new UpdateHearingRequest();
        HearingResponse response = new HearingResponse();

        when(hmcHearingService.updateHearing("123", request)).thenReturn(response);

        ResponseEntity<HearingResponse> result =
            hearingsController.updateHearing(AUTH_HEADER, SERVICE_AUTH_HEADER, "123", request);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).isEqualTo(response);
        verify(hmcHearingService).updateHearing("123", request);
    }

    @Test
    void shouldDeleteHearing() {
        DeleteHearingRequest request = new DeleteHearingRequest();
        HearingResponse response = new HearingResponse();

        when(hmcHearingService.deleteHearing("123", request)).thenReturn(response);

        ResponseEntity<HearingResponse> result =
            hearingsController.deleteHearing(AUTH_HEADER, SERVICE_AUTH_HEADER, "123", request);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).isEqualTo(response);
        verify(hmcHearingService).deleteHearing("123", request);
    }

    @Test
    void shouldGetHearing() {
        GetHearingResponse response = new GetHearingResponse();

        when(hmcHearingService.getHearing(null, "123")).thenReturn(response);

        ResponseEntity<GetHearingResponse> result =
            hearingsController.getHearing(AUTH_HEADER, SERVICE_AUTH_HEADER, "123");

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).isEqualTo(response);
        verify(hmcHearingService).getHearing(null, "123");
    }

    @Test
    void shouldReturnNotFoundForCreateHearingWhenHmcIntegrationDisabled() {
        givenHmcIntegrationDisabled();

        ResponseEntity<HearingResponse> result =
            hearingsController.createHearing(AUTH_HEADER, SERVICE_AUTH_HEADER, new HearingRequest());

        assertNotFoundWithoutCallingHmc(result);
    }

    @Test
    void shouldReturnNotFoundForUpdateHearingWhenHmcIntegrationDisabled() {
        givenHmcIntegrationDisabled();

        ResponseEntity<HearingResponse> result =
            hearingsController.updateHearing(AUTH_HEADER, SERVICE_AUTH_HEADER, "123", new UpdateHearingRequest());

        assertNotFoundWithoutCallingHmc(result);
    }

    @Test
    void shouldReturnNotFoundForDeleteHearingWhenHmcIntegrationDisabled() {
        givenHmcIntegrationDisabled();

        ResponseEntity<HearingResponse> result =
            hearingsController.deleteHearing(AUTH_HEADER, SERVICE_AUTH_HEADER, "123", new DeleteHearingRequest());

        assertNotFoundWithoutCallingHmc(result);
    }

    @Test
    void shouldReturnNotFoundForGetHearingWhenHmcIntegrationDisabled() {
        givenHmcIntegrationDisabled();

        ResponseEntity<GetHearingResponse> result =
            hearingsController.getHearing(AUTH_HEADER, SERVICE_AUTH_HEADER, "123");

        assertNotFoundWithoutCallingHmc(result);
    }

    private void givenHmcIntegrationDisabled() {
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(false);
    }

    private void assertNotFoundWithoutCallingHmc(ResponseEntity<?> result) {
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(result.getBody()).isNull();
        verifyNoInteractions(hmcHearingService);
    }
}
