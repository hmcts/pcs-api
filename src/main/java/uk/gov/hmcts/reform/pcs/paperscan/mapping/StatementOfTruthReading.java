package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What was read from the statement of truth on page 7 of the N5, and the text it is shown as: one "Label: value"
 * line for each part that was read.
 */
public record StatementOfTruthReading(N5Statement statement, N5Signer signer, String fullName, String position,
                                      String firmName, LocalDate dateSigned) {

    private static final String STATEMENT = "Statement: ";
    private static final String SIGNED_BY = "Signed by: ";
    private static final String FULL_NAME = "Full name: ";
    private static final String POSITION = "Position or office held: ";
    private static final String FIRM = "Firm: ";
    private static final String DATE = "Date signed: ";

    public String text() {
        List<String> lines = new ArrayList<>();
        add(lines, STATEMENT, statement == null ? null : statement.getDisplayName());
        add(lines, SIGNED_BY, signer == null ? null : signer.getDisplayName());
        add(lines, FULL_NAME, fullName);
        add(lines, POSITION, position);
        add(lines, FIRM, firmName);
        add(lines, DATE, dateSigned == null ? null : dateSigned.toString());
        return String.join("\n", lines);
    }

    public static Optional<StatementOfTruthReading> read(String text) {
        if (StringUtils.isBlank(text)) {
            return Optional.empty();
        }
        return Optional.of(new StatementOfTruthReading(
            N5Statement.fromDisplayName(line(text, STATEMENT)).orElse(null),
            N5Signer.fromDisplayName(line(text, SIGNED_BY)).orElse(null),
            line(text, FULL_NAME), line(text, POSITION), line(text, FIRM), date(line(text, DATE))));
    }

    private static void add(List<String> lines, String label, String value) {
        if (StringUtils.isNotBlank(value)) {
            lines.add(label + value.trim());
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
