package uk.gov.hmcts.reform.pcs.ccd.domain.translation;

import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;

import java.util.UUID;

/**
 * One translation uploaded from the workspace: for one of the case's translations, or, with no translation, for
 * something described that is not on the case, in the language given. The file is the document store's upload, with
 * the hash it gave to prove the upload is the user's. The task is the one the workspace was opened from, for that
 * translation.
 */
public record UploadTranslationRequest(UUID translationId, String description, LanguageUsed language,
                                       Upload upload, String taskId) {

    public record Upload(String url, String binaryUrl, String filename, String hashToken) {
    }
}
