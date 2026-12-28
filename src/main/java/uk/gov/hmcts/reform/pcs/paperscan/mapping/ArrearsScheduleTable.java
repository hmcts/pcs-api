package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Cell;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Table;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ArrearsScheduleReading.Row;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Finds the schedule of rent arrears among the tables of a scan, which is the one whose header names a date, a
 * balance and an amount due or paid, and reads its rows.
 */
final class ArrearsScheduleTable {

    private static final int HEADER_ROWS_TO_TRY = 3;
    private static final Pattern LEADING_JUNK = Pattern.compile("^[^\\d£-]+");

    enum Column { DATE, DESCRIPTION, DUE, PAID, BALANCE }

    /**
     * A table read as a schedule, with the table it came from and whether it could be read cleanly.
     */
    record Found(Table table, ArrearsScheduleReading reading, boolean needsChecking, int page, int headerRow) {
    }

    private ArrearsScheduleTable() {
    }

    static Optional<Found> find(List<Table> tables) {
        return tables.stream()
            .map(ArrearsScheduleTable::read)
            .flatMap(Optional::stream)
            .max(Comparator.comparingInt(found -> found.reading().rows().size()));
    }

    private static Optional<Found> read(Table table) {
        if (table.cells() == null || table.rowCount() == null || table.boundingRegions() == null
            || table.boundingRegions().isEmpty()) {
            return Optional.empty();
        }
        for (int headerRow = 0; headerRow < Math.min(HEADER_ROWS_TO_TRY, table.rowCount()); headerRow++) {
            Map<Column, Integer> columns = columns(table, headerRow);
            if (columns.containsKey(Column.DATE) && columns.containsKey(Column.BALANCE)
                && (columns.containsKey(Column.DUE) || columns.containsKey(Column.PAID))) {
                return rows(table, headerRow, columns);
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

    private static Optional<Found> rows(Table table, int headerRow, Map<Column, Integer> columns) {
        Map<Integer, Map<Integer, Cell>> grid = new HashMap<>();
        table.cells().stream().filter(cell -> cell.rowIndex() > headerRow)
            .forEach(cell -> grid.computeIfAbsent(cell.rowIndex(), key -> new HashMap<>())
                .put(cell.columnIndex(), cell));

        List<Row> rows = new ArrayList<>();
        boolean needsChecking = false;
        for (int index = headerRow + 1; index < table.rowCount(); index++) {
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
            needsChecking |= due.unreadable() || paid.unreadable() || balance.unreadable();
            rows.add(new Row(ScanValueParser.date(date).orElse(null), date, description, due.value(), paid.value(),
                             balance.value()));
        }
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        ArrearsScheduleReading reading = new ArrearsScheduleReading(rows);
        boolean consistent = reading.addsUp() && reading.inDateOrder();
        return Optional.of(new Found(table, reading, needsChecking || !consistent,
                                     table.boundingRegions().getFirst().pageNumber(), headerRow));
    }

    private static String content(Map<Integer, Cell> cells, Integer column) {
        Cell cell = column == null ? null : cells.get(column);
        return cell == null || cell.content() == null ? null
            : StringUtils.trimToNull(cell.content().replaceAll("\\s*\\R\\s*", " "));
    }

    /**
     * An amount as a cell holds it: pounds with optional thousands commas, and perhaps a stray mark in front. A cell
     * holding only a selection mark is empty.
     */
    private static Amount amount(String content) {
        if (StringUtils.isBlank(content) || content.contains(ScanValueParser.SELECTED)
            || content.contains(ScanValueParser.UNSELECTED)) {
            return new Amount(null, false, true);
        }
        String cleaned = LEADING_JUNK.matcher(content.replace("£", "").trim()).replaceFirst("");
        Optional<BigDecimal> value = ScanValueParser.money(cleaned);
        return new Amount(value.orElse(null), value.isEmpty(), false);
    }

    private record Amount(BigDecimal value, boolean unreadable, boolean blank) {
    }
}
