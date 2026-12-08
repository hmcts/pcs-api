package uk.gov.hmcts.reform.pcs.ccd.retention;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import uk.gov.hmcts.ccd.sdk.retention.RetainAndDisposeProperties;

import static org.assertj.core.api.Assertions.assertThat;

class RetainAndDisposeConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withInitializer(new ConfigDataApplicationContextInitializer())
        .withUserConfiguration(PropertiesConfiguration.class);

    @Test
    void configuresDraftStateCandidatePercentageOverrides() {
        runner.run(context -> {
            RetainAndDisposeProperties properties = context.getBean(RetainAndDisposeProperties.class);

            assertThat(properties.getMaximumCandidatePercentage()).isEqualTo(5);
            assertThat(properties.getMaximumCandidatePercentageByState())
                .containsEntry("AWAITING_SUBMISSION_TO_HMCTS", 50)
                .containsEntry("PENDING_CASE_ISSUED", 50);
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(RetainAndDisposeProperties.class)
    static class PropertiesConfiguration {
    }
}
