package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

/**
 * Turns the free text Document Intelligence reads off a form into typed values. Every method returns empty rather
 * than guessing when the text does not make sense, so the caseworker is asked to enter that value.
 */
public final class ScanValueParser {

    public static final Pattern POSTCODE = Pattern.compile(
        "\\b([A-Z]{1,2}\\d[A-Z\\d]?)\\s*(\\d[A-Z]{2})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern POSTCODE_SHAPE = Pattern.compile("^[A-Z]{1,2}\\d[A-Z\\d]?\\d[A-Z]{2}$");
    private static final Pattern NOT_ALPHANUMERIC = Pattern.compile("[^A-Z0-9]");
    private static final Pattern PARTY_ADDRESS_LINE = Pattern.compile("^(\\d)#(.*)$", Pattern.DOTALL);
    private static final Pattern AMOUNT = Pattern.compile("(\\d{1,3}(?:,\\d{3})+|\\d+)(\\.\\d{1,2})?");
    private static final Pattern NUMBER = Pattern.compile("\\d[\\d,]*(?:\\.\\d+)?");
    private static final Pattern ORDINAL_SUFFIX = Pattern.compile("(?<=\\d)(st|nd|rd|th)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern NAME_SEPARATOR = Pattern.compile(
        "\\s+and\\s+|\\s+&\\s+|\\s*;\\s*|\\s*\\R\\s*", Pattern.CASE_INSENSITIVE);
    private static final Pattern ORGANISATION_WORD = Pattern.compile(
        "(?i)\\b(ltd|limited|plc|llp|llc|inc|co|company|sons|lettings|estates|properties|holdings|housing"
            + "|association|council|trust|group|services|partnership|bank|society)\\b\\.?");
    private static final Pattern SURNAME_COMMA_FORENAME = Pattern.compile("^([^,\\s]+),\\s*([^,\\s]+)$");
    private static final Pattern TITLE_ONLY = Pattern.compile("(?i)(mr|mrs|ms|miss|mx|dr)\\.?");
    private static final Pattern TITLE = Pattern.compile("^(mr|mrs|ms|miss|mx|dr)\\.?\\s+", Pattern.CASE_INSENSITIVE);

    private static final Pattern TWO_DIGIT_YEAR = Pattern.compile("(\\d{1,2})([/.-])(\\d{1,2})[/.-](\\d{2})");
    private static final int ADDRESS_BOXES = 5;
    public static final String SELECTED = ":selected:";
    public static final String UNSELECTED = ":unselected:";
    private static final Pattern SELECTION_OPTION = Pattern.compile(
        "(:selected:|:unselected:)\\s*(?:[✔✓☑☒xX]\\s+)?(.+?)(?=\\s*:(?:un)?selected:|\\z)", Pattern.DOTALL);
    private static final Pattern PLEASE_SPECIFY = Pattern.compile("(?i)[\\s\\-:(]*please\\s+specify\\)?");
    private static final Pattern OTHER_OPTION = Pattern.compile("(?i)other(?:\\s*[:\\-]\\s*(.*))?");
    private static final Pattern WORD = Pattern.compile("[A-Za-z]+");
    private static final Map<String, String> MONTH_NAMES = monthNames();
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
        dateFormat("d/M/uuuu"),
        dateFormat("d M uuuu"),
        dateFormat("ddMMuuuu"),
        dateFormat("d-M-uuuu"),
        dateFormat("d.M.uuuu"),
        dateFormat("d MMMM uuuu"),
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
        if (isBoxedAddress(text)) {
            return Optional.of(boxedAddress(text));
        }
        return freeTextAddress(text.replace('\t', ' '));
    }

