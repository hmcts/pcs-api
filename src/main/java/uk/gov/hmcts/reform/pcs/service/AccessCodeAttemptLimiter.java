package uk.gov.hmcts.reform.pcs.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import uk.gov.hmcts.reform.pcs.config.AccessCodeRateLimitProperties;
import uk.gov.hmcts.reform.pcs.exception.AccessCodeAlreadyUsedException;
import uk.gov.hmcts.reform.pcs.exception.InvalidAccessCodeException;
import uk.gov.hmcts.reform.pcs.exception.InvalidPartyForAccessCodeException;
import uk.gov.hmcts.reform.pcs.exception.TooManyAccessCodeAttemptsException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Limits how many rejected access codes a user can submit, so validate-access-code can't be used to guess
 * codes. The count is kept in Postgres, so every pcs-api instance shares it.
 *
 * <p>Each attempt takes a slot before it runs, in one statement, so a burst of requests can't all get past
 * the check before the first rejection is counted. A rejection keeps its slot. A successful link, or pcs-api
 * failing, gives it back. Once a user has {@code maxFailures} rejections, further attempts are turned away
 * until the window, which starts at their first rejection, has passed.
 */
@Slf4j
@Service
public class AccessCodeAttemptLimiter {

    private static final String TAKE_SLOT = """
        INSERT INTO public.access_code_attempt AS a (idam_user_id, window_start, attempts)
        VALUES (?, ?, 1)
        ON CONFLICT (idam_user_id) DO UPDATE
        SET attempts = CASE WHEN a.window_start <= ? THEN 1 ELSE a.attempts + 1 END,
            window_start = CASE WHEN a.window_start <= ? THEN EXCLUDED.window_start ELSE a.window_start END
        RETURNING attempts, window_start
        """;

    private static final String GIVE_BACK_SLOT = """
        UPDATE public.access_code_attempt
        SET attempts = attempts - 1
        WHERE idam_user_id = ? AND window_start = ? AND attempts > 0
        """;

    // What the API answers 400, 404 or 409 to: a wrong code, an unknown party, or a used code. An unknown
    // case is rejected by the CCD SDK before the link runs, as a ResponseStatusException with 404: see
    // isUnknownCase. IllegalStateException is not listed: on this path it only comes from server-side
    // failures, which must not use up a citizen's attempts.
    private static final List<Class<? extends RuntimeException>> REJECTIONS = List.of(
        InvalidAccessCodeException.class,
        InvalidPartyForAccessCodeException.class,
        AccessCodeAlreadyUsedException.class
    );

    private final JdbcTemplate jdbcTemplate;
    private final AccessCodeRateLimitProperties properties;
    private final Clock utcClock;

    public AccessCodeAttemptLimiter(JdbcTemplate jdbcTemplate,
                                    AccessCodeRateLimitProperties properties,
                                    @Qualifier("utcClock") Clock utcClock) {
        this.jdbcTemplate = jdbcTemplate;
        this.properties = properties;
        this.utcClock = utcClock;
    }

    /**
     * Runs the link attempt if the user has rejections to spare, and counts it if it is rejected.
     *
     * @throws TooManyAccessCodeAttemptsException if the user has run out of attempts for now
     */
    public void attempt(String idamUserId, Runnable linkAttempt) {
        if (!properties.isEnabled()) {
            linkAttempt.run();
            return;
        }

        Instant now = utcClock.instant().truncatedTo(ChronoUnit.MICROS);
        Duration window = Duration.ofMinutes(properties.getWindowMinutes());
        Slot slot = takeSlot(idamUserId, now, window);

        boolean rejected = false;
        try {
            if (slot.attempts() > properties.getMaxFailures()) {
                long retryAfterSeconds = secondsUntil(now, slot.windowStart().plus(window));
                log.warn("Access code attempts limited - idamUserId: {}, retryAfterSeconds: {}",
                         idamUserId, retryAfterSeconds);
                throw new TooManyAccessCodeAttemptsException(retryAfterSeconds);
            }
            linkAttempt.run();
        } catch (RuntimeException e) {
            rejected = isRejection(e);
            throw e;
        } finally {
            if (!rejected) {
                giveBackSlot(idamUserId, slot.windowStart());
            }
        }
    }

    private Slot takeSlot(String idamUserId, Instant now, Duration window) {
        OffsetDateTime start = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        OffsetDateTime expiredBy = start.minus(window);
        return jdbcTemplate.queryForObject(
            TAKE_SLOT,
            (rs, rowNum) -> new Slot(
                rs.getInt("attempts"),
                rs.getObject("window_start", OffsetDateTime.class).toInstant()
            ),
            idamUserId, start, expiredBy, expiredBy
        );
    }

    private void giveBackSlot(String idamUserId, Instant windowStart) {
        jdbcTemplate.update(GIVE_BACK_SLOT, idamUserId, OffsetDateTime.ofInstant(windowStart, ZoneOffset.UTC));
    }

    private static boolean isRejection(Throwable ex) {
        Throwable cause = ex;
        int depth = 0;
        while (cause != null && depth++ < 10) {
            Throwable current = cause;
            if (isUnknownCase(current) || REJECTIONS.stream().anyMatch(type -> type.isInstance(current))) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private static boolean isUnknownCase(Throwable ex) {
        return ex instanceof ResponseStatusException responseStatus
            && responseStatus.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND);
    }

    private static long secondsUntil(Instant now, Instant end) {
        long millis = Duration.between(now, end).toMillis();
        return Math.max(1, (millis + 999) / 1000);
    }

    private record Slot(int attempts, Instant windowStart) {
    }
}
