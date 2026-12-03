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
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingAmendment;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingAmendments;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Component
public class HearingView {

    private static final String NOT_RECORDED = HearingAmendments.NOT_RECORDED;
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
    private final HearingAmendments hearingAmendments;

    public HearingView(@Qualifier("ukClock") Clock ukClock, HearingAmendments hearingAmendments) {
        this.ukClock = ukClock;
        this.hearingAmendments = hearingAmendments;
    }

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        List<HearingEntity> hearings = pcsCaseEntity.getHearings();
        setHearingFields(pcsCase, hearings);
        pcsCase.setHearingListMarkdown(pcsCase.caseManagementR2Enabled()
            ? renderHearingList(hearings) + renderAmendments(hearingAmendments.forCase(pcsCaseEntity)) : null);
    }

    private String renderAmendments(List<HearingAmendment> amendments) {
        if (amendments.isEmpty()) {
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
            """.formatted(amendments.stream().map(this::renderAmendment).collect(Collectors.joining()));
    }

    private String renderAmendment(HearingAmendment amendment) {
        String changes = amendment.changes().stream()
            .map(change -> "<p class=\"govuk-body\"><strong>%s</strong><br>Before: %s<br>After: %s</p>"
                .formatted(escape(change.label()), escape(change.before()), escape(change.after())))
            .collect(Collectors.joining());
        if (!amendment.recipientsAdded().isEmpty() || !amendment.recipientsRemoved().isEmpty()) {
            changes += "<p class=\"govuk-body\"><strong>Hearing notice recipients</strong>%s%s</p>".formatted(
                recipients("Added", amendment.recipientsAdded()), recipients("Removed", amendment.recipientsRemoved()));
        }
        return """
            <tr class="govuk-table__row">
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s — %s</td>
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            </tr>
            """.formatted(DATE_TIME_FORMAT.format(amendment.at().atZone(ukClock.getZone())),
            escape(StringUtils.defaultIfBlank(amendment.amendedBy(), NOT_RECORDED)),
            escape(hearingType(amendment.hearing())), formatDate(amendment.hearing().getHearingDate()),
            escape(StringUtils.defaultIfBlank(amendment.reason(), NOT_RECORDED)),
            changes.isEmpty() ? "No hearing details changed" : changes);
    }

    private static String recipients(String change, List<String> names) {
        return names.isEmpty() ? "" : "<br>%s: %s".formatted(change, escape(String.join(", ", names)));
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
        return hearing.getType() == null ? NOT_RECORDED : hearing.getType().getLabel();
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
