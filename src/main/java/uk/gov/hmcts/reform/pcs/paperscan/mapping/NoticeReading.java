package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import lombok.Getter;
import org.apache.commons.lang3.StringUtils;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * What was read from question 6 of the N119, the notice served and the day it was served, and the text it is shown
 * as: one "Label: value" line for each part that was read.
 */
public record NoticeReading(Type type, String otherText, LocalDate dateServed) {

    private static final String NOTICE = "Notice: ";
    private static final String OTHER = "Other: ";
    private static final String SERVED = "Served: ";

    /**
     * The notices the question lists, by the words printed beside the boxes on the England and Wales forms.
     */
    @Getter
    public enum Type {
        NOTICE_TO_QUIT("Notice to quit", "notice to quit"),
        BREACH("Notice of breach of lease", "notice of breach of lease",
            "notice of breach of occupation contract lease"),
        NOTICE_SEEKING_POSSESSION("Notice seeking possession", "notice seeking possession"),
        DEMOTION("Notice seeking a demotion order", "notice seeking a demotion order"),
        PROHIBITED_CONDUCT("Notice seeking a prohibited conduct standard contract order",
            "notice seeking a prohibited conduct standard contract order"),
        OTHER("Other", "other please specify", "other");

        private final String displayName;
        private final List<String> labels;

        Type(String displayName, String... labels) {
            this.displayName = displayName;
            this.labels = List.of(labels);
        }

        public static Optional<Type> fromDisplayName(String displayName) {
            return Arrays.stream(values()).filter(type -> type.displayName.equals(displayName)).findFirst();
        }
    }

    public String text() {
        List<String> lines = new ArrayList<>();
        add(lines, NOTICE, type == null ? null : type.getDisplayName());
        add(lines, OTHER, otherText);
        add(lines, SERVED, dateServed == null ? null : dateServed.toString());
        return String.join("\n", lines);
    }

    public static Optional<NoticeReading> read(String text) {
        if (StringUtils.isBlank(text)) {
            return Optional.empty();
        }
        NoticeReading reading = new NoticeReading(
            Type.fromDisplayName(line(text, NOTICE)).orElse(null), line(text, OTHER), date(line(text, SERVED)));
        return reading.type() == null && reading.dateServed() == null ? Optional.empty() : Optional.of(reading);
    }

    private static void add(List<String> lines, String label, String value) {
        if (StringUtils.isNotBlank(value)) {
            lines.add(label + value.replaceAll("\\s+", " ").strip());
        }
    }

    private static String line(String text, String label) {
        return text.lines()
            .filter(line -> line.startsWith(label))
            .map(line -> StringUtils.trimToNull(line.substring(label.length())))
            .findFirst()
            .orElse(null);
    }

    private static LocalDate date(String value) {
        try {
            return value == null ? null : LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
