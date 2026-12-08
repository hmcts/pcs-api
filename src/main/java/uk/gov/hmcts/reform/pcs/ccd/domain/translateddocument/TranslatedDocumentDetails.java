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
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;

import java.util.List;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.DynamicRadioList;
import static uk.gov.hmcts.ccd.sdk.type.FieldType.FixedRadioList;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentLabels.ADDITIONAL_HINT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentLabels.ADDITIONAL_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentLabels.ADD_ANOTHER_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentLabels.LANGUAGE_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentLabels.MAX_ADDITIONAL_DOCUMENTS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentLabels.OTHER_DOCUMENT_TYPE_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentLabels.PDF_ONLY;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentLabels.RELATES_TO_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentLabels.UPLOAD_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentLabels.WHAT_TRANSLATED_LABEL;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(Include.NON_NULL)
@JsonNaming(PropertyNamingStrategies.UpperCamelCaseStrategy.class)
public class TranslatedDocumentDetails {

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

    // Set from the page 1 answer; the upload page shows the matching fields for it.
    @CCD(searchable = false)
    private TranslationRelatesToKind relatesToKind;

    // What the notice on the upload page names, e.g. "Main claim" or "Other — rent statement".
    @CCD(searchable = false)
    private String relatesToSummary;

    @CCD(label = UPLOAD_LABEL, regex = PDF_ONLY, searchable = false)
    private Document document;

    @CCD(label = LANGUAGE_LABEL, typeOverride = FixedRadioList, typeParameterOverride = "TranslationLanguage",
        searchable = false)
    private TranslationLanguage language;

    @CCD(label = WHAT_TRANSLATED_LABEL, typeOverride = FixedRadioList,
        typeParameterOverride = "ClaimTranslationType", searchable = false)
    private ClaimTranslationType claimTranslationType;

    @CCD(label = WHAT_TRANSLATED_LABEL, typeOverride = FixedRadioList,
        typeParameterOverride = "GenAppTranslationType", searchable = false)
    private GenAppTranslationType genAppTranslationType;

    @CCD(label = WHAT_TRANSLATED_LABEL, typeOverride = FixedRadioList,
        typeParameterOverride = "CounterclaimTranslationType", searchable = false)
    private CounterclaimTranslationType counterclaimTranslationType;

    @CCD(label = WHAT_TRANSLATED_LABEL, typeOverride = FixedRadioList,
        typeParameterOverride = "ResponseTranslationType", searchable = false)
    private ResponseTranslationType responseTranslationType;

    @CCD(label = ADD_ANOTHER_LABEL, searchable = false)
    private VerticalYesNo addAnother;

    // One "Add new" collection per kind: ExUI can't vary a collection item's options by the page 1 answer.
    @CCD(label = ADDITIONAL_LABEL, hint = ADDITIONAL_HINT, max = MAX_ADDITIONAL_DOCUMENTS, searchable = false)
    private List<ListValue<ClaimTranslatedDocument>> additionalClaimDocuments;

    @CCD(label = ADDITIONAL_LABEL, hint = ADDITIONAL_HINT, max = MAX_ADDITIONAL_DOCUMENTS, searchable = false)
    private List<ListValue<GenAppTranslatedDocument>> additionalGenAppDocuments;

    @CCD(label = ADDITIONAL_LABEL, hint = ADDITIONAL_HINT, max = MAX_ADDITIONAL_DOCUMENTS, searchable = false)
    private List<ListValue<CounterclaimTranslatedDocument>> additionalCounterclaimDocuments;

    @CCD(label = ADDITIONAL_LABEL, hint = ADDITIONAL_HINT, max = MAX_ADDITIONAL_DOCUMENTS, searchable = false)
    private List<ListValue<ResponseTranslatedDocument>> additionalResponseDocuments;

    @CCD(label = ADDITIONAL_LABEL, hint = ADDITIONAL_HINT, max = MAX_ADDITIONAL_DOCUMENTS, searchable = false)
    private List<ListValue<OtherTranslatedDocument>> additionalOtherDocuments;

}
