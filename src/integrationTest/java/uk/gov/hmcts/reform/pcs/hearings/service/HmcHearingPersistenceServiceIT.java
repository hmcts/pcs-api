package uk.gov.hmcts.reform.pcs.hearings.service;

import com.launchdarkly.sdk.server.integrations.TestData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDaySchedule;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingDetails;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingListingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingWindow;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HmcHearingUpdate;
import uk.gov.hmcts.reform.pcs.hearings.model.RequestDetails;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;
import static uk.gov.hmcts.reform.pcs.ccd.task.HmcHearingNoticeTaskComponent.HMC_HEARING_NOTICE_TASK_DESCRIPTOR;

/**
 * Saves HMC's reply through the real system event into the real hearing tables, and checks a repeat adds nothing.
 * It checks the rows saved, not what save() returns, and that the notice task is scheduled in the same transaction.
 */
@PcsCcdEventTest
class HmcHearingPersistenceServiceIT extends AbstractPostgresContainerIT {

    private static final String NOTICE_TASK_NAME = HMC_HEARING_NOTICE_TASK_DESCRIPTOR.getTaskName();

    @Autowired
    private HmcHearingPersistenceService underTest;
    @Autowired
    private IssuedCases cases;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TestData flags;
    @MockitoSpyBean
    private HmcHearingNoticeScheduler hmcHearingNoticeScheduler;

    @AfterEach
    void tearDown() {
        setHmcIntegration(false);
    }

    @Test
    void shouldSaveAListedHearingAndLoadItBack() {
        long reference = cases.issue();
        String hearingId = hearingId(reference);

        underTest.save(notification(reference, hearingId), reply("Court 1"), UUID.randomUUID());

        assertThat(jdbc.queryForMap("""
            select c.case_reference, h.hmc_hearing_status from hearing h join pcs_case c on c.id = h.case_id
            where h.hmc_hearing_id = ?""", hearingId))
            .containsEntry("case_reference", reference)
            .containsEntry("hmc_hearing_status", "LISTED");
        assertThat(jdbc.queryForMap("""
            select r.hmc_hearing_request_version, r.hearing_type_key, r.hearing_priority_key, r.duration_minutes
            from hearing_requirements r join hearing h on h.id = r.case_hearing_id where h.hmc_hearing_id = ?""",
            hearingId))
            .containsEntry("hmc_hearing_request_version", 1)
            .containsEntry("hearing_type_key", "AAA3-FPH")
            .containsEntry("hearing_priority_key", "Standard")
            .containsEntry("duration_minutes", 60);
        assertThat(plannedDays(hearingId)).singleElement().satisfies(day -> assertThat(day)
            .containsEntry("pcs_planned_hearing_version", 1)
            .containsEntry("listing_status_key", "FIXED")
            .containsEntry("planned_start_datetime", Timestamp.valueOf(LocalDateTime.of(2027, 1, 11, 10, 0)))
            .containsEntry("planned_end_datetime", Timestamp.valueOf(LocalDateTime.of(2027, 1, 11, 11, 0)))
            .containsEntry("planned_duration_minutes", 60)
            .containsEntry("planned_hearing_venue_key", "231596")
            .containsEntry("planned_hearing_room_key", "Court 1"));
    }

    @Test
    void shouldSkipARedeliveredMessage() {
        long reference = cases.issue();
        String hearingId = hearingId(reference);
        UUID idempotencyKey = UUID.randomUUID();

        underTest.save(notification(reference, hearingId), reply("Court 1"), idempotencyKey);
        underTest.save(notification(reference, hearingId), reply("Court 1"), idempotencyKey);

        assertRowCounts(hearingId, 1);
    }

    @Test
    void shouldAddNothingForANewMessageWithTheSameHearing() {
        long reference = cases.issue();
        String hearingId = hearingId(reference);

        underTest.save(notification(reference, hearingId), reply("Court 1"), UUID.randomUUID());
        underTest.save(notification(reference, hearingId), reply("Court 1"), UUID.randomUUID());

        assertRowCounts(hearingId, 1);
    }

    @Test
    void shouldAddAVersionForAChangedListingAndKeepTheEarlierOne() {
        long reference = cases.issue();
        String hearingId = hearingId(reference);

        underTest.save(notification(reference, hearingId), reply("Court 1"), UUID.randomUUID());
        underTest.save(notification(reference, hearingId), reply("Court 2"), UUID.randomUUID());

        assertThat(plannedDays(hearingId))
            .extracting(day -> day.get("pcs_planned_hearing_version") + " " + day.get("planned_hearing_room_key"))
            .containsExactly("1 Court 1", "2 Court 2");
        assertThat(count("hearing_requirements r join hearing h on h.id = r.case_hearing_id", hearingId)).isEqualTo(1);
    }

    @Test
    void shouldScheduleTheNoticeWithEachNewPlannedVersion() {
        setHmcIntegration(true);
        long reference = cases.issue();
        String hearingId = hearingId(reference);

        underTest.save(notification(reference, hearingId), reply("Court 1"), UUID.randomUUID());
        underTest.save(notification(reference, hearingId), reply("Court 1"), UUID.randomUUID());
        underTest.save(notification(reference, hearingId), reply("Court 2"), UUID.randomUUID());

        assertThat(noticeTasks(hearingId)).containsExactly(hearingId + "-p1", hearingId + "-p2");
    }

