package uk.gov.hmcts.reform.pcs.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.exception.InvalidAccessCodeException;
import uk.gov.hmcts.reform.pcs.exception.TooManyAccessCodeAttemptsException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

@PcsCcdEventTest
class AccessCodeAttemptLimiterIT extends AbstractPostgresContainerIT {

    private static final int MAX_FAILURES = 5;

    @Autowired
    private AccessCodeAttemptLimiter underTest;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String userId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM access_code_attempt");
        userId = UUID.randomUUID().toString();
    }

    @Test
    void shouldTurnAwayTheAttemptAfterFiveRejections() {
        rejectTimes(MAX_FAILURES);

        AtomicInteger ran = new AtomicInteger();
        Throwable thrown = catchThrowable(() -> underTest.attempt(userId, ran::incrementAndGet));

        assertThat(thrown).isInstanceOf(TooManyAccessCodeAttemptsException.class);
        assertThat(((TooManyAccessCodeAttemptsException) thrown).getRetryAfterSeconds())
            .isBetween(14 * 60L, 15 * 60L);
        assertThat(ran).hasValue(0);
    }

    @Test
    void shouldNotCountSuccessfulLinks() {
        rejectTimes(MAX_FAILURES - 1);
        underTest.attempt(userId, () -> { });

        rejectTimes(1);

        assertThatThrownBy(() -> underTest.attempt(userId, () -> { }))
            .isInstanceOf(TooManyAccessCodeAttemptsException.class);
    }

    @Test
    void shouldNotCountServerErrors() {
        rejectTimes(MAX_FAILURES - 1);
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> underTest.attempt(userId, () -> {
                throw new IllegalArgumentException("pcs-api failed");
            })).isInstanceOf(IllegalArgumentException.class);
        }

        AtomicInteger ran = new AtomicInteger();
        underTest.attempt(userId, ran::incrementAndGet);

        assertThat(ran).hasValue(1);
    }

    @Test
    void shouldNotCountIllegalStateExceptions() {
        rejectTimes(MAX_FAILURES - 1);
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> underTest.attempt(userId, () -> {
                throw new IllegalStateException("lock timed out");
            })).isInstanceOf(IllegalStateException.class);
        }

        AtomicInteger ran = new AtomicInteger();
        underTest.attempt(userId, ran::incrementAndGet);

        assertThat(ran).hasValue(1);
    }

    @Test
    void shouldCountUnknownCaseReferences() {
        for (int i = 0; i < MAX_FAILURES; i++) {
            assertThatThrownBy(() -> underTest.attempt(userId, () -> {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Case not found");
            })).isInstanceOf(ResponseStatusException.class);
        }

        assertThatThrownBy(() -> underTest.attempt(userId, () -> { }))
            .isInstanceOf(TooManyAccessCodeAttemptsException.class);
    }

    @Test
    void shouldNotCountOtherResponseStatusErrors() {
        rejectTimes(MAX_FAILURES - 1);
        assertThatThrownBy(() -> underTest.attempt(userId, () -> {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "down");
        })).isInstanceOf(ResponseStatusException.class);

        AtomicInteger ran = new AtomicInteger();
        underTest.attempt(userId, ran::incrementAndGet);

        assertThat(ran).hasValue(1);
    }

    @Test
    void shouldCountARejectionWrappedInAnotherException() {
        for (int i = 0; i < MAX_FAILURES; i++) {
            assertThatThrownBy(() -> underTest.attempt(userId, () -> {
                throw new RuntimeException("event failed", new InvalidAccessCodeException("Invalid data"));
            })).isInstanceOf(RuntimeException.class);
        }

        assertThatThrownBy(() -> underTest.attempt(userId, () -> { }))
            .isInstanceOf(TooManyAccessCodeAttemptsException.class);
    }

    @Test
    void shouldLetTheUserTryAgainOnceTheWindowHasPassed() {
        rejectTimes(MAX_FAILURES);
        jdbcTemplate.update(
            "UPDATE access_code_attempt SET window_start = window_start - INTERVAL '16 minutes' WHERE idam_user_id = ?",
            userId
        );

        AtomicInteger ran = new AtomicInteger();
        underTest.attempt(userId, ran::incrementAndGet);

        assertThat(ran).hasValue(1);
        assertThat(attemptsFor(userId)).isZero();
    }

    @Test
    void shouldCountEachUserSeparately() {
        rejectTimes(MAX_FAILURES);

        AtomicInteger ran = new AtomicInteger();
        underTest.attempt(UUID.randomUUID().toString(), ran::incrementAndGet);

        assertThat(ran).hasValue(1);
    }

    @Test
    void shouldLetOnlyFiveOfABurstOfWrongCodesThrough() throws Exception {
        int burst = 20;
        ExecutorService executor = Executors.newFixedThreadPool(burst);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger checked = new AtomicInteger();
        List<Future<Throwable>> results = new ArrayList<>();
        try {
            for (int i = 0; i < burst; i++) {
                results.add(executor.submit(() -> {
                    start.await();
                    return catchThrowable(() -> underTest.attempt(userId, () -> {
                        checked.incrementAndGet();
                        throw new InvalidAccessCodeException("Invalid data");
                    }));
                }));
            }
            start.countDown();

            int limited = 0;
            for (Future<Throwable> result : results) {
                if (result.get(30, TimeUnit.SECONDS) instanceof TooManyAccessCodeAttemptsException) {
                    limited++;
                }
            }

            assertThat(checked).hasValue(MAX_FAILURES);
            assertThat(limited).isEqualTo(burst - MAX_FAILURES);
        } finally {
            executor.shutdownNow();
        }
    }

    private void rejectTimes(int times) {
        for (int i = 0; i < times; i++) {
            assertThatThrownBy(() -> underTest.attempt(userId, () -> {
                throw new InvalidAccessCodeException("Invalid data");
            })).isInstanceOf(InvalidAccessCodeException.class);
        }
    }

    private int attemptsFor(String idamUserId) {
        return jdbcTemplate.queryForObject(
            "SELECT attempts FROM access_code_attempt WHERE idam_user_id = ?", Integer.class, idamUserId);
    }
}
