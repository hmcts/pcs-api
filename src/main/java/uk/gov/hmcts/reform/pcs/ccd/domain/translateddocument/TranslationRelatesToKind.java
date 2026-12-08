package uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

/**
 * What the page 1 choice is, so the upload page can show the right "What have you translated?" options.
 */
@Getter
@RequiredArgsConstructor
public enum TranslationRelatesToKind implements HasLabel {

    MAIN_CLAIM("Main claim"),
    GEN_APP("General application"),
    COUNTERCLAIM("Counterclaim"),
    RESPONSE("Response"),
    OTHER("Other");

    private final String label;
}
