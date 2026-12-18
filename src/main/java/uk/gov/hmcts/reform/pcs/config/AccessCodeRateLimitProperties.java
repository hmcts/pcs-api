package uk.gov.hmcts.reform.pcs.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * How many rejected access code attempts a user gets before validate-access-code turns them away, and for how
 * long. The window starts at the user's first rejection. pcs-frontend uses the same settings and names.
 */
@Component
@ConfigurationProperties(prefix = "access-code.rate-limit")
@Data
public class AccessCodeRateLimitProperties {
    private boolean enabled = true;
    private int maxFailures = 5;
    private int windowMinutes = 15;
}
