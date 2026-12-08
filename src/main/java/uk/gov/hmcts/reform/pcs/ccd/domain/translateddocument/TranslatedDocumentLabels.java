package uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument;

/**
 * Labels and limits for the Upload translated document fields. Kept out of the CCD classes because
 * the config generator turns their static fields into case fields.
 */
public final class TranslatedDocumentLabels {

    public static final String RELATES_TO_LABEL = "What does the translation relate to?";
    public static final String OTHER_DOCUMENT_TYPE_LABEL = "Which type of document is this?";
    public static final String UPLOAD_LABEL = "Upload the translated document";
    public static final String LANGUAGE_LABEL = "What language is the translation in?";
    public static final String WHAT_TRANSLATED_LABEL = "What have you translated?";
    public static final String ADD_ANOTHER_LABEL = "Do you want to add another translated document?";
    public static final String ADDITIONAL_LABEL = "Add additional translated document";
    public static final String ADDITIONAL_HINT = "Add an additional translated document to the case";
    public static final String PDF_ONLY = ".pdf";

    /** 25 files in total: the first document plus up to 24 more. */
    public static final int MAX_DOCUMENTS = 25;
    public static final int MAX_ADDITIONAL_DOCUMENTS = MAX_DOCUMENTS - 1;

    private TranslatedDocumentLabels() {
    }
}
