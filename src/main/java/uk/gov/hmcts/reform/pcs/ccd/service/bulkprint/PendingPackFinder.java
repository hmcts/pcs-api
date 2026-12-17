package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import com.github.kagkarlsson.scheduler.task.schedule.Schedule;
import com.github.kagkarlsson.scheduler.task.schedule.Schedules;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimActivityLogEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.task.BulkPrintScheduledTask.BULK_PRINT_TASK_NAME;

/**
 * The packs the next bulk print sweep will post on a case, found the way the sweep finds them: the case must be one
 * of the sweep's candidate cases, and each pack type's selector then picks its recipients and documents. A pack
 * without an address it can be posted to is left out, as the sweep fails it rather than posting it. A pack drops out
 * once the sweep has sent it, as the selectors never pick a sent document again.
 */
@Slf4j
@Service
public class PendingPackFinder {

    private final SentPackDocuments sentPackDocuments;
    private final PackRecipientResolver packRecipientResolver;
    private final JdbcTemplate jdbcTemplate;
    private final Clock utcClock;
    private final Schedule schedule;
    private final Integer lookbackHours;

    public PendingPackFinder(SentPackDocuments sentPackDocuments,
                             PackRecipientResolver packRecipientResolver,
                             JdbcTemplate jdbcTemplate,
                             @Qualifier("utcClock") Clock utcClock,
                             @Value("${bulk-print.schedule}") String schedule,
                             @Value("${bulk-print.lookback-hours:#{null}}") Integer lookbackHours) {
        this.sentPackDocuments = sentPackDocuments;
        this.packRecipientResolver = packRecipientResolver;
        this.jdbcTemplate = jdbcTemplate;
        this.utcClock = utcClock;
        this.schedule = Schedules.parseSchedule(schedule);
        this.lookbackHours = lookbackHours;
    }

    /**
     * For a case loaded in the caller's transaction, with all its {@code claim_activity_log} rows: works from those,
     * so it adds no query beyond the one for issued orders and whatever of the case the selectors load.
     */
    public List<ResolvedRecipient> findPendingPacks(PcsCaseEntity pcsCase, List<ClaimActivityLogEntity> activityLog) {
        if (!sweepLooksAt(activityLog)) {
            return List.of();
        }
        Set<String> sent = sentPackDocuments.sentDocumentKeys(activityLog);
        // A pack type the selectors fail on here fails in the sweep too, which then posts none of it.
        return packRecipientResolver.allRecipients(pcsCase, () -> sent, (packType, e) ->
                log.warn("Could not work out the pending {}s for case {}", packType, pcsCase.getId(), e))
            .stream()
            .filter(recipient -> PostalAddresses.isPostable(recipient.address()))
            .toList();
    }

    /**
     * When the sweep next runs: the time db-scheduler has it down for, or, while it is running or has not been
     * scheduled yet, the next time its schedule gives.
     */
    public Instant nextPrintRun() {
        Instant now = Instant.now(utcClock);
        return jdbcTemplate.query("SELECT execution_time FROM scheduled_tasks WHERE task_name = ? AND NOT picked",
                (rs, row) -> rs.getTimestamp(1), BULK_PRINT_TASK_NAME).stream()
            .map(Timestamp::toInstant)
            .filter(executionTime -> executionTime.isAfter(now))
            .findFirst()
            .orElseGet(() -> schedule.getInitialExecutionTime(now));
    }

    // The same cases BulkPrintScheduledTask sweeps: those with generated documents, within its lookback if it has one.
    private boolean sweepLooksAt(List<ClaimActivityLogEntity> activityLog) {
        LocalDateTime cutoff = lookbackHours == null ? null : LocalDateTime.now(utcClock).minusHours(lookbackHours);
        return activityLog.stream()
            .filter(entry -> entry.getActivityType() == ClaimActivityType.DOCUMENTS_CREATED)
            .filter(entry -> entry.getStatus() == ClaimActivityStatus.SUCCESS)
            .anyMatch(entry -> cutoff == null
                || entry.getCreatedAt() != null && !entry.getCreatedAt().isBefore(cutoff));
    }
}
