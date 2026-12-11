package uk.gov.hmcts.reform.pcs.document.model.rentstatement;

import lombok.Builder;
import lombok.Data;

/**
 * One row in the {@code rentStatementRows} repeating section of the rent statement template.
 *
 * <p>Every value is pre-formatted text. A period's first row carries its due date and amount; further
 * payments in the same period are rows with {@code dateDue} and {@code amountDue} empty.</p>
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
