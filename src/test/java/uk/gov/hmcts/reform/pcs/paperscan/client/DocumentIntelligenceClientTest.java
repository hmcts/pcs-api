package uk.gov.hmcts.reform.pcs.paperscan.client;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.paperscan.client.AnalysisOutcome.State;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentIntelligenceClientTest {

    private static final String BASE_PATH = "/ai/platform/v1/document-intelligence";
    private static final String ANALYZE_PATH = BASE_PATH + "/documentModels/prebuilt-layout:analyze";
    private static final String RESULT_PATH = BASE_PATH + "/documentModels/prebuilt-layout/analyzeResults/abc-123";

    private WireMockServer gateway;
    private GatewayTokenProvider tokenProvider;
    private DocumentIntelligenceProperties properties;
    private DocumentIntelligenceClient underTest;

    @BeforeEach
    void setUp() {
        gateway = new WireMockServer(options().dynamicPort());
        gateway.start();

        tokenProvider = mock(GatewayTokenProvider.class);
        properties = new DocumentIntelligenceProperties();
        properties.setBaseUrl(gateway.baseUrl() + BASE_PATH);
        properties.setApiVersion("2024-11-30");
        properties.setModelId("prebuilt-layout");
        properties.setFeatures("keyValuePairs");
        properties.setEnvironment("local");
        properties.setAuthenticationEnabled(false);

        underTest = new DocumentIntelligenceClient(properties, tokenProvider, new JacksonConfiguration().getMapper());
    }

    @AfterEach
    void tearDown() {
        gateway.stop();
    }

    @Test
    void shouldStartAnalysisWithTheDocumentInlineAndReturnTheGatewayPollUrl() {
        // Given
        String operationLocation = resultUrl();
        gateway.stubFor(post(urlPathEqualTo(ANALYZE_PATH))
                            .willReturn(aResponse().withStatus(202)
                                            .withHeader("Operation-Location", operationLocation)));
        byte[] document = "%PDF-1.7 scan".getBytes(StandardCharsets.UTF_8);

        // When
        String location = underTest.startAnalysis(document);

        // Then
        assertThat(location).isEqualTo(operationLocation);
        gateway.verify(postRequestedFor(urlPathEqualTo(ANALYZE_PATH))
                           .withQueryParam("api-version", equalTo("2024-11-30"))
                           .withQueryParam("features", equalTo("keyValuePairs"))
                           .withHeader("Content-Type", WireMock.containing("application/json"))
                           .withHeader("Authorization", absent())
                           .withHeader("Ocp-Apim-Subscription-Key", absent())
                           .withRequestBody(equalToJson(
                               "{\"base64Source\":\"" + Base64.getEncoder().encodeToString(document) + "\"}")));
    }

    @Test
    void shouldSendBothGatewayCredentialsWhenAuthenticationIsEnabled() {
        // Given
        properties.setAuthenticationEnabled(true);
        properties.setSubscriptionKey("subscription-key");
        when(tokenProvider.getToken()).thenReturn("entra-token");
        gateway.stubFor(post(urlPathEqualTo(ANALYZE_PATH))
                            .willReturn(aResponse().withStatus(202).withHeader("Operation-Location", resultUrl())));
        gateway.stubFor(get(urlPathEqualTo(RESULT_PATH))
                            .willReturn(aResponse().withStatus(200).withBody("{\"status\":\"running\"}")));

        // When
        underTest.startAnalysis(new byte[] {1});
        underTest.getResult(resultUrl());

        // Then
        gateway.verify(postRequestedFor(urlPathEqualTo(ANALYZE_PATH))
                           .withHeader("Authorization", equalTo("Bearer entra-token"))
                           .withHeader("Ocp-Apim-Subscription-Key", equalTo("subscription-key")));
        gateway.verify(getRequestedFor(urlPathEqualTo(RESULT_PATH))
                           .withHeader("Authorization", equalTo("Bearer entra-token"))
                           .withHeader("Ocp-Apim-Subscription-Key", equalTo("subscription-key")));
    }

    @Test
    void shouldReportARunningAnalysis() {
        // Given
        gateway.stubFor(get(urlPathEqualTo(RESULT_PATH))
                            .willReturn(aResponse().withStatus(200).withBody("{\"status\":\"running\"}")));

        // When
        AnalysisOutcome outcome = underTest.getResult(resultUrl());

        // Then
        assertThat(outcome.state()).isEqualTo(State.RUNNING);
    }

    @Test
    void shouldReturnTheKeyValuePairsOfASucceededAnalysis() {
        // Given
        gateway.stubFor(get(urlPathEqualTo(RESULT_PATH)).willReturn(aResponse().withStatus(200).withBody("""
            {"status":"succeeded","analyzeResult":{"modelId":"prebuilt-layout","keyValuePairs":[
              {"key":{"content":"Total arrears","boundingRegions":[{"pageNumber":2}]},
               "value":{"content":"£10.00"},"confidence":0.9}]}}
            """)));

        // When
        AnalysisOutcome outcome = underTest.getResult(resultUrl());

        // Then
        assertThat(outcome.state()).isEqualTo(State.SUCCEEDED);
        assertThat(outcome.result().keyValuePairs()).singleElement().satisfies(pair -> {
            assertThat(pair.key().content()).isEqualTo("Total arrears");
            assertThat(pair.key().boundingRegions().getFirst().pageNumber()).isEqualTo(2);
            assertThat(pair.value().content()).isEqualTo("£10.00");
            assertThat(pair.confidence()).isEqualTo(0.9);
        });
    }

    @Test
    void shouldReportAFailedAnalysisWithItsReason() {
        // Given
        gateway.stubFor(get(urlPathEqualTo(RESULT_PATH)).willReturn(aResponse().withStatus(200).withBody("""
            {"status":"failed","error":{"code":"InvalidContent","message":"The file is corrupted."}}
            """)));

        // When
        AnalysisOutcome outcome = underTest.getResult(resultUrl());

        // Then
        assertThat(outcome.state()).isEqualTo(State.FAILED);
        assertThat(outcome.failureReason()).isEqualTo("InvalidContent: The file is corrupted.");
    }

    @Test
    void shouldTreatContentFilteredAsAFailedAnalysis() {
        // Given
        gateway.stubFor(get(urlPathEqualTo(RESULT_PATH)).willReturn(aResponse().withStatus(400).withBody("""
            {"error":{"message":"Blocked","type":"invalid_request_error","code":"content_filtered"}}
            """)));

        // When
        AnalysisOutcome outcome = underTest.getResult(resultUrl());

        // Then
        assertThat(outcome.state()).isEqualTo(State.FAILED);
        assertThat(outcome.failureReason()).contains("content safety");
    }

    @Test
    void shouldNotRetryARequestTheGatewayRejects() {
        // Given
        gateway.stubFor(post(urlPathEqualTo(ANALYZE_PATH)).willReturn(aResponse().withStatus(403).withBody("""
            {"error":{"message":"no role","type":"permission_error","code":"missing_role"}}
            """)));

        // When / Then
        assertThatThrownBy(() -> underTest.startAnalysis(new byte[] {1}))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> {
                assertThat(e.isRetryable()).isFalse();
                assertThat(e.getMessage()).contains("403").contains("missing_role");
            });
    }

    @Test
    void shouldRetryWhenTheGatewayIsBusyOrUnavailable() {
        // Given
        gateway.stubFor(post(urlPathEqualTo(ANALYZE_PATH)).willReturn(aResponse().withStatus(429)));
        gateway.stubFor(get(urlPathEqualTo(RESULT_PATH)).willReturn(aResponse().withStatus(503)));

        // When / Then
        assertThatThrownBy(() -> underTest.startAnalysis(new byte[] {1}))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> assertThat(e.isRetryable()).isTrue());
        assertThatThrownBy(() -> underTest.getResult(resultUrl()))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> assertThat(e.isRetryable()).isTrue());
    }

    @Test
    void shouldFailAtOnceWhenTheLocalStubIsNotRunning() {
        // Given
        gateway.stop();

        // When / Then
        assertThatThrownBy(() -> underTest.startAnalysis(new byte[] {1}))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> {
                assertThat(e.isRetryable()).isFalse();
                assertThat(e.getMessage()).contains("not configured in this environment");
            });
    }

    @Test
    void shouldRetryWhenTheRealGatewayCannotBeReached() {
        // Given
        properties.setAuthenticationEnabled(true);
        properties.setSubscriptionKey("subscription-key");
        when(tokenProvider.getToken()).thenReturn("entra-token");
        gateway.stop();

        // When / Then
        assertThatThrownBy(() -> underTest.startAnalysis(new byte[] {1}))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> assertThat(e.isRetryable()).isTrue());
    }

    @Test
    void shouldNotBeConfiguredWithoutCredentialsOutsideTheLocalEnvironment() {
        // Given
        properties.setEnvironment("preview-pr-1");

        // When / Then
        assertThatThrownBy(() -> underTest.startAnalysis(new byte[] {1}))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> {
                assertThat(e.isRetryable()).isFalse();
                assertThat(e.getMessage()).isEqualTo("Document Intelligence is not configured in this environment");
            });
        gateway.verify(0, postRequestedFor(urlPathEqualTo(ANALYZE_PATH)));
    }

    @Test
    void shouldNotBeConfiguredWithCredentialsOnButNoSubscriptionKey() {
        // Given
        properties.setAuthenticationEnabled(true);
        properties.setSubscriptionKey(" ");

        // When / Then
        assertThatThrownBy(underTest::requireConfigured).isInstanceOf(DocumentIntelligenceException.class);
    }

    @Test
    void shouldFailWhenTheGatewaySendsNoOperationLocation() {
        // Given
        gateway.stubFor(post(urlPathEqualTo(ANALYZE_PATH)).willReturn(aResponse().withStatus(202)));

        // When / Then
        assertThatThrownBy(() -> underTest.startAnalysis(new byte[] {1}))
            .isInstanceOf(DocumentIntelligenceException.class)
            .hasMessageContaining("Operation-Location");
    }

    @Test
    void shouldRefuseToSendCredentialsToAnotherHost() {
        // Given
        gateway.stubFor(post(urlPathEqualTo(ANALYZE_PATH)).willReturn(
            aResponse().withStatus(202).withHeader("Operation-Location",
                                                   "https://backend.example.invalid/documentModels/x/analyzeResults/1")));

        // When / Then
        assertThatThrownBy(() -> underTest.startAnalysis(new byte[] {1}))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> assertThat(e.isRetryable()).isFalse());
        assertThatThrownBy(() -> underTest.getResult("https://backend.example.invalid/documentModels/x/analyzeResults/1"))
            .isInstanceOf(DocumentIntelligenceException.class);
    }

    private String resultUrl() {
        return gateway.baseUrl() + RESULT_PATH + "?api-version=2024-11-30";
    }
}
