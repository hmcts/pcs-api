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

    // A Welsh noun stays singular after a number, e.g. "2 awr 15 munud"
    public String formatWelsh(Integer days, Integer hours, Integer minutes) {
        List<String> durationParts = new ArrayList<>();

        if (days != null && days > 0) {
            durationParts.add(days + " diwrnod");
        }
        if (hours != null && hours > 0) {
            durationParts.add(hours + " awr");
        }
        if (minutes != null && minutes > 0) {
            durationParts.add(minutes + " munud");
        }

        return String.join(" ", durationParts);
    }

    private String buildDurationLabel(int value, String label) {
        String suffix = value == 1 ? "" : "s";
        return value + " " + label + suffix;
    }

}
