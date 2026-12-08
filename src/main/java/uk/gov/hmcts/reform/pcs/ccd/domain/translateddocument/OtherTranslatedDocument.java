package uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.Document;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.FixedRadioList;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentLabels.LANGUAGE_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentLabels.PDF_ONLY;
import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentLabels.UPLOAD_LABEL;

/**
 * A translation of an "Other" document. The ticket asks no "What have you translated?" question for these.
 */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OtherTranslatedDocument implements TranslatedDocumentEntry {

    @CCD(label = UPLOAD_LABEL, regex = PDF_ONLY, searchable = false)
    private Document document;

    @CCD(label = LANGUAGE_LABEL, typeOverride = FixedRadioList, typeParameterOverride = "TranslationLanguage",
        searchable = false)
    private TranslationLanguage language;

    @Override
    @JsonIgnore
    public TranslationType getWhatTranslated() {
        return null;
    }
}
