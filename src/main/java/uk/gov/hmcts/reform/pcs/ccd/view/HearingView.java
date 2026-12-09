package uk.gov.hmcts.reform.pcs.ccd.view;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;
import uk.gov.hmcts.ccd.sdk.CaseEventHistory;
import uk.gov.hmcts.ccd.sdk.CaseHistoryEvent;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingListingStatus;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingFormat;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
public class HearingView {

    /**
     * Most recent hearing first. Hearings at the same date and time show the most recently recorded first,
     * then the latest added, so the order is stable. Hearings without a date or recorded date go last.
     */
    private static final Comparator<HearingEntity> NEWEST_FIRST = Comparator
        .comparing(HearingEntity::getHearingDate, Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder()))
        .thenComparing(HearingEntity::getCreatedDate, Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder()))
        .thenComparing(HearingEntity::getId, Comparator.nullsLast(Comparator.<Integer>reverseOrder()));

    private final Clock ukClock;
    private final CaseEventHistory caseEventHistory;

    public HearingView(@Qualifier("ukClock") Clock ukClock, CaseEventHistory caseEventHistory) {
        this.ukClock = ukClock;
        this.caseEventHistory = caseEventHistory;
    }

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        List<HearingEntity> hearings = pcsCaseEntity.getHearings();
        setHearingFields(pcsCase, hearings);
        pcsCase.setHearingListMarkdown(pcsCase.hearingAndNotificationTabsEnabled() ? renderHearingList(hearings)
            + renderAmendments(amendments(pcsCaseEntity.getCaseReference())) : null);
    }

    /** The case's Manage hearing events that edited a hearing, which record what changed as their description. */
    private List<CaseHistoryEvent> amendments(Long caseReference) {
        if (caseReference == null) {
            // A case not yet created has no history
            return List.of();
        }
        return caseEventHistory.eventMetadata(caseReference, List.of(EventId.manageHearing.name())).stream()
            .filter(event -> StringUtils.isNotBlank(event.description()))
            .toList();
    }

    /** Each edit as its Manage hearing event recorded it: the reason, then the hearing and what changed. */
    private String renderAmendments(List<CaseHistoryEvent> amendments) {
        if (amendments.isEmpty()) {
            return "";
        }
        String rows = amendments.stream()
            .map(amendment -> """
                <tr class="govuk-table__row">
                <td class="govuk-table__cell">%s</td>
                <td class="govuk-table__cell">%s</td>
                <td class="govuk-table__cell">%s</td>
                <td class="govuk-table__cell">%s</td>
                </tr>
                """.formatted(
                HearingFormat.dateTime(amendment.createdAt().atZone(ukClock.getZone()).toLocalDateTime()),
                escape(amendedBy(amendment)), escape(amendment.summary()),
                escape(amendment.description()).replace("\n", "<br>")))
            .collect(Collectors.joining());
        return """
            <h2 class="govuk-heading-m">Hearing amendments</h2>
            <table class="govuk-table">
            <thead class="govuk-table__head"><tr class="govuk-table__row">
            <th scope="col" class="govuk-table__header">Date amended</th>
            <th scope="col" class="govuk-table__header">Amended by</th>
            <th scope="col" class="govuk-table__header">Reason</th>
            <th scope="col" class="govuk-table__header">Changes</th>
            </tr></thead>
            <tbody class="govuk-table__body">%s</tbody>
            </table>
            """.formatted(rows);
    }

    private static String amendedBy(CaseHistoryEvent event) {
        return Stream.of(event.userFirstName(), event.userLastName())
            .filter(StringUtils::isNotBlank)
            .collect(Collectors.joining(" "));
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(HearingFormat.text(value));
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
        return """
            <tr class="govuk-table__row">
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            </tr>
            """.formatted(HearingFormat.dateTime(hearing.getHearingDate()),
            HtmlUtils.htmlEscape(HearingFormat.type(hearing)), hearingStatus(hearing, now),
            HearingFormat.dateTime(hearing.getCreatedDate()));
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
