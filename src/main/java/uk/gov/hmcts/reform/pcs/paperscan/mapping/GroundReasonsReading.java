package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits what was written under question 4.1 of the N119 into the reasons for each ground. A ground's reason starts
 * with the words "Ground" and its number, as the form's guidance has the claimant write them. Writing before the
 * first ground is not for a ground, and a paragraph that follows a ground's is part of it. Text with no numbered
 * ground is not split.
 */
public final class GroundReasonsReading {

    private static final Pattern PARAGRAPH_BREAK = Pattern.compile("\\R\\s*\\R");
    private static final Pattern NUMBERED_GROUND = Pattern.compile(
        "(?is)^\\s*grounds?\\s+(\\d{1,2}[A-Za-z]{0,3})\\s*[:.\\-–—)]\\s*(.*)$");

    /**
     * A reason and the number of the ground it is for, as written, or a null number for writing that is not for
     * one ground.
     */
    public record Entry(String ground, String reason) {
    }

    private GroundReasonsReading() {
    }

    public static List<Entry> split(String text) {
        if (StringUtils.isBlank(text)) {
            return List.of();
        }
        List<String> numbers = new ArrayList<>();
        List<StringBuilder> reasons = new ArrayList<>();
        for (String paragraph : PARAGRAPH_BREAK.split(text.strip())) {
            Matcher ground = NUMBERED_GROUND.matcher(paragraph);
            if (ground.matches()) {
                numbers.add(ground.group(1).toUpperCase(Locale.UK));
                reasons.add(new StringBuilder(ground.group(2).strip()));
            } else if (reasons.isEmpty() || numbers.getLast() == null) {
                if (reasons.isEmpty()) {
                    numbers.add(null);
                    reasons.add(new StringBuilder(paragraph.strip()));
                } else {
                    reasons.getLast().append("\n\n").append(paragraph.strip());
                }
            } else {
                reasons.getLast().append("\n\n").append(paragraph.strip());
            }
        }
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < numbers.size(); i++) {
            entries.add(new Entry(numbers.get(i), reasons.get(i).toString()));
        }
        return entries;
    }

    /**
     * Whether the text is split into reasons for particular grounds.
     */
    public static boolean isSplit(String text) {
        return split(text).stream().anyMatch(entry -> entry.ground() != null);
    }
}
