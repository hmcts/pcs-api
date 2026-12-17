package uk.gov.hmcts.reform.pcs.paperscan.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation;

import java.net.ConnectException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;

/**
 * Calls Document Intelligence through the HMCTS AI Gateway. Analysis is asynchronous: {@link #startAnalysis} returns
 * the gateway URL from the {@code Operation-Location} header and {@link #getResult} reads it once.
 */
@Slf4j
@Component
public class DocumentIntelligenceClient {

    static final String SUBSCRIPTION_KEY_HEADER = "Ocp-Apim-Subscription-Key";
    static final String OPERATION_LOCATION_HEADER = "Operation-Location";
    static final String CONTENT_FILTERED = "content_filtered";
    static final String NOT_CONFIGURED = "Document Intelligence is not configured in this environment";

    private final DocumentIntelligenceProperties properties;
    private final GatewayTokenProvider tokenProvider;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public DocumentIntelligenceClient(DocumentIntelligenceProperties properties,
                                      GatewayTokenProvider tokenProvider,
                                      ObjectMapper objectMapper) {
        this.properties = properties;
        this.tokenProvider = tokenProvider;
        this.objectMapper = objectMapper;

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getConnectTimeout());
        requestFactory.setReadTimeout(properties.getReadTimeout());
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    /**
     * Starts the analysis of a document and returns the gateway URL to poll for the result.
     */
    /**
     * Fails at once, without retries, where there is no gateway to call: with credentials off the client can only talk
     * to the local stub, and with them on it needs the subscription key.
     */
    public void requireConfigured() {
        boolean usable = properties.isAuthenticationEnabled()
            ? StringUtils.isNotBlank(properties.getSubscriptionKey())
            : DocumentIntelligenceProperties.LOCAL_ENVIRONMENT.equals(properties.getEnvironment());
        if (!usable) {
            throw new DocumentIntelligenceException(NOT_CONFIGURED, false);
        }
    }

    public String startAnalysis(byte[] document) {
        requireConfigured();
        URI uri = UriComponentsBuilder.fromUriString(properties.getBaseUrl())
            .path("/documentModels/{modelId}:analyze")
            .queryParam("api-version", properties.getApiVersion())
            .queryParamIfPresent("features", Optional.ofNullable(properties.getFeatures())
                .filter(features -> !features.isBlank()))
            .buildAndExpand(properties.getModelId())
            .encode()
            .toUri();

        Map<String, String> body = Map.of("base64Source", Base64.getEncoder().encodeToString(document));

        GatewayResponse response = call(restClient.post()
                                            .uri(uri)
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .body(body));

        if (response.status().value() != 202) {
            throw failure("Starting the analysis", response);
        }

        String operationLocation = response.headers().getFirst(OPERATION_LOCATION_HEADER);
        if (operationLocation == null || operationLocation.isBlank()) {
            throw new DocumentIntelligenceException("The gateway accepted the document but sent no "
                                                        + OPERATION_LOCATION_HEADER, true);
        }
        requireGatewayLocation(operationLocation);
        return operationLocation;
    }

    public AnalysisOutcome getResult(String operationLocation) {
        requireGatewayLocation(operationLocation);

        GatewayResponse response = call(restClient.get().uri(URI.create(operationLocation)));

        if (response.status().value() == 400 && CONTENT_FILTERED.equals(errorCode(response.body()))) {
            return AnalysisOutcome.failed("The gateway's content safety filter blocked the document");
        }
        if (!response.status().is2xxSuccessful()) {
            throw failure("Reading the analysis result", response);
        }

        AnalyzeOperation operation = parse(response.body());
        String status = operation.status() == null ? "" : operation.status();
        return switch (status) {
            case "succeeded" -> {
                if (operation.analyzeResult() == null) {
                    throw new DocumentIntelligenceException("The analysis succeeded but returned no result", false);
                }
                yield AnalysisOutcome.succeeded(operation.analyzeResult());
            }
            case "failed" -> AnalysisOutcome.failed(describe(operation.error()));
            case "notStarted", "running" -> AnalysisOutcome.running();
            default -> throw new DocumentIntelligenceException("Unexpected analysis status: " + status, false);
        };
    }

    private GatewayResponse call(RestClient.RequestHeadersSpec<?> request) {
        RestClient.RequestHeadersSpec<?> authenticated = request.headers(this::addCredentials);
        try {
            return authenticated.exchange((req, res) -> new GatewayResponse(
                res.getStatusCode(), res.getHeaders(), new String(res.getBody().readAllBytes(),
                                                                   StandardCharsets.UTF_8)));
        } catch (Exception e) {
            boolean stubDown = !properties.isAuthenticationEnabled() && causedByRefusedConnection(e);
            throw new DocumentIntelligenceException(
                stubDown ? NOT_CONFIGURED + ": nothing is listening at " + properties.getBaseUrl()
                    : "Could not reach the AI Gateway: " + e.getMessage(), !stubDown, e);
        }
    }

    private static boolean causedByRefusedConnection(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConnectException) {
                return true;
            }
        }
        return false;
    }

    private void addCredentials(HttpHeaders headers) {
        if (!properties.isAuthenticationEnabled()) {
            return;
        }
        headers.setBearerAuth(tokenProvider.getToken());
        headers.set(SUBSCRIPTION_KEY_HEADER, properties.getSubscriptionKey());
    }

    // The bearer token and subscription key go with every call, so only the configured gateway may be followed.
    private void requireGatewayLocation(String location) {
        URI gateway = URI.create(properties.getBaseUrl());
        URI target = URI.create(location);
        boolean sameOrigin = gateway.getScheme().equalsIgnoreCase(target.getScheme())
            && gateway.getHost().equalsIgnoreCase(target.getHost())
            && effectivePort(gateway) == effectivePort(target);
        if (!sameOrigin) {
            throw new DocumentIntelligenceException(
                "Refusing to follow an Operation-Location outside the configured gateway", false);
        }
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() != -1) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private DocumentIntelligenceException failure(String action, GatewayResponse response) {
        int status = response.status().value();
        boolean retryable = status == 408 || status == 429 || status >= 500;
        String code = errorCode(response.body());
        return new DocumentIntelligenceException(
            "%s failed with HTTP %d%s".formatted(action, status, code == null ? "" : " (" + code + ")"), retryable);
    }

    private String errorCode(String body) {
        try {
            AnalyzeOperation envelope = objectMapper.readValue(body, AnalyzeOperation.class);
            return envelope.error() == null ? null : envelope.error().code();
        } catch (JsonProcessingException | RuntimeException e) {
            return null;
        }
    }

    private AnalyzeOperation parse(String body) {
        try {
            return objectMapper.readValue(body, AnalyzeOperation.class);
        } catch (JsonProcessingException e) {
            throw new DocumentIntelligenceException("The analysis result could not be read", false, e);
        }
    }

    private static String describe(AnalyzeOperation.ErrorDetail error) {
        if (error == null) {
            return "Document Intelligence could not analyse the document";
        }
        return error.code() == null ? error.message() : error.code() + ": " + error.message();
    }

    private record GatewayResponse(HttpStatusCode status, HttpHeaders headers, String body) {
    }
}
