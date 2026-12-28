package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits what was written under question 4.1 of the N119 into the reasons for each ground. A ground's reason starts
 * with the words "Ground" and its number, or its letter A to I for a Welsh estate management ground, as the form's
 * guidance has the claimant write them. Writing before the first ground is not for a ground, and a paragraph that
 * follows a ground's is part of it. Text with no numbered ground is not split.
 */
public final class GroundReasonsReading {

    private static final Pattern PARAGRAPH_BREAK = Pattern.compile("\\R\\s*\\R");
    private static final Pattern NUMBERED_GROUND = Pattern.compile(
        "(?is)^\\s*grounds?\\s+(\\d{1,2}[A-Za-z]{0,3}|[A-I])\\s*[:.\\-–—)]\\s*(.*)$");

    private static final String NUMBER = "(?:\\d{1,2}[A-Za-z]{0,3}|(?-i:[A-I]))\\b";
    private static final String SEPARATOR = "(?:\\s*,\\s*(?:and|or)\\b|\\s*,|\\s+and\\b|\\s+or\\b|\\s*&)"
        + "\\s*(?:grounds?\\b\\s*)?";
    private static final Pattern RELY_ON = Pattern.compile(
        "(?i)\\b(?:rel(?:y|ies|ying)\\s+(?:up)?on)\\s+grounds?\\s+(" + NUMBER + "(?:" + SEPARATOR + NUMBER + ")*)");
    private static final Pattern LIST_SEPARATOR = Pattern.compile("(?i)" + SEPARATOR);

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
     * The numbers or letters of the grounds the text names: the ones that start a paragraph with "Ground" and the
     * ones in a "rely on grounds 8, 10 and 11" sentence, in the order they are first written.
     */
    public static List<String> named(String text) {
        if (StringUtils.isBlank(text)) {
            return List.of();
        }
        Set<String> named = new LinkedHashSet<>();
        split(text).stream().map(Entry::ground).filter(Objects::nonNull).forEach(named::add);
        Matcher sentence = RELY_ON.matcher(text);
        while (sentence.find()) {
            for (String number : LIST_SEPARATOR.split(sentence.group(1).strip())) {
                if (!number.isBlank()) {
                    named.add(number.strip().toUpperCase(Locale.UK));
                }
            }
        }
        return List.copyOf(named);
    }

    /**
     * Whether the text is split into reasons for particular grounds.
     */
    public static boolean isSplit(String text) {
        return split(text).stream().anyMatch(entry -> entry.ground() != null);
    }
}
