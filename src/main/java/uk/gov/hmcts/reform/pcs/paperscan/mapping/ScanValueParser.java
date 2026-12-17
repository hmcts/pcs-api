package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the free text Document Intelligence reads off a form into typed values. Every method returns empty rather
 * than guessing when the text does not make sense, so the caseworker is asked to enter that value.
 */
public final class ScanValueParser {

    private static final Pattern POSTCODE = Pattern.compile(
        "\\b([A-Z]{1,2}\\d[A-Z\\d]?)\\s*(\\d[A-Z]{2})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern AMOUNT = Pattern.compile("(\\d{1,3}(?:,\\d{3})+|\\d+)(\\.\\d{1,2})?");
    private static final Pattern ORDINAL_SUFFIX = Pattern.compile("(?<=\\d)(st|nd|rd|th)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern NAME_SEPARATOR = Pattern.compile("\\s+and\\s+|\\s*&\\s*|\\s*;\\s*|\\s*\\R\\s*",
                                                                  Pattern.CASE_INSENSITIVE);
    private static final Pattern TITLE = Pattern.compile("^(mr|mrs|ms|miss|mx|dr)\\.?\\s+", Pattern.CASE_INSENSITIVE);

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
        dateFormat("d/M/uuuu"),
        dateFormat("d/M/uu"),
        dateFormat("d-M-uuuu"),
        dateFormat("d.M.uuuu"),
        dateFormat("d MMMM uuuu"),
        dateFormat("d MMM uuuu"),
        dateFormat("MMMM d, uuuu"),
        dateFormat("uuuu-M-d")
    );

    public record PersonName(String firstName, String lastName) {
    }

    public record Frequency(RentPaymentFrequency frequency, String otherDescription) {
    }

    private ScanValueParser() {
    }

    public static Optional<AddressUK> address(String text) {
        if (isBlank(text)) {
            return Optional.empty();
        }

        String postcode = null;
        String remainder = text;
        Matcher matcher = POSTCODE.matcher(text);
        String lastMatch = null;
        while (matcher.find()) {
            lastMatch = matcher.group();
            postcode = (matcher.group(1) + " " + matcher.group(2)).toUpperCase(Locale.UK);
        }
        if (lastMatch != null) {
            remainder = text.substring(0, text.lastIndexOf(lastMatch)) + text.substring(
                text.lastIndexOf(lastMatch) + lastMatch.length());
        }

        List<String> lines = Arrays.stream(remainder.split("[\\r\\n,]+"))
            .map(String::trim)
            .filter(line -> !line.isEmpty())
            .toList();
        if (lines.isEmpty()) {
            return Optional.empty();
        }

        AddressUK.AddressUKBuilder address = AddressUK.builder().addressLine1(lines.getFirst()).postCode(postcode);
        if (lines.size() >= 2) {
            address.postTown(lines.getLast());
        }
        if (lines.size() >= 3) {
            address.addressLine2(String.join(", ", lines.subList(1, lines.size() - 1)));
        }
        return Optional.of(address.build());
    }

    public static Optional<LocalDate> date(String text) {
        if (isBlank(text)) {
            return Optional.empty();
        }
        String cleaned = ORDINAL_SUFFIX.matcher(text.trim()).replaceAll("")
            .replaceFirst("(?i)^(on|dated)\\s+", "")
            .replaceAll("\\s+", " ");
        for (DateTimeFormatter format : DATE_FORMATS) {
            try {
                return Optional.of(LocalDate.parse(cleaned, format));
            } catch (DateTimeParseException e) {
                // try the next format
            }
        }
        return Optional.empty();
    }

    public static Optional<BigDecimal> money(String text) {
        if (isBlank(text)) {
            return Optional.empty();
        }
        Matcher matcher = AMOUNT.matcher(text);
        if (!matcher.find()) {
            return Optional.empty();
        }
        String whole = matcher.group(1).replace(",", "");
        String pence = matcher.group(2) == null ? "" : matcher.group(2);
        return Optional.of(new BigDecimal(whole + pence).setScale(2, RoundingMode.UNNECESSARY));
    }

    public static Optional<Frequency> frequency(String text) {
        if (isBlank(text)) {
            return Optional.empty();
        }
        String lower = text.toLowerCase(Locale.UK);
        boolean multiple = lower.matches(".*\\b(\\d+|two|four|eight)\\s*-?\\s*(week|month)ly?.*")
            || lower.matches(".*\\bevery\\s+(\\d+|two|four|eight)\\b.*");
        if (!multiple) {
            if (lower.contains("fortnight")) {
                return Optional.of(new Frequency(RentPaymentFrequency.FORTNIGHTLY, null));
            }
            if (lower.contains("week")) {
                return Optional.of(new Frequency(RentPaymentFrequency.WEEKLY, null));
            }
            if (lower.contains("month")) {
                return Optional.of(new Frequency(RentPaymentFrequency.MONTHLY, null));
            }
        }
        return Optional.of(new Frequency(RentPaymentFrequency.OTHER, text.trim()));
    }

    public static List<PersonName> personNames(String text) {
        if (isBlank(text)) {
            return List.of();
        }
        List<PersonName> names = new ArrayList<>();
        for (String part : NAME_SEPARATOR.split(text.trim())) {
            String name = TITLE.matcher(part.trim()).replaceFirst("").trim();
            if (name.isEmpty()) {
                continue;
            }
            int lastSpace = name.lastIndexOf(' ');
            names.add(lastSpace < 0
                          ? new PersonName(null, name)
                          : new PersonName(name.substring(0, lastSpace).trim(), name.substring(lastSpace + 1)));
        }
        return names;
    }

    public static Optional<String> text(String text) {
        return isBlank(text) ? Optional.empty() : Optional.of(text.trim().replaceAll("\\s*\\R\\s*", " "));
    }

    private static DateTimeFormatter dateFormat(String pattern) {
        return new DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern(pattern)
            .toFormatter(Locale.UK)
            .withResolverStyle(ResolverStyle.STRICT);
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
