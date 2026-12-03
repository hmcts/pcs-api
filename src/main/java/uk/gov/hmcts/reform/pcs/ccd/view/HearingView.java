package uk.gov.hmcts.reform.pcs.ccd.view;

import com.fasterxml.jackson.databind.JsonNode;
import org.apache.commons.lang3.EnumUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingListingStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingNoticeWording;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingAmendmentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingAmendmentRepository.HearingAmendment;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.DurationFormatter;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Component
public class HearingView {

    private static final String NOT_RECORDED = "Not recorded";
    private static final DateTimeFormatter DATE_TIME_FORMAT
        = DateTimeFormatter.ofPattern("d MMMM yyyy 'at' h:mma", Locale.UK);

    /**
     * Most recent hearing first. Hearings at the same date and time show the most recently recorded first,
     * then the latest added, so the order is stable. Hearings without a date or recorded date go last.
     */
    private static final Comparator<HearingEntity> NEWEST_FIRST = Comparator
        .comparing(HearingEntity::getHearingDate, Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder()))
        .thenComparing(HearingEntity::getCreatedDate, Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder()))
        .thenComparing(HearingEntity::getId, Comparator.nullsLast(Comparator.<Integer>reverseOrder()));

    private static final List<String> DURATION_FIELDS = List.of("duration_days", "duration_hours", "duration_minutes");

    private final Clock ukClock;
    private final HearingAmendmentRepository hearingAmendmentRepository;
    private final DurationFormatter durationFormatter = new DurationFormatter();

    public HearingView(@Qualifier("ukClock") Clock ukClock, HearingAmendmentRepository hearingAmendmentRepository) {
        this.ukClock = ukClock;
        this.hearingAmendmentRepository = hearingAmendmentRepository;
    }

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        List<HearingEntity> hearings = pcsCaseEntity.getHearings();
        setHearingFields(pcsCase, hearings);
        if (!pcsCase.caseManagementR2Enabled()) {
            pcsCase.setHearingListMarkdown(null);
            return;
        }
        Long caseReference = pcsCaseEntity.getCaseReference();
        String amendments = hearings.isEmpty() || caseReference == null ? ""
            : renderAmendments(hearingAmendmentRepository.findAmendments(caseReference));
        pcsCase.setHearingListMarkdown(renderHearingList(hearings) + amendments);
    }

    private String renderAmendments(List<HearingAmendment> amendments) {
        if (amendments.isEmpty()) {
            return "";
        }
        String rows = amendments.stream().map(this::renderAmendment).collect(Collectors.joining());
        return """
            <h2 class="govuk-heading-m">Hearing amendments</h2>
            <table class="govuk-table">
            <thead class="govuk-table__head"><tr class="govuk-table__row">
            <th scope="col" class="govuk-table__header">Date amended</th>
            <th scope="col" class="govuk-table__header">Amended by</th>
            <th scope="col" class="govuk-table__header">Hearing</th>
            <th scope="col" class="govuk-table__header">Reason</th>
            <th scope="col" class="govuk-table__header">Changes</th>
            </tr></thead>
            <tbody class="govuk-table__body">%s</tbody>
            </table>
            """.formatted(rows);
    }

    private String renderAmendment(HearingAmendment amendment) {
        final String amendedAt = amendment.amendedAt() == null ? NOT_RECORDED
            : DATE_TIME_FORMAT.format(amendment.amendedAt().atZoneSameInstant(ukClock.getZone()));
        JsonNode after = amendment.after();
        final String hearing = "%s — %s".formatted(escape(hearingType(after)),
            formatDate(dateTime(after, "hearing_date")));

        List<String> changes = new ArrayList<>();
        addChange(changes, "Date and time", formatDate(dateTime(amendment.before(), "hearing_date")),
            formatDate(dateTime(after, "hearing_date")));
        addChange(changes, "Hearing type", hearingType(amendment.before()), hearingType(after));
        addChange(changes, "Wording for hearing notice", noticeWording(amendment.before()), noticeWording(after));
        addChange(changes, "Duration", duration(amendment.before()), duration(after));
        addChange(changes, Hearing.NOTES_LABEL, text(amendment.before(), "notes"), text(after, "notes"));
        addChange(changes, "Hearing notice to be issued", yesNo(amendment.before(), "issue_notice"),
            yesNo(after, "issue_notice"));
        addChange(changes, "Without notice", yesNo(amendment.before(), "is_without_notice"),
            yesNo(after, "is_without_notice"));
        addChange(changes, "Additional information", text(amendment.before(), "additional_information"),
            text(after, "additional_information"));

        return """
            <tr class="govuk-table__row">
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            </tr>
            """.formatted(amendedAt, escape(StringUtils.defaultIfBlank(amendment.amendedBy(), NOT_RECORDED)),
            hearing, escape(StringUtils.defaultIfBlank(amendment.reason(), NOT_RECORDED)),
            changes.isEmpty() ? "No hearing details changed" : String.join("", changes));
    }

    private static void addChange(List<String> changes, String label, String before, String after) {
        if (!before.equals(after)) {
            changes.add("<p class=\"govuk-body\"><strong>%s</strong><br>Before: %s<br>After: %s</p>"
                .formatted(escape(label), escape(before), escape(after)));
        }
    }

    private static String hearingType(JsonNode values) {
        String type = text(values, "type");
        if (HearingType.OTHER.name().equals(type) && StringUtils.isNotBlank(text(values, "other_hearing_type"))) {
            return StringUtils.normalizeSpace(text(values, "other_hearing_type"));
        }
        return EnumUtils.isValidEnum(HearingType.class, type) ? HearingType.valueOf(type).getLabel() : NOT_RECORDED;
    }

    private static String noticeWording(JsonNode values) {
        String wording = text(values, "notice_wording");
        return EnumUtils.isValidEnum(HearingNoticeWording.class, wording)
            ? HearingNoticeWording.valueOf(wording).getLabel() : NOT_RECORDED;
    }

    private String duration(JsonNode values) {
        List<Integer> parts = DURATION_FIELDS.stream()
            .map(field -> values == null || !values.hasNonNull(field) ? null : values.get(field).asInt())
            .toList();
        String duration = durationFormatter.format(parts.get(0), parts.get(1), parts.get(2));
        return duration.isEmpty() ? NOT_RECORDED : duration;
    }

    private static String yesNo(JsonNode values, String field) {
        return switch (text(values, field)) {
            case "YES" -> "Yes";
            case "NO" -> "No";
            default -> NOT_RECORDED;
        };
    }

    private static LocalDateTime dateTime(JsonNode values, String field) {
        String value = text(values, field);
        return value.equals(NOT_RECORDED) ? null : LocalDateTime.parse(value);
    }

    private static String text(JsonNode values, String field) {
        return values == null || !values.hasNonNull(field) || values.get(field).asText().isBlank()
            ? NOT_RECORDED : values.get(field).asText();
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value);
    }

    private String renderHearingList(List<HearingEntity> hearings) {
        if (hearings.isEmpty()) {
            return "There are no hearings recorded on this case.";
        }

        LocalDateTime now = LocalDateTime.now(ukClock);
        String rows = hearings.stream()
            .sorted(NEWEST_FIRST)
            .map(hearing -> renderRow(hearing, now))
            .collect(Collectors.joining());

        return """
            <table class="govuk-table">
            <thead class="govuk-table__head"><tr class="govuk-table__row">
            <th scope="col" class="govuk-table__header">Date and time</th>
            <th scope="col" class="govuk-table__header">Hearing type</th>
            <th scope="col" class="govuk-table__header">Status</th>
            <th scope="col" class="govuk-table__header">Date recorded</th>
            </tr></thead>
            <tbody class="govuk-table__body">%s</tbody>
            </table>
            """.formatted(rows);
    }

    private static String renderRow(HearingEntity hearing, LocalDateTime now) {
        String type = hearing.getType() == null ? "Not recorded" : hearing.getType().getLabel();
        if (hearing.getType() == HearingType.OTHER && StringUtils.isNotBlank(hearing.getOtherHearingType())) {
            type = StringUtils.normalizeSpace(hearing.getOtherHearingType());
        }

        return """
            <tr class="govuk-table__row">
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            </tr>
            """.formatted(formatDate(hearing.getHearingDate()), HtmlUtils.htmlEscape(type),
            hearingStatus(hearing, now), formatDate(hearing.getCreatedDate()));
    }

    private static String hearingStatus(HearingEntity hearing, LocalDateTime now) {
        if (Boolean.TRUE.equals(hearing.getCancelled()) || hearing.getListingStatus() == HearingListingStatus.CNCL) {
            return "Cancelled";
        }
        LocalDateTime hearingDate = hearing.getHearingDate();
        if (hearingDate == null) {
            return "Date not recorded";
        }
        return hearingDate.isBefore(now) ? "Past" : "Scheduled";
    }

    private static String formatDate(LocalDateTime date) {
        return date == null ? NOT_RECORDED : DATE_TIME_FORMAT.format(date);
    }

    private void setHearingFields(PCSCase pcsCase, List<HearingEntity> hearingEntities) {
        List<ListValue<Hearing>> hearings = hearingEntities.stream().map(hearingEntity -> {
            Hearing hearing = Hearing.builder()
                .type(hearingEntity.getType())
                .otherHearingType(hearingEntity.getOtherHearingType())
                .noticeWording(hearingEntity.getNoticeWording())
                .date(hearingEntity.getHearingDate())
                .durationDays(hearingEntity.getDurationDays())
                .durationHours(asFloat(hearingEntity.getDurationHours()))
                .durationMinutes(asFloat(hearingEntity.getDurationMinutes()))
                .notes(hearingEntity.getNotes())
                .issueNotice(hearingEntity.getIssueNotice())
                .isWithoutNotice(hearingEntity.getIsWithoutNotice())
                .additionalInformation(hearingEntity.getAdditionalInformation())
                .build();

            ListValue<Hearing> listValue = new ListValue<>();
            listValue.setValue(hearing);

            return listValue;
        }).toList();

        pcsCase.setHearingList(hearings);
    }

    private static Float asFloat(Integer duration) {
        return duration == null ? null : duration.floatValue();
    }
}
