package uk.gov.hmcts.reform.pcs.ccd.domain.genapp;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

@AllArgsConstructor
@Getter
public enum StatementMethod implements HasLabel {

    WRITE_STATEMENT("Write a statement"),
    UPLOAD_STATEMENT("Upload a statement I’ve already prepared");

    private final String label;

}
