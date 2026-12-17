package uk.gov.hmcts.reform.pcs.paperscan.client;

import com.azure.core.credential.AccessToken;
import com.azure.core.credential.TokenCredential;
import com.azure.core.credential.TokenRequestContext;
import com.azure.identity.DefaultAzureCredentialBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.function.Supplier;

/**
 * Entra token for the AI Gateway, acquired with {@link com.azure.identity.DefaultAzureCredential} so that it works
 * with a managed identity in AKS and with {@code az login} locally.
 */
@Component
public class GatewayTokenProvider {

    private static final Duration REFRESH_MARGIN = Duration.ofMinutes(5);

    private final DocumentIntelligenceProperties properties;
    private final Supplier<TokenCredential> credentialFactory;
    private final Clock clock;

    private TokenCredential credential;
    private AccessToken cachedToken;

    @Autowired
    public GatewayTokenProvider(DocumentIntelligenceProperties properties) {
        this(properties, () -> new DefaultAzureCredentialBuilder().build(), Clock.systemUTC());
    }

    GatewayTokenProvider(DocumentIntelligenceProperties properties, Supplier<TokenCredential> credentialFactory,
                         Clock clock) {
        this.properties = properties;
        this.credentialFactory = credentialFactory;
        this.clock = clock;
    }

    public synchronized String getToken() {
        if (cachedToken == null || cachedToken.getExpiresAt().minus(REFRESH_MARGIN).isBefore(now())) {
            if (credential == null) {
                credential = credentialFactory.get();
            }
            TokenRequestContext context = new TokenRequestContext()
                .addScopes("api://" + properties.getTokenAudience() + "/.default");
            cachedToken = credential.getTokenSync(context);
        }
        return cachedToken.getToken();
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
}
