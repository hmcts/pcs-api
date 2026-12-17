package uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

@AllArgsConstructor
@Getter
public enum PaymentsStatementDocumentType implements HasLabel {
    RENT_STATEMENT("Rent statement"),
    OTHER("Other document");

    private final String label;
}

