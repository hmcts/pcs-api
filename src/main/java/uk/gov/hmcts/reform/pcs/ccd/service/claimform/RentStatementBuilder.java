package uk.gov.hmcts.reform.pcs.ccd.service.claimform;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPeriodEntry;
import uk.gov.hmcts.reform.pcs.ccd.service.form.FormFieldFormatter;
import uk.gov.hmcts.reform.pcs.document.model.rentstatement.RentStatementPayload;
import uk.gov.hmcts.reform.pcs.document.model.rentstatement.RentStatementRow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.TreeMap;

import static uk.gov.hmcts.reform.pcs.ccd.service.form.FormFieldFormatter.formatGbp;

/**
 * Turns the rent statement a citizen created in the journey into the rows of the rent statement document.
 *
 * <p>Based on pcs-frontend {@code rentHistory.ts} ({@code rentTableWithArrears} and
 * {@code rentStatementPeriods}): rows are grouped by period and the periods put in order. Within a period the rent
 * due amounts and the payments are merged into one chronological list. A rent due is dated by its due date, or the
 * period start when it has none; the dues are sorted by that date, and the payments by the date paid, one without a
 * date last. An entry holding both an amount due and an amount paid is one due and one payment. Walking the two in
 * date order (a due before a payment on the same date, an undated due before any payment, undated payments after
 * everything), each due starts a row, and a payment sits on the row started by the due just before it if that row
 * has no payment yet. Any other payment is a row of its own with no due date or amount, so a payment never appears
 * against a rent due that fell after it.
 * A period with no rent due at all is a row for each payment, or one row from its first entry. The cumulative
 * arrears after each row are the rent due so far less the payments so far.</p>
 *
 * <p>All formatting is in {@link #row}, so a change to how money or dates read is made in one place.</p>
 */
@Component
public class RentStatementBuilder {

    static final String NO_PAYMENT_DATE = "N/A";
    // TODO HDPI-10074: "N/A" is still English on the Welsh statement; drop the Welsh translation in here once
    // the Welsh Language Unit has supplied it.
    static final String NO_PAYMENT_DATE_WELSH = "N/A";

    /**
     * Builds the statement document's payload from the created rent statement.
     *
     * @param entries the rows of the created rent statement
     * @param welsh   whether to write the statement in Welsh: Welsh month names and the Welsh "no payment" text
     * @return the payload, or empty when there is nothing to put in a statement
     */
    public Optional<RentStatementPayload> build(List<CitizenClaimRentPeriodEntry> entries, boolean welsh) {
        if (entries == null || entries.stream().noneMatch(Objects::nonNull)) {
            return Optional.empty();
        }

        TreeMap<LocalDate, List<CitizenClaimRentPeriodEntry>> byPeriod =
            new TreeMap<>(Comparator.nullsFirst(Comparator.naturalOrder()));
        entries.stream().filter(Objects::nonNull)
            .forEach(entry -> byPeriod.computeIfAbsent(entry.getPeriodStart(), key -> new ArrayList<>()).add(entry));

        List<Line> lines = new ArrayList<>();
        for (var periodEntries : byPeriod.entrySet()) {
            List<CitizenClaimRentPeriodEntry> inPeriod = periodEntries.getValue();
            lines.addAll(periodLines(periodEntries.getKey(), inPeriod));
        }

        List<RentStatementRow> rows = new ArrayList<>();
        BigDecimal arrears = BigDecimal.ZERO;
        for (Line line : lines) {
            arrears = arrears.add(zeroIfNull(line.amountDue)).subtract(zeroIfNull(line.amountPaid));
            rows.add(row(line.dateDue, line.amountDue, line.datePaid, line.amountPaid, arrears, welsh));
        }

        return Optional.of(RentStatementPayload.builder()
            .rentStatementRows(rows)
            .totalArrears(formatGbp(arrears))
            .welsh(welsh)
            .build());
    }

