package uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;

@Getter
@RequiredArgsConstructor
public enum ResponseTranslationType implements HasLabel, TranslationType {

    RESPONSE("Response", DocumentType.DEFENDANT_RESPONSE_TRANSLATED),
    SUPPORTING_DOCUMENT("Supporting document", DocumentType.SUPPORTING_DOCUMENT_TRANSLATED);

    private final String label;
    private final DocumentType documentType;
}
