package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The fee account number and the reference read from page 6 of the N5, and the text they are shown as. The form
 * prints PBA before the account number, so the number is kept with that prefix whether or not it was written.
 */
public record FeeAccountReading(String accountNumber, String reference) {

    private static final String ACCOUNT = "Account number: ";
    private static final String REFERENCE = "Reference: ";
    private static final Pattern DIGITS = Pattern.compile("\\d+");
    private static final String PREFIX = "PBA";

    public String text() {
        List<String> lines = new ArrayList<>();
        if (StringUtils.isNotBlank(accountNumber)) {
            lines.add(ACCOUNT + accountNumber);
        }
        if (StringUtils.isNotBlank(reference)) {
            lines.add(REFERENCE + reference);
        }
        return String.join("\n", lines);
    }

    public static Optional<FeeAccountReading> read(String text) {
        if (StringUtils.isBlank(text)) {
            return Optional.empty();
        }
        return Optional.of(new FeeAccountReading(line(text, ACCOUNT), line(text, REFERENCE)));
    }

    /**
     * The account number as PBA followed by what was written, upper case and without spaces.
     */
    public static String accountNumber(String written) {
        String compact = StringUtils.deleteWhitespace(StringUtils.defaultString(written)).toUpperCase(Locale.ROOT);
        return DIGITS.matcher(compact).matches() ? PREFIX + compact : compact;
    }

    private static String line(String text, String label) {
        return text.lines()
            .filter(line -> line.startsWith(label))
            .map(line -> StringUtils.trimToNull(line.substring(label.length())))
            .findFirst()
            .orElse(null);
    }
}
