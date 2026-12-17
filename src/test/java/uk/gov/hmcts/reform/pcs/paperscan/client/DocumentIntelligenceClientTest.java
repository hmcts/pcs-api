package uk.gov.hmcts.reform.pcs.paperscan.client;

import com.azure.identity.CredentialUnavailableException;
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

    private static final String BASE_PATH = "/documentintelligence";
    private static final String ANALYZE_PATH = BASE_PATH + "/documentModels/prebuilt-layout:analyze";
    private static final String RESULT_PATH = BASE_PATH + "/documentModels/prebuilt-layout/analyzeResults/abc-123";

    private WireMockServer server;
    private DocumentIntelligenceTokenProvider tokenProvider;
    private DocumentIntelligenceProperties properties;
    private DocumentIntelligenceClient underTest;

    @BeforeEach
    void setUp() {
        server = new WireMockServer(options().dynamicPort());
        server.start();

        tokenProvider = mock(DocumentIntelligenceTokenProvider.class);
        properties = new DocumentIntelligenceProperties();
        properties.setEndpoint(server.baseUrl());
        properties.setApiVersion("2024-11-30");
        properties.setModelId("prebuilt-layout");
        properties.setFeatures("keyValuePairs");
        properties.setEnvironment("local");
        properties.setAuthenticationEnabled(false);

        underTest = new DocumentIntelligenceClient(properties, tokenProvider, new JacksonConfiguration().getMapper());
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void shouldStartAnalysisWithTheDocumentInlineAndReturnThePollUrl() {
        // Given
        String operationLocation = resultUrl();
        server.stubFor(post(urlPathEqualTo(ANALYZE_PATH))
                            .willReturn(aResponse().withStatus(202)
                                            .withHeader("Operation-Location", operationLocation)));
        byte[] document = "%PDF-1.7 scan".getBytes(StandardCharsets.UTF_8);

        // When
        String location = underTest.startAnalysis(document);

        // Then
        assertThat(location).isEqualTo(operationLocation);
        server.verify(postRequestedFor(urlPathEqualTo(ANALYZE_PATH))
                           .withQueryParam("api-version", equalTo("2024-11-30"))
                           .withQueryParam("features", equalTo("keyValuePairs"))
                           .withHeader("Content-Type", WireMock.containing("application/json"))
                           .withHeader("Authorization", absent())
                           .withRequestBody(equalToJson(
                               "{\"base64Source\":\"" + Base64.getEncoder().encodeToString(document) + "\"}")));
    }

    @Test
    void shouldSendTheEntraTokenWhenAuthenticationIsEnabled() {
        // Given
        properties.setAuthenticationEnabled(true);
        when(tokenProvider.getToken()).thenReturn("entra-token");
        server.stubFor(post(urlPathEqualTo(ANALYZE_PATH))
                            .willReturn(aResponse().withStatus(202).withHeader("Operation-Location", resultUrl())));
        server.stubFor(get(urlPathEqualTo(RESULT_PATH))
                            .willReturn(aResponse().withStatus(200).withBody("{\"status\":\"running\"}")));

        // When
        underTest.startAnalysis(new byte[] {1});
        underTest.getResult(resultUrl());

        // Then
        server.verify(postRequestedFor(urlPathEqualTo(ANALYZE_PATH))
                           .withHeader("Authorization", equalTo("Bearer entra-token")));
        server.verify(getRequestedFor(urlPathEqualTo(RESULT_PATH))
                           .withHeader("Authorization", equalTo("Bearer entra-token")));
    }

    @Test
    void shouldReportARunningAnalysis() {
        // Given
        server.stubFor(get(urlPathEqualTo(RESULT_PATH))
                            .willReturn(aResponse().withStatus(200).withBody("{\"status\":\"running\"}")));

        // When
        AnalysisOutcome outcome = underTest.getResult(resultUrl());

        // Then
        assertThat(outcome.state()).isEqualTo(State.RUNNING);
    }

    @Test
    void shouldReturnTheKeyValuePairsOfASucceededAnalysis() {
        // Given
        server.stubFor(get(urlPathEqualTo(RESULT_PATH)).willReturn(aResponse().withStatus(200).withBody("""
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
        server.stubFor(get(urlPathEqualTo(RESULT_PATH)).willReturn(aResponse().withStatus(200).withBody("""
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
        server.stubFor(get(urlPathEqualTo(RESULT_PATH)).willReturn(aResponse().withStatus(400).withBody("""
            {"error":{"message":"Blocked","type":"invalid_request_error","code":"content_filtered"}}
            """)));

        // When
        AnalysisOutcome outcome = underTest.getResult(resultUrl());

        // Then
        assertThat(outcome.state()).isEqualTo(State.FAILED);
        assertThat(outcome.failureReason()).contains("content safety");
    }

    @Test
    void shouldNotRetryARequestDocumentIntelligenceRejects() {
        // Given
        server.stubFor(post(urlPathEqualTo(ANALYZE_PATH)).willReturn(aResponse().withStatus(403).withBody("""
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
    void shouldRetryWhenDocumentIntelligenceIsBusyOrUnavailable() {
        // Given
        server.stubFor(post(urlPathEqualTo(ANALYZE_PATH)).willReturn(aResponse().withStatus(429)));
        server.stubFor(get(urlPathEqualTo(RESULT_PATH)).willReturn(aResponse().withStatus(503)));

        // When / Then
        assertThatThrownBy(() -> underTest.startAnalysis(new byte[] {1}))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> assertThat(e.isRetryable()).isTrue());
        assertThatThrownBy(() -> underTest.getResult(resultUrl()))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> assertThat(e.isRetryable()).isTrue());
    }

    @Test
    void shouldFailAtOnceWhenTheLocalStubIsNotRunning() {
        // Given
        server.stop();

        // When / Then
        assertThatThrownBy(() -> underTest.startAnalysis(new byte[] {1}))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> {
                assertThat(e.isRetryable()).isFalse();
                assertThat(e.getMessage()).contains("not configured in this environment");
            });
    }

    @Test
    void shouldRetryWhenDocumentIntelligenceCannotBeReached() {
        // Given
        properties.setAuthenticationEnabled(true);
        when(tokenProvider.getToken()).thenReturn("entra-token");
        server.stop();

        // When / Then
        assertThatThrownBy(() -> underTest.startAnalysis(new byte[] {1}))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> assertThat(e.isRetryable()).isTrue());
    }

    @Test
    void shouldNotBeConfiguredWithAuthenticationOffOutsideTheLocalEnvironment() {
        // Given
        properties.setEnvironment("preview-pr-1");

        // When / Then
        assertThatThrownBy(() -> underTest.startAnalysis(new byte[] {1}))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> {
                assertThat(e.isRetryable()).isFalse();
                assertThat(e.getMessage()).isEqualTo("Document Intelligence is not configured in this environment");
            });
        server.verify(0, postRequestedFor(urlPathEqualTo(ANALYZE_PATH)));
    }

    @Test
    void shouldNotBeConfiguredWithAuthenticationOnButNoEndpoint() {
        // Given
        properties.setAuthenticationEnabled(true);
        properties.setEndpoint(" ");

        // When / Then
        assertThatThrownBy(underTest::requireConfigured).isInstanceOf(DocumentIntelligenceException.class);
    }

    @Test
    void shouldFailPermanentlyWhenTheEntraCredentialIsUnavailable() {
        // Given
        properties.setAuthenticationEnabled(true);
        when(tokenProvider.getToken()).thenThrow(new CredentialUnavailableException("no credential"));

        // When / Then
        assertThatThrownBy(() -> underTest.startAnalysis(new byte[] {1}))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> {
                assertThat(e.isRetryable()).isFalse();
                assertThat(e.getMessage()).contains("Could not authenticate to Document Intelligence");
            });
        assertThatThrownBy(() -> underTest.getResult(resultUrl()))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> assertThat(e.isRetryable()).isFalse());
        server.verify(0, postRequestedFor(urlPathEqualTo(ANALYZE_PATH)));
    }

    @Test
    void shouldFailWhenNoOperationLocationIsSent() {
        // Given
        server.stubFor(post(urlPathEqualTo(ANALYZE_PATH)).willReturn(aResponse().withStatus(202)));

        // When / Then
        assertThatThrownBy(() -> underTest.startAnalysis(new byte[] {1}))
            .isInstanceOf(DocumentIntelligenceException.class)
            .hasMessageContaining("Operation-Location");
    }

    @Test
    void shouldRefuseToSendCredentialsToAnotherHost() {
        // Given
        server.stubFor(post(urlPathEqualTo(ANALYZE_PATH)).willReturn(
            aResponse().withStatus(202).withHeader("Operation-Location",
                                                   "https://backend.example.invalid/documentModels/x/analyzeResults/1")));

        // When / Then
        assertThatThrownBy(() -> underTest.startAnalysis(new byte[] {1}))
            .isInstanceOfSatisfying(DocumentIntelligenceException.class, e -> assertThat(e.isRetryable()).isFalse());
        assertThatThrownBy(() -> underTest.getResult("https://backend.example.invalid/documentModels/x/analyzeResults/1"))
            .isInstanceOf(DocumentIntelligenceException.class);
    }

    private String resultUrl() {
        return server.baseUrl() + RESULT_PATH + "?api-version=2024-11-30";
    }
}
