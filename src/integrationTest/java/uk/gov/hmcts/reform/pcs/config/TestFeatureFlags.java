package uk.gov.hmcts.reform.pcs.config;

import com.launchdarkly.sdk.server.Components;
import com.launchdarkly.sdk.server.LDClient;
import com.launchdarkly.sdk.server.LDConfig;
import com.launchdarkly.sdk.server.integrations.TestData;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

/**
 * Serves feature flags from a {@link TestData} source that a test can change, starting with the flags
 * that the integration tests need on. A test that changes a flag puts it back afterwards.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestFeatureFlags {

    @Bean
    TestData testFlagData() {
        TestData data = TestData.dataSource();
        data.update(data.flag(FeatureFlag.MAKE_ORDER.key()).variationForAll(true));
        data.update(data.flag(FeatureFlag.CASE_MANAGEMENT_R2.key()).variationForAll(true));
        return data;
    }

    @Bean(destroyMethod = "close")
    @Primary
    LDClient testFlagClient(TestData data) {
        return new LDClient("test", new LDConfig.Builder()
            .dataSource(data)
            .events(Components.noEvents())
            .build());
    }
}
