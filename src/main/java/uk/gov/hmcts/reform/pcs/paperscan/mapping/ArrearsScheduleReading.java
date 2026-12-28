package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The schedule of rent arrears attached to the claim, as the rows of its table, and the text it is shown as: one tab
 * separated line for each row, holding the date, the description, the amount due, the amount paid and the balance. A
 * date that is not a real date, and an amount that cannot be read, are left as they were read or empty.
 */
public record ArrearsScheduleReading(List<Row> rows) {

    private static final String SEPARATOR = "\t";
    private static final int COLUMNS = 5;

    public record Row(LocalDate date, String dateText, String description, BigDecimal due, BigDecimal paid,
                      BigDecimal balance) {
    }

    public String text() {
        return rows.stream()
            .map(row -> String.join(SEPARATOR,
                                    row.date() != null ? row.date().toString()
                                        : StringUtils.defaultString(row.dateText()),
                                    StringUtils.defaultString(row.description()),
                                    amount(row.due()), amount(row.paid()), amount(row.balance())))
            .collect(Collectors.joining("\n"));
    }

    public static Optional<ArrearsScheduleReading> read(String text) {
        if (StringUtils.isBlank(text)) {
            return Optional.empty();
        }
        List<Row> rows = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String[] cells = line.split(SEPARATOR, -1);
            if (cells.length != COLUMNS) {
                continue;
            }
            LocalDate date = date(cells[0]);
            rows.add(new Row(date, date == null ? StringUtils.trimToNull(cells[0]) : null,
                             StringUtils.trimToNull(cells[1]), money(cells[2]), money(cells[3]), money(cells[4])));
        }
        return rows.isEmpty() ? Optional.empty() : Optional.of(new ArrearsScheduleReading(rows));
    }

    /**
     * What the arrears were once the last row was posted: its balance, or when that cannot be read, what the rows
     * add up to if every one of them can be read.
     */
    public Optional<BigDecimal> closingBalance() {
        if (rows.getLast().balance() != null) {
            return Optional.of(rows.getLast().balance());
        }
        boolean readable = rows.stream().allMatch(row -> row.due() != null || row.paid() != null);
        return readable ? Optional.of(totalDue().subtract(totalPaid())) : Optional.empty();
    }

    /**
     * Whether every balance is what the rows before it add up to, which is how a misread amount shows.
     */
    public boolean addsUp() {
        BigDecimal running = BigDecimal.ZERO;
        for (Row row : rows) {
            running = running.add(zero(row.due())).subtract(zero(row.paid()));
            if (row.balance() == null || row.balance().compareTo(running) != 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether every row has a real date and none is earlier than the one before it.
     */
    public boolean inDateOrder() {
        LocalDate previous = null;
        for (Row row : rows) {
            if (row.date() == null || previous != null && row.date().isBefore(previous)) {
                return false;
            }
            previous = row.date();
        }
        return true;
    }

    public BigDecimal totalDue() {
        return rows.stream().map(Row::due).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal totalPaid() {
        return rows.stream().map(Row::paid).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public Optional<LocalDate> firstDate() {
        return rows.stream().map(Row::date).filter(Objects::nonNull).min(LocalDate::compareTo);
    }

    public Optional<LocalDate> lastDate() {
        return rows.stream().map(Row::date).filter(Objects::nonNull).max(LocalDate::compareTo);
    }

    /**
     * What the arrears were on a day: the balance after the last row dated on or before it.
     */
    public Optional<BigDecimal> balanceOn(LocalDate day) {
        BigDecimal balance = null;
        for (Row row : rows) {
            if (row.date() != null && !row.date().isAfter(day) && row.balance() != null) {
                balance = row.balance();
            }
        }
        return Optional.ofNullable(balance);
    }

    private static BigDecimal zero(BigDecimal amount) {
        return amount == null ? BigDecimal.ZERO : amount;
    }

    private static String amount(BigDecimal amount) {
        return amount == null ? "" : amount.toPlainString();
    }

    private static BigDecimal money(String text) {
        boolean negative = text.trim().startsWith("-");
        return ScanValueParser.money(text).map(amount -> negative ? amount.negate() : amount).orElse(null);
    }

    private static LocalDate date(String text) {
        try {
            return StringUtils.isBlank(text) ? null : LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
