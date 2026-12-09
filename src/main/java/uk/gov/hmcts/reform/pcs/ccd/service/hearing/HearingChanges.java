package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What an edit changed about a hearing, in the words staff see, for the event's description in History. */
final class HearingChanges {

    private HearingChanges() {
    }

    /** The hearing's details as they stand, by the label staff know each by. */
    static Map<String, String> details(HearingEntity hearing, List<String> noticeRecipients) {
        Map<String, String> details = new LinkedHashMap<>();
        details.put("Date and time", HearingFormat.dateTime(hearing.getHearingDate()));
        details.put("Hearing type", HearingFormat.type(hearing));
        details.put("Wording for hearing notice", HearingFormat.label(hearing.getNoticeWording()));
        details.put("Duration", HearingFormat.duration(hearing));
        details.put(Hearing.NOTES_LABEL, HearingFormat.text(hearing.getNotes()));
        details.put("Hearing notice to be issued", HearingFormat.label(hearing.getIssueNotice()));
        details.put("Without notice", HearingFormat.label(hearing.getIsWithoutNotice()));
        details.put("Additional information", HearingFormat.text(hearing.getAdditionalInformation()));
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
}
