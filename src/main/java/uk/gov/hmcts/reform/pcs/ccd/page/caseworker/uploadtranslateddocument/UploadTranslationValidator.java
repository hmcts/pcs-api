package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentEntry;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind;
import uk.gov.hmcts.reform.pcs.ccd.service.translateddocument.TranslatedDocumentEntries;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentLabels.MAX_DOCUMENTS;

/**
 * Checks every translated document on the upload page. ExUI checks the required fields first with its own
 * wording; this adds the remaining messages, and is the only check for the PDF type and the 25-file limit.
 */
@Component
public class UploadTranslationValidator {

    static final String DOCUMENT_REQUIRED = "You must upload a document";
    static final String PDF_REQUIRED = "The selected file must be a PDF document";
    static final String LANGUAGE_REQUIRED = "Select the language the translation is in";
    static final String WHAT_TRANSLATED_REQUIRED = "Select what the translation relates to";
    static final String TOO_MANY_DOCUMENTS = "You can upload up to " + MAX_DOCUMENTS + " translated documents";

    public List<String> validate(TranslatedDocumentDetails details) {
        List<TranslatedDocumentEntry> entries = TranslatedDocumentEntries.of(details);
        boolean askedWhatTranslated = details != null && details.getRelatesToKind() != TranslationRelatesToKind.OTHER;

        // Each message once, in the order the questions appear.
        Set<String> errors = new LinkedHashSet<>();
        for (TranslatedDocumentEntry entry : entries) {
            Document document = entry.getDocument();
            if (document == null || document.getFilename() == null) {
                errors.add(DOCUMENT_REQUIRED);
            } else if (!isPdf(document.getFilename())) {
                errors.add(PDF_REQUIRED);
            }
            if (entry.getLanguage() == null) {
                errors.add(LANGUAGE_REQUIRED);
            }
            if (askedWhatTranslated && entry.getWhatTranslated() == null) {
                errors.add(WHAT_TRANSLATED_REQUIRED);
            }
        }
        if (entries.size() > MAX_DOCUMENTS) {
            errors.add(TOO_MANY_DOCUMENTS);
        }
        return List.copyOf(errors);
    }

    private static boolean isPdf(String filename) {
        return filename.toLowerCase(Locale.UK).endsWith(".pdf");
    }
}
