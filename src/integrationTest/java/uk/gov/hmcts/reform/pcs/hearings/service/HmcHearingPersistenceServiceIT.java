package uk.gov.hmcts.reform.pcs.hearings.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutionResult;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingUpdate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Saves HMC hearings on real issued cases, through the real system event executor, so the hearing table's audit
 * trigger and the case event are exercised as in production.
 */
@PcsCcdEventTest
class HmcHearingPersistenceServiceIT extends AbstractPostgresContainerIT {

    private static final AtomicLong HEARING_IDS = new AtomicLong(2_000_100_000L);

    @Autowired
    private HmcHearingPersistenceService underTest;

    @Autowired
    private IssuedCases cases;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldSaveAListedHearingAsAnAuditedSystemEventOnItsCase() {
        long caseReference = cases.issue();
        String hearingId = nextHearingId();

        SystemEventExecutionResult result = underTest.save(
            notification(caseReference, hearingId, "LISTED"), reply(1, "FIXED", twoDays()), UUID.randomUUID());

        assertThat(result.outcome()).isEqualTo(SystemEventExecutionResult.Outcome.EXECUTED);
        assertThat(jdbc.queryForObject("SELECT event_id FROM ccd.case_event WHERE id = ?", String.class,
                                       result.eventId()))
            .isEqualTo(HmcHearingPersistenceService.EVENT_ID);
        assertThat(jdbc.queryForList(
            "SELECT table_name FROM ccd.audit_log WHERE case_event_id = ? AND operation = 'INSERT'",
            String.class, result.eventId()))
            .contains("hearing");

        assertThat(jdbc.queryForObject(
            "SELECT hmc_hearing_status FROM hearing WHERE hmc_hearing_id = ?", String.class, hearingId))
            .isEqualTo("LISTED");
        assertThat(jdbc.queryForList("""
                SELECT r.version_number, r.hearing_type_key, r.hearing_priority_key, c.hearing_channel_key
                FROM hearing h
                JOIN hearing_requirements r ON r.case_hearing_id = h.id
                JOIN hearing_channel_requirements c ON c.hearing_requirements_id = r.id
                WHERE h.hmc_hearing_id = ?
                ORDER BY c.hearing_channel_key
                """, hearingId))
            .containsExactly(
                Map.of("version_number", 1, "hearing_type_key", "AAA3-DIS", "hearing_priority_key", "Standard",
                       "hearing_channel_key", "INTER"),
                Map.of("version_number", 1, "hearing_type_key", "AAA3-DIS", "hearing_priority_key", "Standard",
                       "hearing_channel_key", "VID"));
        assertThat(listingStatus(hearingId)).isEqualTo("FIXED");
        assertThat(days(hearingId)).containsExactly(
            day(LocalDateTime.of(2026, 12, 1, 10, 0), 60, "231596"),
            day(LocalDateTime.of(2026, 12, 2, 10, 0), 120, "231596"));
    }

    @Test
    void shouldSkipARetriedNotification() {
        long caseReference = cases.issue();
        String hearingId = nextHearingId();
        UUID idempotencyKey = UUID.randomUUID();
        SystemEventExecutionResult first = underTest.save(
            notification(caseReference, hearingId, "LISTED"), reply(1, "FIXED", twoDays()), idempotencyKey);

        SystemEventExecutionResult retry = underTest.save(
            notification(caseReference, hearingId, "LISTED"), reply(1, "FIXED", twoDays()), idempotencyKey);

        assertThat(retry.outcome()).isEqualTo(SystemEventExecutionResult.Outcome.REPLAYED);
        assertThat(retry.eventId()).isEqualTo(first.eventId());
        assertThat(days(hearingId)).hasSize(2);
    }

    @Test
    void shouldKeepEachRequestVersionAndReplaceTheDaysWhenTheHearingIsRelisted() {
        long caseReference = cases.issue();
        String hearingId = nextHearingId();
        underTest.save(notification(caseReference, hearingId, "LISTED"), reply(1, "PROV", twoDays()),
                       UUID.randomUUID());

        String relisted = """
            [{"hearingStartDateTime": "2026-12-08T14:00:00", "hearingEndDateTime": "2026-12-08T15:30:00",
              "hearingVenueId": "827534"}]
            """;
        underTest.save(notification(caseReference, hearingId, "UPDATE_SUBMITTED"), reply(2, "FIXED", relisted),
                       UUID.randomUUID());

        assertThat(jdbc.queryForList("""
                SELECT r.version_number FROM hearing h JOIN hearing_requirements r ON r.case_hearing_id = h.id
                WHERE h.hmc_hearing_id = ? ORDER BY r.version_number
                """, Integer.class, hearingId))
            .containsExactly(1, 2);
        assertThat(jdbc.queryForObject(
            "SELECT hmc_hearing_status FROM hearing WHERE hmc_hearing_id = ?", String.class, hearingId))
            .isEqualTo("UPDATE_SUBMITTED");
        assertThat(listingStatus(hearingId)).isEqualTo("FIXED");
        assertThat(days(hearingId)).containsExactly(day(LocalDateTime.of(2026, 12, 8, 14, 0), 90, "827534"));
    }

