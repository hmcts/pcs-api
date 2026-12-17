package uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.FieldType;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentsStatementDocument {

    @CCD(
        label = "Type of document",
        typeOverride = FieldType.FixedList,
        typeParameterOverride = "PaymentsStatementDocumentType"
    )
    private PaymentsStatementDocumentType documentType;

    @CCD(
        label = "Short description",
        hint = "You can enter up to 60 characters",
        typeOverride = TextArea,
        max = 60
    )
    private String description;

    @CCD(label = "Document")  // copy ACCEPT_TYPES from UploadedDocument if you want the same restriction
    private Document document;
}
