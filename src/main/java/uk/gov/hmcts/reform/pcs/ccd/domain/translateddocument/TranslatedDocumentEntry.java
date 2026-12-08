package uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument;

import uk.gov.hmcts.ccd.sdk.type.Document;

/**
 * One translated document: the uploaded file, its language and, except for "Other", what was translated.
 */
public interface TranslatedDocumentEntry {

    Document getDocument();

    TranslationLanguage getLanguage();

    TranslationType getWhatTranslated();
}
