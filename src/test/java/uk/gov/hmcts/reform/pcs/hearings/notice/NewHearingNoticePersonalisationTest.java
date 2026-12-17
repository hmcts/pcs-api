package uk.gov.hmcts.reform.pcs.hearings.notice;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HmcHearingNoticeDay;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HmcHearingNoticePayload;
import uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeEmailTaskData.NoticeEmail;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class NewHearingNoticePersonalisationTest {

    @Test
    void shouldSendTheNoticesContentUnderItsOwnFieldNames() {
        HmcHearingNoticePayload notice = HmcHearingNoticePayload.builder()
            .recipientName("Ann Smith")
            .hasLitigationFriend(true)
            .litigationFriendName("Terry Jones")
            .recipientAddressLine1("2 Renters Way")
            .recipientAddressLine2("Flat 3")
            .recipientPostTown("Cardiff")
            .recipientPostcode("CF10 2BB")
            .courtHeading("Court")
            .courtShortName("Cardiff")
            .caseReference("1234-5678-9012-3456")
            .claimantName("Tom Landlord")
            .defendantName("Ann Smith and Others")
            .reference("LR-REF-001")
            .issueDate("25 December 2026")
            .salutationName("Terry Jones")
            .hearingType("First Possession Hearing")
            .hearingChannel("Hybrid")
            .hearingDays(List.of(
                day("1 July 2026", "10am", "1 hour 15 minutes", "Cardiff Civil and Family Justice Centre",
                    "2 Park Street, Cardiff, CF10 1ET"),
                day("2 July 2026", "2:30pm", "2 hours", "Newport (South Wales) County Court",
                    "Clarence House, Clarence Place, Newport, NP19 7AA")))
            .build();

        Map<String, Object> fields = NewHearingNoticePersonalisation.fieldsOf(notice);

        assertThat(fields)
            .containsEntry("recipientName", "Ann Smith")
            .containsEntry("hasLitigationFriend", "yes")
            .containsEntry("litigationFriendName", "Terry Jones")
            .containsEntry("recipientAddress", "2 Renters Way\nFlat 3\nCardiff\nCF10 2BB")
            .containsEntry("courtHeading", "Court")
            .containsEntry("courtShortName", "Cardiff")
            .containsEntry("caseReference", "1234-5678-9012-3456")
            .containsEntry("claimantName", "Tom Landlord")
            .containsEntry("defendantName", "Ann Smith and Others")
            .containsEntry("reference", "LR-REF-001")
            .containsEntry("issueDate", "25 December 2026")
            .containsEntry("salutationName", "Terry Jones")
            .containsEntry("hearingType", "First Possession Hearing")
            .containsEntry("hearingChannel", "Hybrid")
            .containsEntry("hearingDays", List.of(
                "1 July 2026 at 10am for 1 hour 15 minutes at Cardiff Civil and Family Justice Centre, "
                    + "2 Park Street, Cardiff, CF10 1ET",
                "2 July 2026 at 2:30pm for 2 hours at Newport (South Wales) County Court, "
                    + "Clarence House, Clarence Place, Newport, NP19 7AA"));
    }

    @Test
    void shouldSendAnEmptyStringForAFieldTheNoticeLeavesEmpty() {
        Map<String, Object> fields = NewHearingNoticePersonalisation.fieldsOf(HmcHearingNoticePayload.builder()
            .recipientName("Ann Smith").build());

        assertThat(fields)
            .containsEntry("hasLitigationFriend", "no")
            .containsEntry("litigationFriendName", "")
            .containsEntry("reference", "")
            .containsEntry("recipientAddress", "")
            .containsEntry("hearingDays", List.of());
        assertThat(fields.values()).doesNotContainNull();
    }

    @Test
    void shouldSurviveTheSchedulerJsonRoundTrip() throws Exception {
        ObjectMapper objectMapper = new JacksonConfiguration().getMapper();
        NewHearingNoticeEmailTaskData data = NewHearingNoticeEmailTaskData.builder()
            .caseReference(1234L)
            .hmcHearingId("2000000123")
            .plannedHearingVersion(2)
            .notices(List.of(new NoticeEmail(UUID.randomUUID(), true, NewHearingNoticePersonalisation.fieldsOf(
                HmcHearingNoticePayload.builder().recipientName("Ann Smith").hearingDays(List.of(
                    day("1 July 2026", "10am", "2 hours", "Court", "Address"))).build()))))
            .build();

        String json = objectMapper.writeValueAsString(data);

        assertThat(objectMapper.readValue(json, NewHearingNoticeEmailTaskData.class)).isEqualTo(data);
    }

    private static HmcHearingNoticeDay day(String date, String time, String duration, String court, String address) {
        return HmcHearingNoticeDay.builder().hearingDate(date).hearingTime(time).hearingDuration(duration)
            .courtName(court).courtAddress(address).build();
    }
}
