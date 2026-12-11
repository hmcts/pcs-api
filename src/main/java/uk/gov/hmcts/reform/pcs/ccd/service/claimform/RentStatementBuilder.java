package uk.gov.hmcts.reform.pcs.ccd.service.claimform;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPeriodEntry;
import uk.gov.hmcts.reform.pcs.document.model.rentstatement.RentStatementPayload;
import uk.gov.hmcts.reform.pcs.document.model.rentstatement.RentStatementRow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

import static uk.gov.hmcts.reform.pcs.ccd.service.form.FormFieldFormatter.formatGbp;
import static uk.gov.hmcts.reform.pcs.ccd.service.form.FormFieldFormatter.formatLongDate;

/**
 * Turns the rent statement a citizen created in the journey into the rows of the rent statement document.
 *
 * <p>Based on pcs-frontend {@code rentHistory.ts} ({@code rentTableWithArrears} and
 * {@code rentStatementPeriods}): rows are grouped by period and the periods put in order. Within a period every
 * entry with a rent due amount gets a row of its own, in the order given, and the payments follow in the order
 * they were made, one without a date last. Payments are paired onto the rows: the k-th payment sits on the
 * period's k-th due row, and payments beyond the last due row are rows with no due date or amount. A period with
 * no rent due at all is one row from its first entry. The cumulative arrears after each row are the rent due so
 * far less the payments so far.</p>
 *
 * <p>All formatting is in {@link #row}, so a change to how money or dates read is made in one place.</p>
 */
@Component
public class RentStatementBuilder {

    static final String NO_PAYMENT_DATE = "N/A";

    /**
     * Builds the statement document's payload from the created rent statement.
     *
     * @param entries the rows of the created rent statement
     * @return the payload, or empty when there is nothing to put in a statement
     */
    public Optional<RentStatementPayload> build(List<CitizenClaimRentPeriodEntry> entries) {
        if (entries == null || entries.stream().noneMatch(Objects::nonNull)) {
            return Optional.empty();
        }

        TreeMap<LocalDate, List<CitizenClaimRentPeriodEntry>> byPeriod =
            new TreeMap<>(Comparator.nullsFirst(Comparator.naturalOrder()));
        entries.stream().filter(Objects::nonNull)
            .forEach(entry -> byPeriod.computeIfAbsent(entry.getPeriodStart(), key -> new ArrayList<>()).add(entry));

        List<RentStatementRow> rows = new ArrayList<>();
        BigDecimal arrears = BigDecimal.ZERO;
        for (var periodEntries : byPeriod.entrySet()) {
            List<CitizenClaimRentPeriodEntry> inPeriod = periodEntries.getValue();
            List<CitizenClaimRentPeriodEntry> dues = inPeriod.stream()
                .filter(entry -> entry.getAmountDue() != null).toList();
            if (dues.isEmpty()) {
                dues = List.of(inPeriod.getFirst());
            }
            List<CitizenClaimRentPeriodEntry> payments = inPeriod.stream()
                .filter(entry -> entry.getAmountPaid() != null)
                .sorted(Comparator.comparing(CitizenClaimRentPeriodEntry::getDatePaid,
                    Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

            int rowCount = Math.max(dues.size(), payments.size());
            for (int i = 0; i < rowCount; i++) {
                CitizenClaimRentPeriodEntry due = i < dues.size() ? dues.get(i) : null;
                CitizenClaimRentPeriodEntry payment = i < payments.size() ? payments.get(i) : null;
                if (due != null) {
                    arrears = arrears.add(zeroIfNull(due.getAmountDue()));
                }
                if (payment != null) {
                    arrears = arrears.subtract(payment.getAmountPaid());
                }
                LocalDate dateDue = null;
                if (due != null) {
                    dateDue = due.getDateDue() != null ? due.getDateDue() : periodEntries.getKey();
                }
                rows.add(row(dateDue,
                    due == null ? null : due.getAmountDue(),
                    payment == null ? null : payment.getDatePaid(),
                    payment == null ? null : payment.getAmountPaid(),
                    arrears));
            }
        }

        return Optional.of(RentStatementPayload.builder()
            .rentStatementRows(rows)
            .totalArrears(formatGbp(arrears))
            .build());
    }

    private static RentStatementRow row(LocalDate dateDue, BigDecimal amountDue,
                                        LocalDate datePaid, BigDecimal amountPaid, BigDecimal arrears) {
        boolean paid = amountPaid != null;
        return RentStatementRow.builder()
            .dateDue(orEmpty(formatLongDate(dateDue)))
            .amountDue(orEmpty(formatGbp(amountDue)))
            .datePaid(paid ? orEmpty(formatLongDate(datePaid)) : NO_PAYMENT_DATE)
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
