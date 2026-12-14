package uk.gov.hmcts.reform.pcs.ccd.domain.translation;

import java.util.UUID;

/**
 * What a link to the translation workspace names in its client context: the translation to open, or the document
 * whose translation to open. Either is absent unless the link names it.
 */
public record TranslationLink(UUID translationId, UUID documentId) {

    public static final TranslationLink NONE = new TranslationLink(null, null);
}
