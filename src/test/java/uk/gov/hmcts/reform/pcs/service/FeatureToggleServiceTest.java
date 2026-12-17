package uk.gov.hmcts.reform.pcs.service;

import com.launchdarkly.sdk.LDContext;
import com.launchdarkly.sdk.LDValue;
import com.launchdarkly.sdk.server.LDConfig;
import com.launchdarkly.sdk.server.Components;
import com.launchdarkly.sdk.server.integrations.TestData;
import com.launchdarkly.sdk.server.LDClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import uk.gov.hmcts.reform.pcs.idam.User;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FeatureToggleServiceTest {

    private static final String FLAG_KEY = "sdp-export-enabled";
    private static final String SERVICE_KEY = "pcs-api";
    private static final String SYSTEM_USER_ID = "system-user-id";
    private static final String IDAM_SYSTEM_USERNAME = "system.update@example.com";
    private static final SecurityContextService SECURITY =
        new SecurityContextService(SYSTEM_USER_ID, IDAM_SYSTEM_USERNAME);

    @Mock
    private LDClient ldClient;

    @Captor
    private ArgumentCaptor<LDContext> contextCaptor;

    @AfterEach
    void clearSignedInUser() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldEvaluatePerUserFlagForTheSignedInUser() throws Exception {
        TestData data = TestData.dataSource();
        data.update(data.flag(FeatureFlag.MAKE_ORDER.key()).variationForAll(false)
            .ifMatch("key", LDValue.of("selected-idam-id"), LDValue.of(SERVICE_KEY))
            .andMatch("environment", LDValue.of("prod")).thenReturn(true));
        try (LDClient client = new LDClient("test", new LDConfig.Builder()
            .dataSource(data).events(Components.noEvents()).build())) {
            var prod = new FeatureToggleService(client, SECURITY, "prod");

            signIn("SELECTED-IDAM-ID", "someone@example.com");
            assertThat(prod.isEnabled(FeatureFlag.MAKE_ORDER)).isTrue();
            assertThat(new FeatureToggleService(client, SECURITY, "aat").isEnabled(FeatureFlag.MAKE_ORDER)).isFalse();

            signIn("other-idam-id", "someone.else@example.com");
            assertThat(prod.isEnabled(FeatureFlag.MAKE_ORDER)).isFalse();
        }
    }

    @Test
    void shouldEvaluatePerUserFlagAsTheServiceWithoutASignedInUser() throws Exception {
        TestData data = TestData.dataSource();
        data.update(data.flag(FeatureFlag.MAKE_ORDER.key()).variationForAll(false)
            .ifMatch("key", LDValue.of(SERVICE_KEY)).thenReturn(true));
        try (LDClient client = new LDClient("test", new LDConfig.Builder()
            .dataSource(data).events(Components.noEvents()).build())) {
            var service = new FeatureToggleService(client, SECURITY, "prod");

            assertThat(service.isEnabled(FeatureFlag.MAKE_ORDER)).isTrue();

            signIn(SYSTEM_USER_ID, "system");
            assertThat(service.isEnabled(FeatureFlag.MAKE_ORDER)).isTrue();

            signIn("idam-system-user-id", IDAM_SYSTEM_USERNAME);
            assertThat(service.isEnabled(FeatureFlag.MAKE_ORDER)).isTrue();

            signIn("some-idam-id", "someone@example.com");
            assertThat(service.isEnabled(FeatureFlag.MAKE_ORDER)).isFalse();
        }
    }

    @Test
    void shouldGiveTheSignedInUsersRolesLikeTheFrontend() {
        FeatureToggleService underTest = new FeatureToggleService(ldClient, SECURITY, "aat");
        when(ldClient.boolVariation(eq(FeatureFlag.MAKE_ORDER.key()), contextCaptor.capture(),
            eq(FeatureFlag.MAKE_ORDER.defaultValue())))
            .thenReturn(true);
        signIn("some-idam-id", "someone@example.com", "caseworker", "caseworker-pcs");

        underTest.isEnabled(FeatureFlag.MAKE_ORDER);

        LDContext context = contextCaptor.getValue();
        assertThat(context.getKey()).isEqualTo("some-idam-id");
        assertThat(context.isAnonymous()).isFalse();
        assertThat(context.getValue("environment").stringValue()).isEqualTo("aat");
        assertThat(context.getValue("custom").get("roles").values())
            .extracting(LDValue::stringValue).containsExactly("caseworker", "caseworker-pcs");
    }

    @Test
    void shouldEvaluateOtherFlagsAsTheServiceEvenWithASignedInUser() {
        FeatureToggleService underTest = new FeatureToggleService(ldClient, SECURITY, "aat");
        when(ldClient.boolVariation(eq(FLAG_KEY), contextCaptor.capture(), eq(false))).thenReturn(true);
        signIn("some-idam-id", "someone@example.com");

        underTest.isEnabled(FeatureFlag.SDP_EXPORT);

        assertThat(contextCaptor.getValue().getKey()).isEqualTo(SERVICE_KEY);
    }

    @Test
    void shouldTargetUsersWithinTheirEnvironment() throws Exception {
        TestData data = TestData.dataSource();
        data.update(data.flag(FeatureFlag.CASE_BUNDLE_VIEW.key()).variationForAll(false)
            .ifMatch("key", LDValue.of("selected-idam-id"))
            .andMatch("environment", LDValue.of("prod")).thenReturn(true));
        try (LDClient client = new LDClient("test", new LDConfig.Builder()
            .dataSource(data).events(Components.noEvents()).build())) {
            var prod = new FeatureToggleService(client, SECURITY, "prod");
            assertThat(prod.isEnabledFor(FeatureFlag.CASE_BUNDLE_VIEW, "selected-idam-id")).isTrue();
            assertThat(prod.isEnabledFor(FeatureFlag.CASE_BUNDLE_VIEW, "other-idam-id")).isFalse();
            assertThat(new FeatureToggleService(client, SECURITY, "aat")
                .isEnabledFor(FeatureFlag.CASE_BUNDLE_VIEW, "selected-idam-id")).isFalse();
            assertThat(prod.isEnabled(FeatureFlag.CASE_BUNDLE_VIEW)).isFalse();
        }
    }

    @Test
    void shouldHideBundlesWhenFlagUnavailableOrIdentityMissing() throws Exception {
        try (LDClient client = new LDClient("test", new LDConfig.Builder().offline(true).build())) {
            var service = new FeatureToggleService(client, SECURITY, "prod");
            assertThat(service.isEnabledFor(FeatureFlag.CASE_BUNDLE_VIEW, "selected-idam-id")).isFalse();
            assertThat(service.isEnabledFor(FeatureFlag.CASE_BUNDLE_VIEW, null)).isFalse();
            assertThat(service.isEnabledFor(FeatureFlag.CASE_BUNDLE_VIEW, " ")).isFalse();
        }
    }

    @Test
    void shouldDisableRiskAssessmentWhenLaunchDarklyIsUnavailable() throws Exception {
        try (LDClient client = new LDClient("test", new LDConfig.Builder().offline(true).build())) {
            var service = new FeatureToggleService(client, SECURITY, "prod");
            assertThat(service.isEnabled(FeatureFlag.ASSESS_RISK_LEVEL)).isFalse();
        }
    }

    @Test
    void shouldToggleRiskAssessmentAtRuntime() throws Exception {
        TestData data = TestData.dataSource();
        data.update(data.flag(FeatureFlag.ASSESS_RISK_LEVEL.key()).variationForAll(false));
        try (LDClient client = new LDClient("test", new LDConfig.Builder()
            .dataSource(data).events(Components.noEvents()).build())) {
            var service = new FeatureToggleService(client, SECURITY, "preview");
            assertThat(service.isEnabled(FeatureFlag.ASSESS_RISK_LEVEL)).isFalse();

            data.update(data.flag(FeatureFlag.ASSESS_RISK_LEVEL.key()).variationForAll(true));
            assertThat(service.isEnabled(FeatureFlag.ASSESS_RISK_LEVEL)).isTrue();

            data.update(data.flag(FeatureFlag.ASSESS_RISK_LEVEL.key()).variationForAll(false));
            assertThat(service.isEnabled(FeatureFlag.ASSESS_RISK_LEVEL)).isFalse();
        }
    }

    @Test
    void shouldReturnVariationValueFromLdClient() {
        FeatureToggleService underTest = new FeatureToggleService(ldClient, SECURITY, "aat");
        when(ldClient.boolVariation(eq(FLAG_KEY), any(LDContext.class), eq(false))).thenReturn(true);

        assertThat(underTest.isEnabled(FeatureFlag.SDP_EXPORT)).isTrue();
    }

    @Test
    void shouldBuildContextWithServiceKeyAndEnvironment() {
        FeatureToggleService underTest = new FeatureToggleService(ldClient, SECURITY, "aat");
        when(ldClient.boolVariation(eq(FLAG_KEY), contextCaptor.capture(), eq(false))).thenReturn(true);

        underTest.isEnabled(FeatureFlag.SDP_EXPORT);

        LDContext context = contextCaptor.getValue();
        assertThat(context.getKind().toString()).isEqualTo("user");
        assertThat(context.getKey()).isEqualTo(SERVICE_KEY);
        assertThat(context.isAnonymous()).isTrue();
        assertThat(context.getValue("environment").stringValue()).isEqualTo("aat");
    }

    @Test
    void shouldReturnFalseWhenFlagOff() {
        FeatureToggleService underTest = new FeatureToggleService(ldClient, SECURITY, "aat");
        when(ldClient.boolVariation(eq(FLAG_KEY), any(LDContext.class), eq(false))).thenReturn(false);

        assertThat(underTest.isEnabled(FeatureFlag.SDP_EXPORT)).isFalse();
    }

    @Test
    void shouldPassFlagFailSafeDefaultToLdClient() {
        FeatureToggleService underTest = new FeatureToggleService(ldClient, SECURITY, "default");

        underTest.isEnabled(FeatureFlag.SDP_EXPORT);

        // the per-flag fail-safe default is what LaunchDarkly serves when it cannot evaluate
        verify(ldClient).boolVariation(eq(FLAG_KEY), any(LDContext.class), eq(FeatureFlag.SDP_EXPORT.defaultValue()));
    }

    private static void signIn(String uid, String sub, String... roles) {
        UserInfo details = UserInfo.builder().uid(uid).sub(sub).roles(List.of(roles)).build();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
            new User("token", details), null, Collections.emptyList()));
    }
}