    @Test
    void shouldSaveAHearingThatIsNotListedYetWithoutAPlannedHearing() {
        long caseReference = cases.issue();
        String hearingId = nextHearingId();

        underTest.save(notification(caseReference, hearingId, "AWAITING_LISTING"), reply(1, null, null),
                       UUID.randomUUID());

        assertThat(jdbc.queryForObject(
            "SELECT hmc_hearing_status FROM hearing WHERE hmc_hearing_id = ?", String.class, hearingId))
            .isEqualTo("AWAITING_LISTING");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM planned_hearing p JOIN hearing h ON h.id = p.case_hearing_id
                WHERE h.hmc_hearing_id = ?
                """, Integer.class, hearingId))
            .isZero();
    }

    @Test
    void shouldRejectAHearingThatBelongsToAnotherCase() {
        long caseReference = cases.issue();
        long otherCaseReference = cases.issue();
        String hearingId = nextHearingId();
        underTest.save(notification(caseReference, hearingId, "LISTED"), reply(1, "FIXED", twoDays()),
                       UUID.randomUUID());

        assertThatThrownBy(() -> underTest.save(notification(otherCaseReference, hearingId, "LISTED"),
                                                reply(1, "FIXED", twoDays()), UUID.randomUUID()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("belongs to case " + caseReference);
    }

    private String listingStatus(String hearingId) {
        return jdbc.queryForObject("""
            SELECT p.listing_status_key FROM planned_hearing p JOIN hearing h ON h.id = p.case_hearing_id
            WHERE h.hmc_hearing_id = ?
            """, String.class, hearingId);
    }

    private List<Map<String, Object>> days(String hearingId) {
        return jdbc.queryForList("""
            SELECT s.planned_start_datetime, s.planned_duration_minutes, s.planned_hearing_venue_key
            FROM planned_hearing_schedule s
            JOIN planned_hearing p ON p.id = s.planned_hearing_id
            JOIN hearing h ON h.id = p.case_hearing_id
            WHERE h.hmc_hearing_id = ?
            ORDER BY s.planned_start_datetime
            """, hearingId);
    }

    private static Map<String, Object> day(LocalDateTime start, int minutes, String venue) {
        return Map.of("planned_start_datetime", Timestamp.valueOf(start),
                      "planned_duration_minutes", minutes,
                      "planned_hearing_venue_key", venue);
    }

    private static String nextHearingId() {
        return String.valueOf(HEARING_IDS.incrementAndGet());
    }

    private static HmcHearingResponse notification(long caseReference, String hearingId, String hmcStatus) {
        HmcHearingUpdate update = new HmcHearingUpdate();
        update.setHmcStatus(hmcStatus);
        HmcHearingResponse notification = new HmcHearingResponse();
        notification.setCaseRef(String.valueOf(caseReference));
        notification.setHearingID(hearingId);
        notification.setHearingUpdate(update);
        return notification;
    }

    private static String twoDays() {
        return """
            [{"hearingStartDateTime": "2026-12-01T10:00:00", "hearingEndDateTime": "2026-12-01T11:00:00",
              "hearingVenueId": "231596"},
             {"hearingStartDateTime": "2026-12-02T10:00:00", "hearingEndDateTime": "2026-12-02T12:00:00",
              "hearingVenueId": "231596"}]
            """;
    }

    /** HMC's GET /hearing/{id} reply; with no listing status the hearing has not been listed yet. */
    private GetHearingResponse reply(int version, String listingStatus, String days) {
        String hearingResponse = listingStatus == null ? "" : """
            , "hearingResponse": {"listingStatus": "%s", "hearingDaySchedule": %s}
            """.formatted(listingStatus, days);
        String json = """
            {
              "requestDetails": {"versionNumber": %d},
              "hearingDetails": {
                "hearingType": "AAA3-DIS",
                "hearingPriorityType": "Standard",
                "hearingChannels": ["INTER", "VID"]
              }
              %s
            }
            """.formatted(version, hearingResponse);
        try {
            return objectMapper.readValue(json, GetHearingResponse.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
