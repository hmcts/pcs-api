package uk.gov.hmcts.reform.pcs.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import uk.gov.hmcts.reform.pcs.config.AccessCodeRateLimitProperties;

import java.time.Clock;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class AccessCodeAttemptLimiterTest {

    @Test
    void shouldRunTheAttemptWithoutCountingWhenSwitchedOff() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        AccessCodeRateLimitProperties properties = new AccessCodeRateLimitProperties();
        properties.setEnabled(false);
        AccessCodeAttemptLimiter underTest =
            new AccessCodeAttemptLimiter(jdbcTemplate, properties, Clock.systemUTC());

        AtomicInteger ran = new AtomicInteger();
        underTest.attempt("user-id", ran::incrementAndGet);

        assertThat(ran).hasValue(1);
        verifyNoInteractions(jdbcTemplate);
    }
}
