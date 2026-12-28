package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Cell;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Table;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ArrearsScheduleReading.Row;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Finds the schedule of rent arrears among the tables of a scan, which is the one whose header names a date, a
 * balance and an amount due or paid, and reads its rows.
 */
final class ArrearsScheduleTable {

    private static final int HEADER_ROWS_TO_TRY = 3;
    private static final Pattern CREDIT = Pattern.compile(
        "(?is)^[^\\d]*[-−–‒][^\\d]*\\d.*|^[£\\s]*\\(.*\\d.*\\)\\s*$|.*\\d\\s*CR\\.?\\s*$");
    private static final Pattern LEADING_JUNK = Pattern.compile("^[^\\d£-]+");

    enum Column { DATE, DESCRIPTION, DUE, PAID, BALANCE }

    /**
     * A table read as a schedule, with the table it came from, the tables of the following pages that continue it,
     * and whether it could be read cleanly.
     */
    record Found(Table table, List<Table> continuations, ArrearsScheduleReading reading, boolean needsChecking,
                 int page, int headerRow) {
    }

    private record Header(int row, Map<Column, Integer> columns) {
    }

    private record Rows(List<Row> rows, boolean unreadable) {
    }

    private ArrearsScheduleTable() {
    }

    /**
     * The longest schedule among the tables, with the rows of the tables that continue it on the following pages.
     */
    static Optional<Found> find(List<Table> tables) {
        Set<Integer> continued = new HashSet<>();
        List<Found> schedules = new ArrayList<>();
        for (int index = 0; index < tables.size(); index++) {
            if (continued.contains(index)) {
                continue;
            }
            Table table = tables.get(index);
            Optional<Header> header = header(table);
            if (header.isEmpty()) {
                continue;
            }
            Rows rows = rows(table, header.get().row() + 1, header.get().columns());
            if (!rows.rows().isEmpty()) {
                schedules.add(withContinuations(tables, index, header.get(), rows, continued));
            }
        }
        return schedules.stream().max(Comparator.comparingInt(found -> found.reading().rows().size()));
    }

    /**
     * Appends the rows of the tables on the pages after the schedule that have its number of columns, which either
     * repeat its header or carry rows alone and are then read with the columns of its header.
     */
    private static Found withContinuations(List<Table> tables, int index, Header header, Rows first,
                                           Set<Integer> continued) {
        Table table = tables.get(index);
        List<Row> rows = new ArrayList<>(first.rows());
        List<Table> continuations = new ArrayList<>();
        boolean unreadable = first.unreadable();
        int lastPage = lastPage(table);
        for (int next = index + 1; next < tables.size(); next++) {
            Table candidate = tables.get(next);
            if (!isOnPage(candidate, lastPage + 1)
                || !Objects.equals(candidate.columnCount(), table.columnCount())) {
                continue;
            }
            Optional<Header> repeated = header(candidate);
            Rows more = rows(candidate, repeated.map(found -> found.row() + 1).orElse(0),
                             repeated.map(Header::columns).orElse(header.columns()));
            if (more.rows().isEmpty()) {
                continue;
            }
            rows.addAll(more.rows());
            unreadable |= more.unreadable();
            continuations.add(candidate);
            continued.add(next);
            lastPage = lastPage(candidate);
        }
        ArrearsScheduleReading reading = new ArrearsScheduleReading(rows);
        boolean consistent = reading.addsUp() && reading.inDateOrder();
        return new Found(table, List.copyOf(continuations), reading, unreadable || !consistent,
                         table.boundingRegions().getFirst().pageNumber(), header.row());
    }

    private static boolean isOnPage(Table table, int page) {
        return table.cells() != null && table.rowCount() != null && table.boundingRegions() != null
            && !table.boundingRegions().isEmpty() && Objects.equals(table.boundingRegions().getFirst().pageNumber(),
                                                                    page);
    }

    private static int lastPage(Table table) {
        Integer page = table.boundingRegions().getLast().pageNumber();
        return page == null ? table.boundingRegions().getFirst().pageNumber() : page;
    }

