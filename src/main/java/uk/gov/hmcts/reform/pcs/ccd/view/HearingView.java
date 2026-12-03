package uk.gov.hmcts.reform.pcs.ccd.view;

import com.fasterxml.jackson.databind.JsonNode;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.audit.AuditHistory;
import uk.gov.hmcts.reform.pcs.audit.AuditedTable;
import uk.gov.hmcts.reform.pcs.audit.Revision;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingListingStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingNoticeWording;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.ChangeReasonEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.ChangeReasonRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.DurationFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

@Component
public class HearingView {

    private static final String NOT_RECORDED = "Not recorded";
    private static final String REASON = "change_reason_key";
    private static final AuditedTable HEARINGS = AuditedTable.table("hearing").withChildren("hearing_notice_party");
    private static final DurationFormatter DURATION_FORMATTER = new DurationFormatter();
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
    private final AuditHistory auditHistory;
    private final ChangeReasonRepository changeReasons;

    public HearingView(@Qualifier("ukClock") Clock ukClock, AuditHistory auditHistory,
                       ChangeReasonRepository changeReasons) {
        this.ukClock = ukClock;
        this.auditHistory = auditHistory;
        this.changeReasons = changeReasons;
    }

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        List<HearingEntity> hearings = pcsCaseEntity.getHearings();
        setHearingFields(pcsCase, hearings);
        pcsCase.setHearingListMarkdown(pcsCase.caseManagementR2Enabled()
            ? renderHearingList(hearings) + renderAmendments(pcsCaseEntity) : null);
    }

    private String renderAmendments(PcsCaseEntity pcsCaseEntity) {
        if (pcsCaseEntity.getHearings().isEmpty() || pcsCaseEntity.getCaseReference() == null) {
            return "";
        }
        Map<String, HearingEntity> hearings = pcsCaseEntity.getHearings().stream()
            .collect(Collectors.toMap(hearing -> String.valueOf(hearing.getId()), Function.identity()));
        Map<String, String> parties = pcsCaseEntity.getParties().stream()
            .collect(Collectors.toMap(party -> party.getId().toString(), PartyService::partyName));
        // The reason each hearing was last given, for an edit that changed only who receives its notice
        Map<String, String> reasonKeys = new HashMap<>();
        List<Amendment> amendments = new ArrayList<>();
        for (Revision revision : auditHistory.history(pcsCaseEntity.getCaseReference(), HEARINGS)) {
            String hearingId = revision.rowKey().getFirst();
            if (revision.after() != null) {
                reasonKeys.put(hearingId, revision.after(REASON));
            }
            HearingEntity hearing = hearings.get(hearingId);
            String changes = changes(revision, parties);
            if (hearing != null && isEdit(revision) && (revision.changed(REASON) || !changes.isEmpty())) {
                amendments.add(new Amendment(revision, hearing, reasonKeys.get(hearingId), changes));
            }
        }
        if (amendments.isEmpty()) {
            return "";
        }
        Map<String, String> reasons = changeReasons.findAll().stream()
            .collect(Collectors.toMap(ChangeReasonEntity::getKey, ChangeReasonEntity::getValueEn));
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
            """.formatted(amendments.reversed().stream()
                .map(amendment -> renderAmendment(amendment, reasons))
                .collect(Collectors.joining()));
    }

    /** An event that changed a hearing or who receives its notice, other than by adding or cancelling it. */
    private static boolean isEdit(Revision revision) {
        boolean cancellation = revision.changed("cancelled") && "true".equals(revision.after("cancelled"));
        return (revision.operation() == null || revision.operation() == Revision.Operation.UPDATE) && !cancellation;
    }

    private String renderAmendment(Amendment amendment, Map<String, String> reasons) {
        Revision revision = amendment.revision();
        return """
            <tr class="govuk-table__row">
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s — %s</td>
            <td class="govuk-table__cell">%s</td>
            <td class="govuk-table__cell">%s</td>
            </tr>
            """.formatted(DATE_TIME_FORMAT.format(revision.at().atZone(ukClock.getZone())),
            escape(StringUtils.defaultIfBlank(revision.userName(), NOT_RECORDED)),
            escape(hearingType(amendment.hearing())), formatDate(amendment.hearing().getHearingDate()),
            escape(amendment.reasonKey() == null ? NOT_RECORDED
                : reasons.getOrDefault(amendment.reasonKey(), amendment.reasonKey())),
            amendment.changes().isEmpty() ? "No hearing details changed" : amendment.changes());
    }

    private static String changes(Revision revision, Map<String, String> parties) {
        Map<String, String> before = details(revision::before);
        StringBuilder changes = new StringBuilder();
        if (revision.operation() == Revision.Operation.UPDATE) {
            details(revision::after).forEach((detail, value) -> {
                if (!value.equals(before.get(detail))) {
                    changes.append("<p class=\"govuk-body\"><strong>%s</strong><br>Before: %s<br>After: %s</p>"
                        .formatted(escape(detail), escape(before.get(detail)), escape(value)));
                }
            });
        }
        var recipients = revision.children("hearing_notice_party");
        String added = partyNames(recipients.added(), parties);
        String removed = partyNames(recipients.removed(), parties);
        if (!added.isEmpty() || !removed.isEmpty()) {
            changes.append("<p class=\"govuk-body\"><strong>Hearing notice recipients</strong>")
                .append(added.isEmpty() ? "" : "<br>Added: " + escape(added))
                .append(removed.isEmpty() ? "" : "<br>Removed: " + escape(removed))
                .append("</p>");
        }
        return changes.toString();
    }

    private static String partyNames(List<JsonNode> recipients, Map<String, String> parties) {
        return recipients.stream()
            .map(recipient -> parties.getOrDefault(recipient.path("party_id").asText(), "Unknown party"))
            .sorted()
            .collect(Collectors.joining(", "));
    }

    /** A hearing's details as staff see them, from the columns of an audited hearing row. */
    private static Map<String, String> details(UnaryOperator<String> column) {
        Map<String, String> details = new LinkedHashMap<>();
        String date = column.apply("hearing_date");
        details.put("Date and time", formatDate(date == null ? null : LocalDateTime.parse(date)));
        String otherType = column.apply("other_hearing_type");
        details.put("Hearing type", HearingType.OTHER.name().equals(column.apply("type"))
            && StringUtils.isNotBlank(otherType)
            ? StringUtils.normalizeSpace(otherType) : label(HearingType.class, column.apply("type")));
        details.put("Wording for hearing notice", label(HearingNoticeWording.class, column.apply("notice_wording")));
        details.put("Duration", StringUtils.defaultIfEmpty(DURATION_FORMATTER.format(
            number(column.apply("duration_days")), number(column.apply("duration_hours")),
            number(column.apply("duration_minutes"))), NOT_RECORDED));
        details.put(Hearing.NOTES_LABEL, StringUtils.defaultIfBlank(column.apply("notes"), NOT_RECORDED));
        details.put("Hearing notice to be issued", label(VerticalYesNo.class, column.apply("issue_notice")));
        details.put("Without notice", label(VerticalYesNo.class, column.apply("is_without_notice")));
        details.put("Additional information",
            StringUtils.defaultIfBlank(column.apply("additional_information"), NOT_RECORDED));
        return details;
    }

    private static Integer number(String value) {
        return value == null ? null : Integer.valueOf(value);
    }

    /** The label staff see for a stored enum value, or the stored value when it is no longer one. */
    private static <E extends Enum<E> & HasLabel> String label(Class<E> type, String stored) {
        if (stored == null) {
            return NOT_RECORDED;
        }
        return Arrays.stream(type.getEnumConstants())
            .filter(value -> value.name().equals(stored))
            .findFirst().map(HasLabel::getLabel).orElse(stored);
    }

    private record Amendment(Revision revision, HearingEntity hearing, String reasonKey, String changes) {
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
