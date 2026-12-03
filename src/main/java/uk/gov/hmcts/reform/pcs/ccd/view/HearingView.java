package uk.gov.hmcts.reform.pcs.ccd.view;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingListingStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingAmendmentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Component
public class HearingView {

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

    private final Clock ukClock;

    public HearingView(@Qualifier("ukClock") Clock ukClock) {
        this.ukClock = ukClock;
    }

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        List<HearingEntity> hearings = pcsCaseEntity.getHearings();
        setHearingFields(pcsCase, hearings);
        pcsCase.setHearingListMarkdown(pcsCase.caseManagementR2Enabled()
            ? renderHearingList(hearings) + renderAmendments(hearings) : null);
    }

    private String renderAmendments(List<HearingEntity> hearings) {
        String rows = hearings.stream()
            .flatMap(hearing -> hearing.getAmendments().stream())
            .sorted(Comparator.comparing(HearingAmendmentEntity::getAmendedAt).reversed()
                .thenComparing(HearingAmendmentEntity::getId, Comparator.reverseOrder()))
            .map(this::renderAmendment)
            .collect(Collectors.joining());
        if (rows.isEmpty()) {
            return "";
        }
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

    private String renderAmendment(HearingAmendmentEntity amendment) {
        HearingEntity hearing = amendment.getHearing();
        String changes = amendment.getChanges().stream()
            .map(change -> "<p class=\"govuk-body\"><strong>%s</strong><br>Before: %s<br>After: %s</p>"
                .formatted(escape(change.field()), escape(change.before()), escape(change.after())))
            .collect(Collectors.joining());
        return """
            <tr class="govuk-table__row">
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s — %s</td>
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            </tr>
            """.formatted(DATE_TIME_FORMAT.format(amendment.getAmendedAt().atZone(ukClock.getZone())),
            escape(amendment.getAmendedBy()), escape(hearingType(hearing)), formatDate(hearing.getHearingDate()),
            escape(amendment.getReason()), changes.isEmpty() ? "No hearing details changed" : changes);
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

    private static String hearingType(HearingEntity hearing) {
        if (hearing.getType() == HearingType.OTHER && StringUtils.isNotBlank(hearing.getOtherHearingType())) {
            return StringUtils.normalizeSpace(hearing.getOtherHearingType());
        }
        return hearing.getType() == null ? "Not recorded" : hearing.getType().getLabel();
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value);
    }

    private static String renderRow(HearingEntity hearing, LocalDateTime now) {
        return """
            <tr class="govuk-table__row">
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            </tr>
            """.formatted(formatDate(hearing.getHearingDate()), escape(hearingType(hearing)),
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
        return date == null ? "Not recorded" : DATE_TIME_FORMAT.format(date);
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
