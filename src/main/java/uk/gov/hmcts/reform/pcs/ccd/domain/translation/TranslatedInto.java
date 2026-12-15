package uk.gov.hmcts.reform.pcs.ccd.domain.translation;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;

/** The language a translation is in. */
@AllArgsConstructor
@Getter
public enum TranslatedInto implements HasLabel {

    WELSH("Welsh", LanguageUsed.WELSH),
    ENGLISH("English", LanguageUsed.ENGLISH);

    private final String label;
    private final LanguageUsed language;
}
