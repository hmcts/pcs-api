package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class DurationFormatter {

    public String format(Integer days, Integer hours, Integer minutes) {
        List<String> durationParts = new ArrayList<>();

        if (days != null && days > 0) {
            durationParts.add(buildDurationLabel(days, "day"));
        }
        if (hours != null && hours > 0) {
            durationParts.add(buildDurationLabel(hours, "hour"));
        }
        if (minutes != null && minutes > 0) {
            durationParts.add(buildDurationLabel(minutes, "minute"));
        }

        return String.join(" ", durationParts);
    }

    // Welsh Language Unit wording, e.g. "1 awr 15 munudau", "2 oriau"
    public String formatWelsh(Integer days, Integer hours, Integer minutes) {
        List<String> durationParts = new ArrayList<>();

        if (days != null && days > 0) {
            durationParts.add(buildWelshDurationLabel(days, "diwrnod", "dyddiau"));
        }
        if (hours != null && hours > 0) {
            durationParts.add(buildWelshDurationLabel(hours, "awr", "oriau"));
        }
        if (minutes != null && minutes > 0) {
            durationParts.add(buildWelshDurationLabel(minutes, "munud", "munudau"));
        }

        return String.join(" ", durationParts);
    }

    private String buildDurationLabel(int value, String label) {
        String suffix = value == 1 ? "" : "s";
        return value + " " + label + suffix;
    }

    private String buildWelshDurationLabel(int value, String singular, String plural) {
        return value + " " + (value == 1 ? singular : plural);
    }

}