    private static Optional<Header> header(Table table) {
        if (table.cells() == null || table.rowCount() == null || table.boundingRegions() == null
            || table.boundingRegions().isEmpty() || table.boundingRegions().getFirst().pageNumber() == null) {
            return Optional.empty();
        }
        for (int headerRow = 0; headerRow < Math.min(HEADER_ROWS_TO_TRY, table.rowCount()); headerRow++) {
            Map<Column, Integer> columns = columns(table, headerRow);
            if (columns.containsKey(Column.DATE) && columns.containsKey(Column.BALANCE)
                && (columns.containsKey(Column.DUE) || columns.containsKey(Column.PAID))) {
                return Optional.of(new Header(headerRow, columns));
            }
        }
        return Optional.empty();
    }

    private static Map<Column, Integer> columns(Table table, int row) {
        Map<Column, Integer> columns = new HashMap<>();
        table.cells().stream().filter(cell -> cell.rowIndex() == row).forEach(cell -> {
            String header = ScanFieldMapper.normalise(StringUtils.defaultString(cell.content()));
            Column column = column(header);
            if (column != null) {
                columns.putIfAbsent(column, cell.columnIndex());
            }
        });
        return columns;
    }

    private static Column column(String header) {
        if (header.contains("balance") || header.contains("arrears")) {
            return Column.BALANCE;
        }
        if (header.contains("date")) {
            return Column.DATE;
        }
        if (header.contains("paid") || header.contains("payment") || header.contains("credit")) {
            return Column.PAID;
        }
        if (header.contains("due") || header.contains("charge") || header.contains("debit")) {
            return Column.DUE;
        }
        if (header.contains("description") || header.contains("details") || header.contains("particulars")) {
            return Column.DESCRIPTION;
        }
        return null;
    }

    private static Rows rows(Table table, int firstRow, Map<Column, Integer> columns) {
        Map<Integer, Map<Integer, Cell>> grid = new HashMap<>();
        table.cells().stream().filter(cell -> cell.rowIndex() >= firstRow)
            .forEach(cell -> grid.computeIfAbsent(cell.rowIndex(), key -> new HashMap<>())
                .put(cell.columnIndex(), cell));

        List<Row> rows = new ArrayList<>();
        boolean unreadable = false;
        for (int index = firstRow; index < table.rowCount(); index++) {
            Map<Integer, Cell> cells = grid.getOrDefault(index, Map.of());
            String date = content(cells, columns.get(Column.DATE));
            String description = content(cells, columns.get(Column.DESCRIPTION));
            Amount due = amount(content(cells, columns.get(Column.DUE)));
            Amount paid = amount(content(cells, columns.get(Column.PAID)));
            Amount balance = amount(content(cells, columns.get(Column.BALANCE)));
            boolean empty = StringUtils.isAllBlank(date, description) && due.blank() && paid.blank()
                && balance.blank();
            if (empty || ScanFieldMapper.normalise(StringUtils.defaultString(description)).startsWith("total")) {
                continue;
            }
            unreadable |= due.unreadable() || paid.unreadable() || balance.unreadable();
            rows.add(new Row(ScanValueParser.date(date).orElse(null), date, description, due.value(), paid.value(),
                             balance.value()));
        }
        return new Rows(rows, unreadable);
    }

    private static String content(Map<Integer, Cell> cells, Integer column) {
        Cell cell = column == null ? null : cells.get(column);
        return cell == null || cell.content() == null ? null
            : StringUtils.trimToNull(cell.content().replaceAll("\\s*\\R\\s*|\\t", " "));
    }

    /**
     * An amount as a cell holds it: pounds with optional thousands commas, and perhaps a stray mark in front. An
     * amount in credit, written with a minus sign, in brackets or followed by CR, is negative. A cell holding only a
     * selection mark is empty.
     */
    private static Amount amount(String content) {
        if (StringUtils.isBlank(content) || content.contains(ScanValueParser.SELECTED)
            || content.contains(ScanValueParser.UNSELECTED)) {
            return new Amount(null, false, true);
        }
        String cleaned = LEADING_JUNK.matcher(content.replace("£", "").trim()).replaceFirst("");
        Optional<BigDecimal> value = ScanValueParser.money(cleaned);
        return new Amount(value.map(amount -> isCredit(content) ? amount.negate() : amount).orElse(null),
                          value.isEmpty(), false);
    }

    private static boolean isCredit(String content) {
        return CREDIT.matcher(content.trim()).matches();
    }

    private record Amount(BigDecimal value, boolean unreadable, boolean blank) {
    }
}
