package uk.gov.hmcts.reform.pcs.hearings.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import feign.FeignException;
import feign.Request;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.hearings.model.DeleteHearingRequest;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingRequest;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.UpdateHearingRequest;
import uk.gov.hmcts.reform.pcs.hearings.service.api.HmcHearingApi;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HmcHearingServiceTest {

    @Mock
    private HmcHearingApi hmcHearingApi;
    @Mock
    private AuthTokenGenerator authTokenGenerator;
    @Mock
    private IdamTokenProvider systemUpdateUserTokenProvider;

    private HmcHearingService hmcHearingService;

    private static final String AUTH_HEADER = "Bearer token";
    private static final String SERVICE_AUTH_HEADER = "ServiceAuthToken";
    private static final String DEPLOYMENT_ID = null;
    private static final String DATA_STORE_URL = null;
    private static final String HEARING_ID = "123";
    private static final String CASE_REFERENCE = "1234567890123456";

    private Logger serviceLogger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        serviceLogger = (Logger) LoggerFactory.getLogger(HmcHearingService.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        serviceLogger.addAppender(logAppender);
        when(authTokenGenerator.generate()).thenReturn(SERVICE_AUTH_HEADER);
        when(systemUpdateUserTokenProvider.getAuthToken()).thenReturn(AUTH_HEADER);
        hmcHearingService = new HmcHearingService(hmcHearingApi, authTokenGenerator, systemUpdateUserTokenProvider);
    }

    @AfterEach
    void tearDown() {
        serviceLogger.detachAppender(logAppender);
    }

    @Test
    void shouldCreateHearing() {
        HearingRequest request = new HearingRequest();
        HearingResponse response = new HearingResponse();

        when(hmcHearingApi.createHearing(AUTH_HEADER, SERVICE_AUTH_HEADER,
            DEPLOYMENT_ID, DATA_STORE_URL, request)).thenReturn(response);

        HearingResponse result = hmcHearingService.createHearing(request);

        assertThat(result).isNotNull().isEqualTo(response);
        verify(hmcHearingApi).createHearing(AUTH_HEADER, SERVICE_AUTH_HEADER, DEPLOYMENT_ID, DATA_STORE_URL, request);
    }

    @Test
    void shouldUpdateHearing() {
        UpdateHearingRequest request = new UpdateHearingRequest();
        HearingResponse response = new HearingResponse();

        when(hmcHearingApi.updateHearing(AUTH_HEADER,
            SERVICE_AUTH_HEADER, DEPLOYMENT_ID, DATA_STORE_URL, HEARING_ID, request)).thenReturn(response);

        HearingResponse result = hmcHearingService.updateHearing(HEARING_ID, request);

        assertThat(result).isNotNull().isEqualTo(response);
        verify(hmcHearingApi).updateHearing(AUTH_HEADER, SERVICE_AUTH_HEADER,
            DEPLOYMENT_ID, DATA_STORE_URL, HEARING_ID, request);
    }

    @Test
    void shouldDeleteHearing() {
        DeleteHearingRequest request = new DeleteHearingRequest();
        HearingResponse response = new HearingResponse();

        // Ensure that the API method is mocked correctly
        when(hmcHearingApi.deleteHearing(AUTH_HEADER, SERVICE_AUTH_HEADER,
            DEPLOYMENT_ID, DATA_STORE_URL, HEARING_ID, request)).thenReturn(response);

        // Call the service method that triggers the API method
        HearingResponse result = hmcHearingService.deleteHearing(HEARING_ID, request);

        // Debugging output to check if the result is null
        System.out.println("Delete Hearing Response: " + result);
        System.out.println("Deployment ID used: " + DEPLOYMENT_ID);

        // Check that the result is not null and equals the expected response
        assertThat(result).isNotNull().isEqualTo(response);

        // Verify that the deleteHearing method was called once with the correct arguments
        verify(hmcHearingApi).deleteHearing(AUTH_HEADER, SERVICE_AUTH_HEADER,
            DEPLOYMENT_ID, DATA_STORE_URL, HEARING_ID, request);
    }

    @Test
    void shouldGetHearingAndLogTheCall() {
        GetHearingResponse response = new GetHearingResponse();

        when(hmcHearingApi.getHearing(AUTH_HEADER, SERVICE_AUTH_HEADER,
            DEPLOYMENT_ID, DATA_STORE_URL, HEARING_ID, null)).thenReturn(response);

        GetHearingResponse result = hmcHearingService.getHearing(CASE_REFERENCE, HEARING_ID);

        assertThat(result).isNotNull().isEqualTo(response);
        verify(hmcHearingApi).getHearing(AUTH_HEADER, SERVICE_AUTH_HEADER,
            DEPLOYMENT_ID, DATA_STORE_URL, HEARING_ID, null);
        assertThat(logAppender.list)
            .extracting(ILoggingEvent::getLevel, ILoggingEvent::getFormattedMessage)
            .containsExactly(tuple(Level.INFO, "HMC GET hearing: case 1234567890123456, hearing 123, status 200"));
    }

    @Test
    void shouldSendTheConfiguredDataStoreUrlToHmc() {
        String previewDataStore = "https://ccd-data-store-api-pcs-api-pr-1.preview.platform.hmcts.net";
        hmcHearingService.setDataStoreUrl(previewDataStore);

        hmcHearingService.getHearing(CASE_REFERENCE, HEARING_ID);

        verify(hmcHearingApi).getHearing(AUTH_HEADER, SERVICE_AUTH_HEADER, DEPLOYMENT_ID, previewDataStore,
                                         HEARING_ID, null);
    }

    @Test
    void shouldOmitTheDataStoreUrlWhenItIsBlank() {
        hmcHearingService.setDataStoreUrl("  ");

        hmcHearingService.getHearing(CASE_REFERENCE, HEARING_ID);

        verify(hmcHearingApi).getHearing(AUTH_HEADER, SERVICE_AUTH_HEADER, DEPLOYMENT_ID, null, HEARING_ID, null);
    }

    @Test
    void shouldLogAndRethrowWhenGetHearingFails() {
        FeignException.NotFound notFound = new FeignException.NotFound(
            "not found",
            Request.create(Request.HttpMethod.GET, "/hearing/123", Map.of(), null, StandardCharsets.UTF_8, null),
            null,
            null
        );
        when(hmcHearingApi.getHearing(AUTH_HEADER, SERVICE_AUTH_HEADER, DEPLOYMENT_ID, DATA_STORE_URL,
                                      HEARING_ID, null))
            .thenThrow(notFound);

        assertThatThrownBy(() -> hmcHearingService.getHearing(CASE_REFERENCE, HEARING_ID)).isSameAs(notFound);
        assertThat(logAppender.list)
            .extracting(ILoggingEvent::getLevel, ILoggingEvent::getFormattedMessage)
            .containsExactly(tuple(Level.ERROR,
                                   "HMC GET hearing failed: case 1234567890123456, hearing 123, status 404"));
    }
}
