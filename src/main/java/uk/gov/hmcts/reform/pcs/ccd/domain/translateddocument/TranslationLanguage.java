package uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;
import uk.gov.hmcts.reform.pcs.ccd.service.accesscode.AccessCodeLetterLanguage;

@Getter
@RequiredArgsConstructor
public enum TranslationLanguage implements HasLabel {

    WELSH("Welsh", AccessCodeLetterLanguage.WELSH),
    ENGLISH("English", AccessCodeLetterLanguage.ENGLISH);

    private final String label;
    private final AccessCodeLetterLanguage documentLanguage;
}
