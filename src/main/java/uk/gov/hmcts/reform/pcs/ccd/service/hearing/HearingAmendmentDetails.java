package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingAmendmentEntity.Change;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** A hearing's details as staff see them, so an amendment can record what it changed. */
public final class HearingAmendmentDetails {

    static final String NOT_RECORDED = "Not recorded";
    private static final DateTimeFormatter DATE_TIME_FORMAT
        = DateTimeFormatter.ofPattern("d MMMM yyyy 'at' h:mma", Locale.UK);
    private static final DurationFormatter DURATION_FORMATTER = new DurationFormatter();

    private HearingAmendmentDetails() {
    }

    public static Map<String, String> of(HearingEntity hearing) {
        Map<String, String> details = new LinkedHashMap<>();
        details.put("Date and time", hearing.getHearingDate() == null ? NOT_RECORDED
            : DATE_TIME_FORMAT.format(hearing.getHearingDate()));
        details.put("Hearing type", hearingType(hearing));
        details.put("Wording for hearing notice", label(hearing.getNoticeWording()));
        details.put("Duration", orNotRecorded(DURATION_FORMATTER.format(
            hearing.getDurationDays(), hearing.getDurationHours(), hearing.getDurationMinutes())));
        details.put(Hearing.NOTES_LABEL, orNotRecorded(hearing.getNotes()));
        details.put("Hearing notice to be issued", label(hearing.getIssueNotice()));
        details.put("Without notice", label(hearing.getIsWithoutNotice()));
        details.put("Additional information", orNotRecorded(hearing.getAdditionalInformation()));
        return details;
    }

    public static List<Change> changes(Map<String, String> before, Map<String, String> after) {
        List<Change> changes = new ArrayList<>();
        after.forEach((field, value) -> {
            if (!Objects.equals(before.get(field), value)) {
                changes.add(new Change(field, before.get(field), value));
            }
        });
        return changes;
    }

    private static String hearingType(HearingEntity hearing) {
        if (hearing.getType() == HearingType.OTHER && StringUtils.isNotBlank(hearing.getOtherHearingType())) {
            return StringUtils.normalizeSpace(hearing.getOtherHearingType());
        }
        return label(hearing.getType());
    }

    private static String label(HasLabel value) {
        return value == null ? NOT_RECORDED : value.getLabel();
    }

    private static String orNotRecorded(String value) {
        return StringUtils.isBlank(value) ? NOT_RECORDED : value;
    }
}
