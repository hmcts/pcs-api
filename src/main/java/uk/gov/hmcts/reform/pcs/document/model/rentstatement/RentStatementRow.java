package uk.gov.hmcts.reform.pcs.document.model.rentstatement;

import lombok.Builder;
import lombok.Data;

/**
 * One row in the {@code rentStatementRows} repeating section of the rent statement template.
 *
 * <p>Every value is pre-formatted text. Every rent due has its own row with its due date and amount. Payments
 * are merged with the dues in date order: a payment goes on the row of the due immediately before it when that
 * row has no payment yet, otherwise it is a row of its own with {@code dateDue} and {@code amountDue} empty.</p>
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
