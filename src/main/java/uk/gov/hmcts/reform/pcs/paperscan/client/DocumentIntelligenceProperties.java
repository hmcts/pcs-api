package uk.gov.hmcts.reform.pcs.paperscan.client;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Settings for the Azure Document Intelligence capability of the HMCTS AI Gateway. With
 * {@code authenticationEnabled} off the client sends no credentials, which is what the local WireMock stub expects.
 */
@Data
@Component
@ConfigurationProperties(prefix = "document-intelligence")
public class DocumentIntelligenceProperties {

    public static final String LOCAL_ENVIRONMENT = "local";

    private String baseUrl;
    private String apiVersion;
    private String modelId;
    private String features;
    private String environment;
    private boolean authenticationEnabled;
    private String subscriptionKey;
    private String tokenAudience;
    private Duration connectTimeout = Duration.ofSeconds(5);
    private Duration readTimeout = Duration.ofSeconds(30);
}
