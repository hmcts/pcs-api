package uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument;

/**
 * Labels for the Upload translated document fields. Kept out of the CCD classes because
 * the config generator turns their static fields into case fields.
 */
public final class TranslatedDocumentLabels {

    public static final String RELATES_TO_LABEL = "What does the translation relate to?";
    public static final String OTHER_DOCUMENT_TYPE_LABEL = "Which type of document is this?";

    private TranslatedDocumentLabels() {
    }
}
