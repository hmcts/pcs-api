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
 * Entra token for Azure Document Intelligence, acquired with {@link com.azure.identity.DefaultAzureCredential} so
 * that it works with a managed identity in AKS and with {@code az login} locally.
 */
@Component
public class DocumentIntelligenceTokenProvider {

    static final String SCOPE = "https://cognitiveservices.azure.com/.default";

    private static final Duration REFRESH_MARGIN = Duration.ofMinutes(5);

    private final Supplier<TokenCredential> credentialFactory;
    private final Clock clock;

    private TokenCredential credential;
    private AccessToken cachedToken;

    @Autowired
    public DocumentIntelligenceTokenProvider() {
        this(() -> new DefaultAzureCredentialBuilder().build(), Clock.systemUTC());
    }

    DocumentIntelligenceTokenProvider(Supplier<TokenCredential> credentialFactory, Clock clock) {
        this.credentialFactory = credentialFactory;
        this.clock = clock;
    }

    public synchronized String getToken() {
        if (cachedToken == null || cachedToken.getExpiresAt().minus(REFRESH_MARGIN).isBefore(now())) {
            if (credential == null) {
                credential = credentialFactory.get();
            }
            cachedToken = credential.getTokenSync(new TokenRequestContext().addScopes(SCOPE));
        }
        return cachedToken.getToken();
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
}
