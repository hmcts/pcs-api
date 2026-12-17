package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingType;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** How a hearing's details read to staff, wherever they are shown. */
public final class HearingFormat {

    public static final String NOT_RECORDED = "Not recorded";

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("d MMMM yyyy 'at' h:mma", Locale.UK);
    private static final DurationFormatter DURATION = new DurationFormatter();

    private HearingFormat() {
    }

    public static String dateTime(LocalDateTime dateTime) {
        return dateTime == null ? NOT_RECORDED : DATE_TIME.format(dateTime);
    }

    /** The hearing's type, or what staff called it when they chose Other. */
    public static String type(HearingEntity hearing) {
        if (hearing.getType() == HearingType.OTHER && StringUtils.isNotBlank(hearing.getOtherHearingType())) {
            return StringUtils.normalizeSpace(hearing.getOtherHearingType());
        }
        return label(hearing.getType());
    }

    public static String duration(HearingEntity hearing) {
        return text(DURATION.format(hearing.getDurationDays(), hearing.getDurationHours(),
            hearing.getDurationMinutes()));
    }

    public static String label(HasLabel value) {
        return value == null ? NOT_RECORDED : value.getLabel();
    }

    public static String text(String value) {
        return StringUtils.defaultIfBlank(value, NOT_RECORDED);
    }
}
