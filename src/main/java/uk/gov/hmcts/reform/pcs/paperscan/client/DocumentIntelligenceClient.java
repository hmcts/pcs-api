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
 * Calls the PCS Azure Document Intelligence resource. Analysis is asynchronous: {@link #startAnalysis} returns
 * the resource URL from the {@code Operation-Location} header and {@link #getResult} reads it once.
 */
@Slf4j
@Component
public class DocumentIntelligenceClient {

    static final String OPERATION_LOCATION_HEADER = "Operation-Location";
    static final String CONTENT_FILTERED = "content_filtered";
    static final String NOT_CONFIGURED = "Document Intelligence is not configured in this environment";

    private final DocumentIntelligenceProperties properties;
    private final DocumentIntelligenceTokenProvider tokenProvider;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public DocumentIntelligenceClient(DocumentIntelligenceProperties properties,
                                      DocumentIntelligenceTokenProvider tokenProvider,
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
     * Fails at once, without retries, where there is no Document Intelligence to call: with authentication on the
     * client needs the resource endpoint, and with it off it can only talk to the local stub.
     */
    public void requireConfigured() {
        boolean usable = StringUtils.isNotBlank(properties.getEndpoint())
            && (properties.isAuthenticationEnabled()
                || DocumentIntelligenceProperties.LOCAL_ENVIRONMENT.equals(properties.getEnvironment()));
        if (!usable) {
            throw new DocumentIntelligenceException(NOT_CONFIGURED, false);
        }
    }

    /**
     * Starts the analysis of a document and returns the resource URL to poll for the result.
     */
    public String startAnalysis(byte[] document) {
        requireConfigured();
        URI uri = UriComponentsBuilder.fromUriString(StringUtils.removeEnd(properties.getEndpoint(), "/"))
            .path("/documentintelligence/documentModels/{modelId}:analyze")
            .queryParam("api-version", properties.getApiVersion())
            .queryParamIfPresent("features", Optional.ofNullable(properties.getFeatures())
                .filter(features -> !features.isBlank()))
            .buildAndExpand(properties.getModelId())
            .encode()
            .toUri();

        Map<String, String> body = Map.of("base64Source", Base64.getEncoder().encodeToString(document));

        ServiceResponse response = call(restClient.post()
                                            .uri(uri)
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .body(body));

        if (response.status().value() != 202) {
            throw failure("Starting the analysis", response);
        }

        String operationLocation = response.headers().getFirst(OPERATION_LOCATION_HEADER);
        if (operationLocation == null || operationLocation.isBlank()) {
            throw new DocumentIntelligenceException("Document Intelligence accepted the document but sent no "
                                                        + OPERATION_LOCATION_HEADER, true);
        }
        requireResourceLocation(operationLocation);
        return operationLocation;
    }

    public AnalysisOutcome getResult(String operationLocation) {
        requireResourceLocation(operationLocation);

        ServiceResponse response = call(restClient.get().uri(URI.create(operationLocation)));

        if (response.status().value() == 400 && CONTENT_FILTERED.equals(errorCode(response.body()))) {
            return AnalysisOutcome.failed("The content safety filter blocked the document");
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

    private ServiceResponse call(RestClient.RequestHeadersSpec<?> request) {
        RestClient.RequestHeadersSpec<?> authenticated = request;
        if (properties.isAuthenticationEnabled()) {
            String token = acquireToken();
            authenticated = request.headers(headers -> headers.setBearerAuth(token));
        }
        try {
            return authenticated.exchange((req, res) -> new ServiceResponse(
                res.getStatusCode(), res.getHeaders(), new String(res.getBody().readAllBytes(),
                                                                   StandardCharsets.UTF_8)));
        } catch (Exception e) {
            boolean stubDown = !properties.isAuthenticationEnabled() && causedByRefusedConnection(e);
            throw new DocumentIntelligenceException(
                stubDown ? NOT_CONFIGURED + ": nothing is listening at " + properties.getEndpoint()
                    : "Could not reach Document Intelligence: " + e.getMessage(), !stubDown, e);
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

    private String acquireToken() {
        try {
            return tokenProvider.getToken();
        } catch (RuntimeException e) {
            throw new DocumentIntelligenceException("Could not authenticate to Document Intelligence: "
                                                        + e.getMessage(), false, e);
        }
    }

    // The bearer token goes with every call, so only the configured Document Intelligence host may be followed.
    private void requireResourceLocation(String location) {
        URI resource = URI.create(properties.getEndpoint());
        URI target = URI.create(location);
        boolean sameOrigin = resource.getScheme().equalsIgnoreCase(target.getScheme())
            && resource.getHost().equalsIgnoreCase(target.getHost())
            && effectivePort(resource) == effectivePort(target);
        if (!sameOrigin) {
            throw new DocumentIntelligenceException(
                "Refusing to follow an Operation-Location outside the configured Document Intelligence host", false);
        }
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() != -1) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private DocumentIntelligenceException failure(String action, ServiceResponse response) {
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

    private record ServiceResponse(HttpStatusCode status, HttpHeaders headers, String body) {
    }
}
