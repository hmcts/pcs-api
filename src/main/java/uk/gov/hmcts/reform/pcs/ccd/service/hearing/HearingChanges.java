package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** What an edit changed about a hearing, in the words staff see, for the event's description in History. */
final class HearingChanges {

    private static final String NOT_RECORDED = "Not recorded";
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("d MMMM yyyy 'at' h:mma", Locale.UK);
    private static final DurationFormatter DURATION = new DurationFormatter();

    private HearingChanges() {
    }

    /** The hearing's details as they stand, by the label staff know each by. */
    static Map<String, String> details(HearingEntity hearing, List<String> noticeRecipients) {
        Map<String, String> details = new LinkedHashMap<>();
        details.put("Date and time", hearing.getHearingDate() == null ? NOT_RECORDED
            : DATE_TIME.format(hearing.getHearingDate()));
        details.put("Hearing type", hearing.getType() == HearingType.OTHER
            && StringUtils.isNotBlank(hearing.getOtherHearingType())
            ? StringUtils.normalizeSpace(hearing.getOtherHearingType()) : label(hearing.getType()));
        details.put("Wording for hearing notice", label(hearing.getNoticeWording()));
        details.put("Duration", StringUtils.defaultIfEmpty(DURATION.format(hearing.getDurationDays(),
            hearing.getDurationHours(), hearing.getDurationMinutes()), NOT_RECORDED));
        details.put(Hearing.NOTES_LABEL, StringUtils.defaultIfBlank(hearing.getNotes(), NOT_RECORDED));
        details.put("Hearing notice to be issued", label(hearing.getIssueNotice()));
        details.put("Without notice", label(hearing.getIsWithoutNotice()));
        details.put("Additional information",
            StringUtils.defaultIfBlank(hearing.getAdditionalInformation(), NOT_RECORDED));
        details.put("Hearing notice recipients", noticeRecipients.isEmpty() ? "None selected"
            : String.join(", ", noticeRecipients));
        return details;
    }

    /** The hearing that was edited, then a line for each detail that differs. */
    static String describe(Map<String, String> before, Map<String, String> after) {
        List<String> lines = new ArrayList<>();
        lines.add("%s, %s".formatted(before.get("Hearing type"), before.get("Date and time")));
        after.forEach((detail, value) -> {
            if (!value.equals(before.get(detail))) {
                lines.add("%s: %s → %s".formatted(detail, before.get(detail), value));
            }
        });
        if (lines.size() == 1) {
            lines.add("No hearing details changed");
        }
        return String.join("\n", lines);
    }

    private static String label(HasLabel value) {
        return value == null ? NOT_RECORDED : value.getLabel();
    }
}
