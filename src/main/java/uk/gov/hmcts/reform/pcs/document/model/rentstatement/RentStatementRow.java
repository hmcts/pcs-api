package uk.gov.hmcts.reform.pcs.document.model.rentstatement;

import lombok.Builder;
import lombok.Data;

/**
 * One row in the {@code rentStatementRows} repeating section of the rent statement template.
 *
 * <p>Every value is pre-formatted text. Every rent due has its own row with its due date and amount. Payments
 * are merged with the dues in date order: a payment goes on the row of the due immediately before it when that
 * row has no payment yet, otherwise it is a row of its own with {@code dateDue} and {@code amountDue} empty.
 * A period with no rent due still gets a row: its first row carries the period's due date with an empty
 * {@code amountDue}. {@code RentStatementBuilder}'s Javadoc is the source of truth for the row rules.</p>
 */
@Data
@Builder
public class RentStatementRow {

    private String dateDue;
    private String amountDue;
    private String datePaid;
    private String amountPaid;
    private String cumulativeArrears;

}