    private static List<Line> periodLines(LocalDate periodStart, List<CitizenClaimRentPeriodEntry> inPeriod) {
        List<CitizenClaimRentPeriodEntry> dues = inPeriod.stream()
            .filter(entry -> entry.getAmountDue() != null)
            .sorted(Comparator.comparing(entry -> dueDate(entry, periodStart),
                Comparator.nullsFirst(Comparator.naturalOrder())))
            .toList();
        List<CitizenClaimRentPeriodEntry> payments = inPeriod.stream()
            .filter(entry -> entry.getAmountPaid() != null)
            .sorted(Comparator.comparing(CitizenClaimRentPeriodEntry::getDatePaid,
                Comparator.nullsLast(Comparator.naturalOrder())))
            .toList();

        List<Line> lines = new ArrayList<>();
        if (dues.isEmpty()) {
            CitizenClaimRentPeriodEntry first = payments.isEmpty() ? inPeriod.getFirst() : payments.getFirst();
            LocalDate firstDateDue = dueDate(first, periodStart);
            if (payments.isEmpty()) {
                lines.add(new Line(firstDateDue, null, null, null));
            }
            for (int i = 0; i < payments.size(); i++) {
                CitizenClaimRentPeriodEntry payment = payments.get(i);
                lines.add(new Line(i == 0 ? firstDateDue : null, null,
                    payment.getDatePaid(), payment.getAmountPaid()));
            }
            return lines;
        }

        int nextDue = 0;
        int nextPayment = 0;
        Line justStarted = null;
        while (nextDue < dues.size() || nextPayment < payments.size()) {
            boolean dueNext = nextDue < dues.size() && (nextPayment >= payments.size()
                || dueComesFirst(dueDate(dues.get(nextDue), periodStart), payments.get(nextPayment).getDatePaid()));
            if (dueNext) {
                CitizenClaimRentPeriodEntry due = dues.get(nextDue++);
                justStarted = new Line(dueDate(due, periodStart), due.getAmountDue(), null, null);
                lines.add(justStarted);
            } else {
                CitizenClaimRentPeriodEntry payment = payments.get(nextPayment++);
                if (justStarted != null && justStarted.amountPaid == null) {
                    justStarted.datePaid = payment.getDatePaid();
                    justStarted.amountPaid = payment.getAmountPaid();
                } else {
                    lines.add(new Line(null, null, payment.getDatePaid(), payment.getAmountPaid()));
                }
                justStarted = null;
            }
        }
        return lines;
    }

    /** A due goes before a payment unless it is dated after it; an undated due always goes first. */
    private static boolean dueComesFirst(LocalDate dateDue, LocalDate datePaid) {
        return datePaid == null || dateDue == null || !dateDue.isAfter(datePaid);
    }

    private static LocalDate dueDate(CitizenClaimRentPeriodEntry entry, LocalDate periodStart) {
        return entry.getDateDue() != null ? entry.getDateDue() : periodStart;
    }

    /** One row being assembled, before its cumulative arrears are known. */
    private static final class Line {
        private final LocalDate dateDue;
        private final BigDecimal amountDue;
        private LocalDate datePaid;
        private BigDecimal amountPaid;

        private Line(LocalDate dateDue, BigDecimal amountDue, LocalDate datePaid, BigDecimal amountPaid) {
            this.dateDue = dateDue;
            this.amountDue = amountDue;
            this.datePaid = datePaid;
            this.amountPaid = amountPaid;
        }
    }

    private static RentStatementRow row(LocalDate dateDue, BigDecimal amountDue,
                                        LocalDate datePaid, BigDecimal amountPaid, BigDecimal arrears,
                                        boolean welsh) {
        boolean paid = amountPaid != null;
        Function<LocalDate, String> dateFormat = welsh ? FormFieldFormatter::formatLongDateWelsh
            : FormFieldFormatter::formatLongDate;
        return RentStatementRow.builder()
            .dateDue(orEmpty(dateFormat.apply(dateDue)))
            .amountDue(orEmpty(formatGbp(amountDue)))
            .datePaid(paid && datePaid != null ? dateFormat.apply(datePaid)
                : welsh ? NO_PAYMENT_DATE_WELSH : NO_PAYMENT_DATE)
            .amountPaid(formatGbp(paid ? amountPaid : BigDecimal.ZERO))
            .cumulativeArrears(formatGbp(arrears))
            .build();
    }

    private static BigDecimal zeroIfNull(BigDecimal amount) {
        return amount == null ? BigDecimal.ZERO : amount;
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text;
    }

}
