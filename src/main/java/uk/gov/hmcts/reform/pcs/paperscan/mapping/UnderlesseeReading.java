package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What was read from question 9 of the N119: whether there is an underlessee or mortgagee entitled to claim relief
 * against forfeiture and, if there is, their name and address as the five boxes of the form, made by
 * {@link ScanValueParser#addressBoxes}. The text is one "Label: value" line for each part that was read.
 */
public record UnderlesseeReading(Boolean present, String name, String addressBoxes) {

    private static final String PRESENT = "Underlessee or mortgagee: ";
    private static final String NAME = "Name: ";
    private static final String ADDRESS = "Address: ";
    private static final String YES = "Yes";
    private static final String NO = "No";

    public String text() {
        List<String> lines = new ArrayList<>();
        add(lines, PRESENT, present == null ? null : present ? YES : NO);
        add(lines, NAME, name);
        add(lines, ADDRESS, hasAddress() ? addressBoxes : null);
        return String.join("\n", lines);
    }

    public boolean hasAddress() {
        return addressBoxes != null && !addressBoxes.replace("\t", "").isBlank();
    }

    public static Optional<UnderlesseeReading> read(String text) {
        if (StringUtils.isBlank(text)) {
            return Optional.empty();
        }
        String present = line(text, PRESENT);
        return Optional.of(new UnderlesseeReading(present == null ? null : YES.equals(present), line(text, NAME),
                                                  line(text, ADDRESS)));
    }

    private static void add(List<String> lines, String label, String value) {
        if (StringUtils.isNotBlank(value)) {
            lines.add(label + (ADDRESS.equals(label) ? value : value.replaceAll("\\s+", " ").strip()));
        }
    }

    private static String line(String text, String label) {
        return text.lines()
            .filter(line -> line.startsWith(label))
            .map(line -> line.substring(label.length()))
            .map(value -> ADDRESS.equals(label) ? value : StringUtils.trimToNull(value))
            .filter(value -> value != null && !value.isBlank())
            .findFirst()
            .orElse(null);
    }
}