    private static Optional<AddressUK> freeTextAddress(String text) {
        String postcode = null;
        String remainder = text;
        Matcher matcher = POSTCODE.matcher(text);
        String lastMatch = null;
        while (matcher.find()) {
            lastMatch = matcher.group();
            postcode = postcode(matcher.group()).orElse(null);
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

    /**
     * Joins the boxes of an address form, in order, as first line, second line, town or city, county and postcode,
     * one per line and empty when a box is blank, so that {@link #address} can tell which is which.
     */
    public static String addressBoxes(String firstLine, String secondLine, String town, String county,
                                      String postcode) {
        return String.join("\t", nullToEmpty(firstLine), nullToEmpty(secondLine), nullToEmpty(town),
                           nullToEmpty(county), nullToEmpty(postcode));
    }

    private static boolean isBoxedAddress(String text) {
        return text.split("\t", -1).length == ADDRESS_BOXES;
    }

    /**
     * Reads the boxes by position, whichever are blank. A blank first line leaves the second line to stand in for it,
     * which {@link #hasBlankFirstLineBox} lets the caller report.
     */
    private static AddressUK boxedAddress(String text) {
        String[] boxes = text.split("\t", -1);
        boolean firstLineBlank = boxes[0].isBlank();
        String postcode = boxes[ADDRESS_BOXES - 1].trim();
        return AddressUK.builder()
            .addressLine1(firstLineBlank ? blankToNull(boxes[1]) : boxes[0].trim())
            .addressLine2(firstLineBlank ? null : blankToNull(boxes[1]))
            .postTown(blankToNull(boxes[2]))
            .county(blankToNull(boxes[3]))
            .postCode(postcode.isEmpty() ? null : postcode(postcode).orElse(postcode.replaceAll("\\s+", " ")))
            .build();
    }

    /**
     * A postcode as it is written on the post: upper case, one space before the last three characters. Stray spaces,
     * dots and hyphens are dropped, and the letter O and the digit 0 are put right by where each can stand in a
     * postcode: the first character and the last two are letters, and the character before them is a digit. Empty
     * when what is left is not the shape of a postcode.
     */
    public static Optional<String> postcode(String text) {
        if (isBlank(text)) {
            return Optional.empty();
        }
        String compact = NOT_ALPHANUMERIC.matcher(text.toUpperCase(Locale.UK)).replaceAll("");
        int length = compact.length();
        if (length < 5 || length > 7) {
            return Optional.empty();
        }
        char[] chars = compact.toCharArray();
        int outward = length - 3;
        chars[0] = asLetter(chars[0]);
        if (outward == 2) {
            chars[1] = asDigit(chars[1]);
        } else if (outward == 4) {
            chars[1] = asLetter(chars[1]);
            chars[2] = asDigit(chars[2]);
        }
        chars[outward] = asDigit(chars[outward]);
        chars[outward + 1] = asLetter(chars[outward + 1]);
        chars[outward + 2] = asLetter(chars[outward + 2]);
        String fixed = new String(chars);
        return POSTCODE_SHAPE.matcher(fixed).matches()
            ? Optional.of(fixed.substring(0, outward) + " " + fixed.substring(outward)) : Optional.empty();
    }

    /**
     * The postcode as {@link #postcode} puts it, or the text as it was read, with its spacing collapsed, when it is
     * not the shape of a postcode.
     */
    public static String tidyPostcode(String text) {
        return text == null ? "" : postcode(text).orElse(text.trim().replaceAll("\\s+", " "));
    }

    private static char asLetter(char c) {
        return c == '0' ? 'O' : c;
    }

    private static char asDigit(char c) {
        return c == 'O' ? '0' : c;
    }

    /**
     * The address of one party from the address boxes of the form, as one line of the text of a field that reads the
     * addresses of up to three parties: the number of the party's block, then the boxes made by {@link #addressBoxes}.
     */
    public static String partyAddressLine(int block, String boxedAddress) {
        return block + "#" + boxedAddress;
    }

    /**
     * The addresses read by {@link #partyAddressLine}, each against the number of its block.
     */
    public static Map<Integer, AddressUK> partyAddresses(String text) {
        Map<Integer, AddressUK> addresses = new java.util.TreeMap<>();
        if (isBlank(text)) {
            return addresses;
        }
        for (String line : text.split("\\R")) {
            Matcher matcher = PARTY_ADDRESS_LINE.matcher(line);
            if (matcher.matches() && isBoxedAddress(matcher.group(2))) {
                addresses.put(Integer.parseInt(matcher.group(1)), boxedAddress(matcher.group(2)));
            }
        }
        return addresses;
    }

    /**
     * Whether two addresses are the same place once spacing, case and punctuation are ignored: the same lines down to
     * the town, and the same postcode. The county is left out, as it is often written on one and not the other.
     */
    public static boolean sameAddress(AddressUK first, AddressUK second) {
        if (first == null || second == null) {
            return false;
        }
        String firstPostcode = postcode(Objects.toString(first.getPostCode(), "")).orElse(
            squash(first.getPostCode()));
        String secondPostcode = postcode(Objects.toString(second.getPostCode(), "")).orElse(
            squash(second.getPostCode()));
        return !firstPostcode.isEmpty() && firstPostcode.equals(secondPostcode)
            && lines(first).equals(lines(second));
    }

    private static String lines(AddressUK address) {
        return squash(String.join("", Objects.toString(address.getAddressLine1(), ""),
                                  Objects.toString(address.getAddressLine2(), ""),
                                  Objects.toString(address.getAddressLine3(), ""),
                                  Objects.toString(address.getPostTown(), "")));
    }

    private static String squash(String text) {
        return text == null ? "" : text.toLowerCase(Locale.UK).replaceAll("[^a-z0-9]", "");
    }

    /**
     * Whether text reads as one person's name: two to four words of letters, with no word that marks an organisation.
     */
    public static boolean looksLikePersonName(String text) {
        if (isBlank(text) || isNotPerson(text)) {
            return false;
        }
        String[] words = text.trim().split("\\s+");
        return words.length >= 2 && words.length <= 4
            && Arrays.stream(words).allMatch(word -> word.matches("[\\p{L}][\\p{L}'’.-]*"));
    }

    /**
     * Whether the first line box of text from {@link #addressBoxes} is blank.
     */
    public static boolean hasBlankFirstLineBox(String boxedAddress) {
        String[] boxes = boxedAddress.split("\t", -1);
        return boxes.length == ADDRESS_BOXES && boxes[0].isBlank();
    }

    /**
     * Whether the postcode box of text from {@link #addressBoxes} is filled in with something that is not a postcode.
     */
    public static boolean hasInvalidPostcodeBox(String boxedAddress) {
        String[] boxes = boxedAddress.split("\t", -1);
        if (boxes.length != ADDRESS_BOXES) {
            return false;
        }
        String postcode = boxes[ADDRESS_BOXES - 1].trim();
        return !postcode.isEmpty() && postcode(postcode).isEmpty();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s*[\\t\\r\\n]+\\s*", " ");
    }

    private static String blankToNull(String value) {
        return value.isBlank() ? null : value.trim();
    }

    public static Optional<LocalDate> date(String text) {
        return date(text, LocalDate.now(UK_ZONE_ID));
    }

    /**
     * Reads a date. A two-digit year means the latest such year that is not after {@code today}.
     */
    public static Optional<LocalDate> date(String text, LocalDate today) {
        if (isBlank(text)) {
            return Optional.empty();
        }
        String cleaned = ORDINAL_SUFFIX.matcher(text.trim()).replaceAll("")
            .replaceFirst("(?i)^(on|dated)\\s+", "")
            .replaceAll("\\s+", " ");
        cleaned = expandMonthNames(cleaned);

        Matcher twoDigitYear = TWO_DIGIT_YEAR.matcher(cleaned);
        boolean shortYear = twoDigitYear.matches();
        if (shortYear) {
            cleaned = twoDigitYear.group(1) + twoDigitYear.group(2) + twoDigitYear.group(3)
                + twoDigitYear.group(2) + "20" + twoDigitYear.group(4);
        }

        for (DateTimeFormatter format : DATE_FORMATS) {
            try {
                LocalDate date = LocalDate.parse(cleaned, format);
                return Optional.of(shortYear && date.isAfter(today) ? date.minusYears(100) : date);
            } catch (DateTimeParseException e) {
                // try the next format
            }
        }
        return Optional.empty();
    }

    private static String expandMonthNames(String text) {
        Matcher matcher = WORD.matcher(text);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String word = matcher.group().toLowerCase(Locale.UK);
            String month = MONTH_NAMES.get(word);
            matcher.appendReplacement(result, Matcher.quoteReplacement(month == null ? matcher.group() : month));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    public static Optional<BigDecimal> money(String text) {
        if (isBlank(text)) {
            return Optional.empty();
        }
        Matcher numbers = NUMBER.matcher(text);
        if (!numbers.find()) {
            return Optional.empty();
        }
        String number = StringUtils.stripEnd(numbers.group(), ",");
        if (numbers.find()) {
            return Optional.empty();
        }
        Matcher matcher = AMOUNT.matcher(number);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        String whole = matcher.group(1).replace(",", "");
        String pence = matcher.group(2) == null ? "" : matcher.group(2);
        return Optional.of(new BigDecimal(whole + pence).setScale(2, RoundingMode.UNNECESSARY));
    }

    /**
     * Reads a rent frequency from the one option that is ticked. The text is either that option's label ("week",
     * "month", "other: every 4 weeks") or a run of options as Document Intelligence writes them, where only the
     * ones marked selected count. No ticked option, several, or any other text, is not a frequency.
     */
    public static Optional<Frequency> frequency(String text) {
        if (isBlank(text)) {
            return Optional.empty();
        }
        String option = text.trim();
        if (text.contains(SELECTED) || text.contains(UNSELECTED)) {
            List<String> selected = selectedOptions(text);
            if (selected.size() != 1) {
                return Optional.empty();
            }
            option = selected.getFirst();
        }

        option = PLEASE_SPECIFY.matcher(option).replaceAll("").trim();
        String lower = option.toLowerCase(Locale.UK);
        if (lower.matches("week(ly)?")) {
            return Optional.of(new Frequency(RentPaymentFrequency.WEEKLY, null));
        }
        if (lower.matches("fortnight(ly)?")) {
            return Optional.of(new Frequency(RentPaymentFrequency.FORTNIGHTLY, null));
        }
        if (lower.matches("month(ly)?")) {
            return Optional.of(new Frequency(RentPaymentFrequency.MONTHLY, null));
        }
        Matcher other = OTHER_OPTION.matcher(option);
        if (other.matches()) {
            String description = other.group(1) == null || other.group(1).isBlank() ? null : other.group(1).trim();
            return Optional.of(new Frequency(RentPaymentFrequency.OTHER, description));
        }
        return Optional.empty();
    }

    /**
     * The labels that follow a selected mark, in the order they appear, from text such as
     * {@code ":selected: week :unselected: fortnight"}.
     */
    public static List<String> selectedOptions(String text) {
        List<String> selected = new ArrayList<>();
        if (isBlank(text)) {
            return selected;
        }
        Matcher matcher = SELECTION_OPTION.matcher(text);
        while (matcher.find()) {
            if (SELECTED.equals(matcher.group(1))) {
                selected.add(matcher.group(2).trim());
            }
        }
        return selected;
    }

    /**
     * Splits the defendants' names into people, on "and", "&", semicolons and new lines. A fragment that is only a
     * title takes the surname of the next person, and "Surname, Forename" is one person. Text that is not made of
     * people, such as the name of an organisation, is one party and is never split.
     */
    public static List<PersonName> personNames(String text) {
        if (isBlank(text)) {
            return List.of();
        }
        List<String> fragments = Arrays.stream(NAME_SEPARATOR.split(text.trim()))
            .map(String::trim)
            .filter(part -> !part.isEmpty())
            .toList();
        if (fragments.stream().anyMatch(ScanValueParser::isNotPerson)) {
            return List.of(new PersonName(null, text.trim().replaceAll("\\s*\\R\\s*", " ")));
        }

        List<PersonName> names = new ArrayList<>();
        int titleOnly = 0;
        for (String fragment : fragments) {
            if (TITLE_ONLY.matcher(fragment).matches()) {
                titleOnly++;
                continue;
            }
            PersonName name = personName(TITLE.matcher(fragment).replaceFirst("").trim());
            for (int i = 0; i < titleOnly; i++) {
                names.add(new PersonName(null, name.lastName()));
            }
            titleOnly = 0;
            names.add(name);
        }
        return names;
    }

    /**
     * Whether a name reads as an organisation's, by the words such names carry or by having a digit.
     */
    public static boolean looksLikeOrganisation(String name) {
        return name != null && isNotPerson(name);
    }

    private static boolean isNotPerson(String fragment) {
        return ORGANISATION_WORD.matcher(fragment).find() || fragment.chars().anyMatch(Character::isDigit);
    }

    /**
     * One party from the first-name and last-name boxes of a form, kept apart by a tab so that a last name with a
     * space in it, such as "Da Silva", is not split again.
     */
    public static String partyLine(String firstName, String lastName) {
        return nullToEmpty(firstName) + "\t" + nullToEmpty(lastName);
    }

    /**
     * The people in the defendants' text: the lines made by {@link #partyLine} as they were read, or otherwise the
     * names split by {@link #personNames}.
     */
    public static List<PersonName> partyNames(String text) {
        if (isBlank(text) || !text.contains("\t")) {
            return personNames(text);
        }
        return Arrays.stream(text.split("\\R"))
            .map(line -> line.split("\t", -1))
            .filter(parts -> parts.length == 2 && !(parts[0].isBlank() && parts[1].isBlank()))
            .map(parts -> new PersonName(blankToNull(parts[0]), parts[1].trim()))
            .toList();
    }

    private static PersonName personName(String name) {
        Matcher surnameFirst = SURNAME_COMMA_FORENAME.matcher(name);
        if (surnameFirst.matches()) {
            return new PersonName(surnameFirst.group(2), surnameFirst.group(1));
        }
        int lastSpace = name.lastIndexOf(' ');
        return lastSpace < 0
            ? new PersonName(null, name)
            : new PersonName(name.substring(0, lastSpace).trim(), name.substring(lastSpace + 1));
    }

    private static Map<String, String> monthNames() {
        Map<String, String> names = new HashMap<>();
        for (Month month : Month.values()) {
            String full = month.getDisplayName(TextStyle.FULL, Locale.UK);
            names.put(full.toLowerCase(Locale.UK), full);
            names.put(full.substring(0, 3).toLowerCase(Locale.UK), full);
        }
        names.put("sept", "September");
        return Map.copyOf(names);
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
