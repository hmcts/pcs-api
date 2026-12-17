package uk.gov.hmcts.reform.pcs.paperscan.client;

import com.azure.core.credential.AccessToken;
import com.azure.core.credential.TokenCredential;
import com.azure.core.credential.TokenRequestContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GatewayTokenProviderTest {

    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");

    private TokenCredential credential;
    private GatewayTokenProvider underTest;

    @BeforeEach
    void setUp() {
        credential = mock(TokenCredential.class);
        DocumentIntelligenceProperties properties = new DocumentIntelligenceProperties();
        properties.setTokenAudience("b3bfa0f5-faa5-4d10-bba0-e284144aea89");
        underTest = new GatewayTokenProvider(properties, () -> credential, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void shouldRequestATokenForTheGatewayAppDefaultScope() {
        // Given
        when(credential.getTokenSync(any())).thenReturn(token("token-1", NOW.plusSeconds(3600)));

        // When
        String token = underTest.getToken();

        // Then
        assertThat(token).isEqualTo("token-1");
        ArgumentCaptor<TokenRequestContext> context = ArgumentCaptor.forClass(TokenRequestContext.class);
        verify(credential).getTokenSync(context.capture());
        assertThat(context.getValue().getScopes())
            .containsExactly("api://b3bfa0f5-faa5-4d10-bba0-e284144aea89/.default");
    }

    @Test
    void shouldReuseATokenThatIsNotNearExpiry() {
        // Given
        when(credential.getTokenSync(any())).thenReturn(token("token-1", NOW.plusSeconds(3600)));

        // When
        underTest.getToken();
        underTest.getToken();

        // Then
        verify(credential, times(1)).getTokenSync(any());
    }

    @Test
    void shouldGetANewTokenOnceTheCurrentOneIsAboutToExpire() {
        // Given
        when(credential.getTokenSync(any()))
            .thenReturn(token("token-1", NOW.plusSeconds(120)))
            .thenReturn(token("token-2", NOW.plusSeconds(3600)));

        // When
        underTest.getToken();
        String second = underTest.getToken();

        // Then
        assertThat(second).isEqualTo("token-2");
    }

    private static AccessToken token(String value, Instant expiresAt) {
        return new AccessToken(value, OffsetDateTime.ofInstant(expiresAt, ZoneOffset.UTC));
    }
}
