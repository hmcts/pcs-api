package uk.gov.hmcts.reform.pcs.document.model.rentstatement;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Builder;
import lombok.Data;
import uk.gov.hmcts.reform.docassembly.domain.FormPayload;

import java.util.List;

/**
 * Payload for the {@code CV-PCS-GRS-ENG-Rent-Statement} Docmosis template. The property names are the
 * template's contract: {@code rentStatementRows} and {@code totalArrears}.
 */
@Data
@Builder
public class RentStatementPayload implements FormPayload {

    private List<RentStatementRow> rentStatementRows;
    private String totalArrears;

    /**
     * Whether the statement is for a Welsh claim. Not part of the template's contract: it is how
     * {@code RentStatementDocumentGenerator} picks the template.
     */
    @JsonIgnore
    private boolean welsh;

}