    // The datasource is transaction-aware, so the task is written in the save's event and rolls back with it.
    @Test
    void shouldRollBackTheNoticeWithAFailedSaveAndScheduleItOnTheRetry() {
        setHmcIntegration(true);
        long reference = cases.issue();
        String hearingId = hearingId(reference);
        UUID idempotencyKey = UUID.randomUUID();
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("Failed after scheduling");
        }).when(hmcHearingNoticeScheduler).schedule(any());

        assertThatThrownBy(() -> underTest.save(notification(reference, hearingId), reply("Court 1"),
                                                idempotencyKey))
            .hasMessageContaining("Failed after scheduling");

        assertThat(noticeTasks(hearingId)).isEmpty();
        assertThat(count("hearing h", hearingId)).isZero();

        reset(hmcHearingNoticeScheduler);
        underTest.save(notification(reference, hearingId), reply("Court 1"), idempotencyKey);

        assertThat(noticeTasks(hearingId)).containsExactly(hearingId + "-p1");
        assertRowCounts(hearingId, 1);
    }

    private List<String> noticeTasks(String hearingId) {
        return jdbc.queryForList("""
            select task_instance from scheduled_tasks where task_name = ? and task_instance like ?
            order by task_instance""", String.class, NOTICE_TASK_NAME, hearingId + "-p%");
    }

    private void setHmcIntegration(boolean on) {
        flags.update(flags.flag(FeatureFlag.HMC_INTEGRATION.key()).variationForAll(on));
    }

    private void assertRowCounts(String hearingId, int expected) {
        assertThat(count("hearing h", hearingId)).isEqualTo(expected);
        assertThat(count("hearing_requirements r join hearing h on h.id = r.case_hearing_id", hearingId))
            .isEqualTo(expected);
        assertThat(count("planned_hearing p join hearing h on h.id = p.case_hearing_id", hearingId))
            .isEqualTo(expected);
        assertThat(plannedDays(hearingId)).hasSize(expected);
    }

    private int count(String from, String hearingId) {
        return jdbc.queryForObject("select count(*) from " + from + " where h.hmc_hearing_id = ?", Integer.class,
                                   hearingId);
    }

    private List<Map<String, Object>> plannedDays(String hearingId) {
        return jdbc.queryForList("""
            select p.pcs_planned_hearing_version, p.listing_status_key, s.planned_start_datetime,
                   s.planned_end_datetime, s.planned_duration_minutes, s.planned_hearing_venue_key,
                   s.planned_hearing_room_key
            from planned_hearing p
            join hearing h on h.id = p.case_hearing_id
            join planned_hearing_schedule s on s.planned_hearing_id = p.id
            where h.hmc_hearing_id = ?
            order by p.pcs_planned_hearing_version""", hearingId);
    }

    // Tests share the database, so each uses a hearing ID of its own.
    private static String hearingId(long reference) {
        return String.valueOf(reference % 10_000_000_000L);
    }

    private static HmcHearingResponse notification(long reference, String hearingId) {
        HmcHearingUpdate update = new HmcHearingUpdate();
        update.setHmcStatus("LISTED");
        HmcHearingResponse notification = new HmcHearingResponse();
        notification.setCaseRef(String.valueOf(reference));
        notification.setHearingID(hearingId);
        notification.setHearingUpdate(update);
        return notification;
    }

    private static GetHearingResponse reply(String room) {
        RequestDetails requestDetails = new RequestDetails();
        requestDetails.setVersionNumber(1);
        requestDetails.setStatus("LISTED");
        HearingWindow window = new HearingWindow();
        window.setDateRangeStart(LocalDate.of(2027, 1, 4));
        window.setDateRangeEnd(LocalDate.of(2027, 1, 29));
        HearingDetails details = new HearingDetails();
        details.setHearingType("AAA3-FPH");
        details.setHearingPriorityType("Standard");
        details.setHearingChannels(List.of("INTER"));
        details.setAutoListFlag(false);
        details.setHearingInWelshFlag(false);
        details.setHearingWindow(window);
        details.setDuration(60);
        details.setPrivateHearingRequiredFlag(false);
        details.setHearingIsLinkedFlag(false);
        HearingDaySchedule day = new HearingDaySchedule();
        day.setHearingStartDateTime(LocalDateTime.of(2027, 1, 11, 10, 0));
        day.setHearingEndDateTime(LocalDateTime.of(2027, 1, 11, 11, 0));
        day.setHearingVenueId("231596");
        day.setHearingRoomId(room);
        HearingListingResponse listing = new HearingListingResponse();
        listing.setListingStatus("FIXED");
        listing.setLaCaseStatus("LISTED");
        listing.setHearingDaySchedule(List.of(day));

        GetHearingResponse reply = new GetHearingResponse();
        reply.setRequestDetails(requestDetails);
        reply.setHearingDetails(details);
        reply.setHearingResponse(listing);
        return reply;
    }
}
