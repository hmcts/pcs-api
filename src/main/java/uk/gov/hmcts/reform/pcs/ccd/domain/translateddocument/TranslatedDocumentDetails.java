package uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.DynamicRadioList;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(Include.NON_NULL)
@JsonNaming(PropertyNamingStrategies.UpperCamelCaseStrategy.class)
public class TranslatedDocumentDetails {

    public static final String RELATES_TO_LABEL = "What does the translation relate to?";
    public static final String OTHER_DOCUMENT_TYPE_LABEL = "Which type of document is this?";

    @CCD(
        label = RELATES_TO_LABEL,
        searchable = false,
        typeOverride = DynamicRadioList
    )
    private DynamicStringList relatesTo;

    @CCD(
        label = OTHER_DOCUMENT_TYPE_LABEL,
        searchable = false
    )
    private String otherDocumentType;

}
