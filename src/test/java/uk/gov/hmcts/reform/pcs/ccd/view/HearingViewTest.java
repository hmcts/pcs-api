package uk.gov.hmcts.reform.pcs.ccd.view;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingNoticeWording;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingAmendmentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingAmendmentRepository.HearingAmendment;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

public class HearingViewTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final List<HearingAmendment> amendments = new ArrayList<>();
    private HearingView hearingView;

    @BeforeEach
    void setUp() {
        HearingAmendmentRepository recordedAmendments = new HearingAmendmentRepository(null, objectMapper) {
            @Override
            public List<HearingAmendment> findAmendments(long caseReference) {
                return amendments;
            }
        };
        hearingView = new HearingView(Clock.fixed(Instant.parse("2026-11-26T12:00:00Z"), UK_ZONE_ID),
            recordedAmendments);
    }

    @Test
    void shouldMapHearingEntityToHearing() {
        // Given
        HearingEntity hearingEntity = HearingEntity.builder()
            .type(HearingType.OTHER)
            .otherHearingType("other type")
            .noticeWording(HearingNoticeWording.ADJ)
            .hearingDate(LocalDateTime.of(2026, 2, 1, 9, 0, 0))
            .durationDays(1)
            .durationMinutes(30)
            .durationHours(1)
            .notes("notes")
            .issueNotice(VerticalYesNo.YES)
            .isWithoutNotice(VerticalYesNo.NO)
            .additionalInformation("additional information")
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .hearings(List.of(hearingEntity))
            .build();

        PCSCase pcsCase = PCSCase.builder().build();

        // When
        hearingView.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        List<ListValue<Hearing>> hearings = pcsCase.getHearingList();
        assertThat(hearings).hasSize(1);

        Hearing hearing = hearings.getFirst().getValue();
        assertThat(hearing.getType()).isEqualTo(HearingType.OTHER);
        assertThat(hearing.getOtherHearingType()).isEqualTo("other type");
        assertThat(hearing.getNoticeWording()).isEqualTo(HearingNoticeWording.ADJ);
        assertThat(hearing.getDate()).isEqualTo(LocalDateTime.of(2026, 2, 1, 9, 0, 0));
        assertThat(hearing.getDurationDays()).isEqualTo(1);
        assertThat(hearing.getDurationMinutes()).isEqualTo(30);
        assertThat(hearing.getDurationHours()).isEqualTo(1);
        assertThat(hearing.getNotes()).isEqualTo("notes");
        assertThat(hearing.getIssueNotice()).isEqualTo(VerticalYesNo.YES);
        assertThat(hearing.getIsWithoutNotice()).isEqualTo(VerticalYesNo.NO);
        assertThat(hearing.getAdditionalInformation()).isEqualTo("additional information");
    }

    @Test
    void shouldShowExistingHearingsMostRecentFirstWithTheirStatus() {
        PCSCase pcsCase = PCSCase.builder()
            .featureFlags(FeatureFlags.builder().caseManagementR2Enabled(VerticalYesNo.YES).build())
            .build();
        HearingEntity past = HearingEntity.builder()
            .type(HearingType.OTHER)
            .otherHearingType("Review <with directions>")
            .hearingDate(LocalDateTime.of(2026, 11, 25, 9, 0))
            .build();
        HearingEntity scheduled = HearingEntity.builder()
            .type(HearingType.OTHER)
            .otherHearingType("First listing")
            .hearingDate(LocalDateTime.of(2026, 11, 30, 11, 0))
            .build();
        HearingEntity cancelled = HearingEntity.builder()
            .type(HearingType.OTHER)
            .otherHearingType("Relisted case")
            .hearingDate(LocalDateTime.of(2026, 12, 1, 13, 30))
            .cancelled(true)
            .build();

        hearingView.setCaseFields(pcsCase, PcsCaseEntity.builder().caseReference(1L)
            .hearings(List.of(cancelled, past, scheduled)).build());

        assertThat(pcsCase.getHearingListMarkdown())
            .containsSubsequence("1 December 2026", "Relisted case", ">Cancelled<",
                "30 November 2026", "First listing", ">Scheduled<",
                "25 November 2026", "Review &lt;with directions&gt;", ">Past<");
    }

    @Test
    void shouldShowHearingsAtTheSameTimeMostRecentlyRecordedFirst() {
        PCSCase pcsCase = PCSCase.builder()
            .featureFlags(FeatureFlags.builder().caseManagementR2Enabled(VerticalYesNo.YES).build())
            .build();
        LocalDateTime sameTime = LocalDateTime.of(2026, 12, 10, 10, 0);
        HearingEntity recordedFirst = hearing(1, "Recorded first", sameTime, LocalDateTime.of(2026, 11, 1, 9, 0));
        HearingEntity recordedLast = hearing(2, "Recorded last", sameTime, LocalDateTime.of(2026, 11, 20, 9, 0));
        HearingEntity addedFirst = hearing(3, "Added first", sameTime, LocalDateTime.of(2026, 11, 10, 9, 0));
        HearingEntity addedLast = hearing(4, "Added last", sameTime, LocalDateTime.of(2026, 11, 10, 9, 0));

        hearingView.setCaseFields(pcsCase, PcsCaseEntity.builder()
            .hearings(List.of(addedFirst, recordedFirst, addedLast, recordedLast)).build());
        String firstRender = pcsCase.getHearingListMarkdown();
        hearingView.setCaseFields(pcsCase, PcsCaseEntity.builder()
            .hearings(List.of(recordedLast, addedLast, recordedFirst, addedFirst)).build());

        assertThat(firstRender)
            .containsSubsequence("Recorded last", "Added last", "Added first", "Recorded first");
        assertThat(pcsCase.getHearingListMarkdown()).isEqualTo(firstRender);
    }

    @Test
    void shouldListHearingsWithoutADateAfterDatedHearings() {
        PCSCase pcsCase = PCSCase.builder()
            .featureFlags(FeatureFlags.builder().caseManagementR2Enabled(VerticalYesNo.YES).build())
            .build();
        HearingEntity undated = hearing(1, "Undated", null, LocalDateTime.of(2026, 11, 20, 9, 0));
        HearingEntity older = hearing(2, "Older", LocalDateTime.of(2026, 1, 5, 10, 0), null);
        HearingEntity newer = hearing(3, "Newer", LocalDateTime.of(2026, 6, 5, 10, 0), null);

        hearingView.setCaseFields(pcsCase, PcsCaseEntity.builder()
            .hearings(List.of(undated, older, newer)).build());

        assertThat(pcsCase.getHearingListMarkdown())
            .containsSubsequence("Newer", "Older", "Undated", ">Date not recorded<");
    }

    private static HearingEntity hearing(int id, String type, LocalDateTime hearingDate, LocalDateTime recorded) {
        return HearingEntity.builder()
            .id(id)
            .type(HearingType.OTHER)
            .otherHearingType(type)
            .hearingDate(hearingDate)
            .createdDate(recorded)
            .build();
    }

    @Test
    void shouldShowAnEmptyStateWithTheReleaseFlagOnAndClearItWhenOff() {
        PCSCase pcsCase = PCSCase.builder()
            .featureFlags(FeatureFlags.builder().caseManagementR2Enabled(VerticalYesNo.YES).build())
            .build();
        PcsCaseEntity caseWithoutHearings = PcsCaseEntity.builder().build();

        hearingView.setCaseFields(pcsCase, caseWithoutHearings);
        assertThat(pcsCase.getHearingListMarkdown()).isEqualTo("There are no hearings recorded on this case.");

        pcsCase.getFeatureFlags().setCaseManagementR2Enabled(VerticalYesNo.NO);
        hearingView.setCaseFields(pcsCase, caseWithoutHearings);
        assertThat(pcsCase.getHearingListMarkdown()).isNull();
    }

    @Test
    void shouldShowEachAmendmentWithItsReasonAuthorAndChangedValues() throws Exception {
        PCSCase pcsCase = PCSCase.builder()
            .featureFlags(FeatureFlags.builder().caseManagementR2Enabled(VerticalYesNo.YES).build())
            .build();
        HearingEntity hearing = HearingEntity.builder().type(HearingType.POSSESSION)
            .hearingDate(LocalDateTime.of(2027, 1, 5, 14, 0)).build();
        String original = """
            {"type": "POSSESSION", "hearing_date": "2027-01-04T10:00:00", "notice_wording": "TPL",
             "duration_days": 0, "duration_hours": 1, "duration_minutes": 0, "notes": "Bring <papers>",
             "issue_notice": "NO"}""";
        String firstAmendment = original.replace("2027-01-04T10:00:00", "2027-01-05T14:00:00");
        amendments.add(new HearingAmendment(OffsetDateTime.parse("2026-11-20T09:15:00Z"), "Hearing Administrator",
            "Party requested change", objectMapper.readTree(firstAmendment),
            objectMapper.readTree(firstAmendment.replace("\"duration_hours\": 1", "\"duration_hours\": 2"))));
        amendments.add(new HearingAmendment(OffsetDateTime.parse("2026-07-01T08:30:00Z"), "Listing Officer",
            "Admin error", objectMapper.readTree(original), objectMapper.readTree(firstAmendment)));

        hearingView.setCaseFields(pcsCase, PcsCaseEntity.builder().caseReference(1L)
            .hearings(List.of(hearing)).build());

        assertThat(pcsCase.getHearingListMarkdown())
            .containsSubsequence("Hearing amendments",
                "20 November 2026 at 9:15am", "Hearing Administrator", "Possession first hearing — 5 January 2027",
                "Party requested change", "Duration", "Before: 1 hour", "After: 2 hours",
                "1 July 2026 at 9:30am", "Listing Officer", "Admin error",
                "Date and time", "Before: 4 January 2027 at 10:00am", "After: 5 January 2027 at 2:00pm")
            .doesNotContain("Before: Bring", "<papers>");
    }

    @Test
    void shouldSayWhenAnAmendmentChangedNoHearingDetails() throws Exception {
        PCSCase pcsCase = PCSCase.builder()
            .featureFlags(FeatureFlags.builder().caseManagementR2Enabled(VerticalYesNo.YES).build())
            .build();
        var values = objectMapper.readTree("{\"type\": \"OTHER\", \"other_hearing_type\": \"Review\"}");
        amendments.add(new HearingAmendment(null, "", null, values, values));

        hearingView.setCaseFields(pcsCase, PcsCaseEntity.builder().caseReference(1L)
            .hearings(List.of(HearingEntity.builder().type(HearingType.OTHER).build())).build());

        assertThat(pcsCase.getHearingListMarkdown())
            .containsSubsequence("Hearing amendments", "Not recorded", "Not recorded", "Review — Not recorded",
                "Not recorded", "No hearing details changed");
    }
}
