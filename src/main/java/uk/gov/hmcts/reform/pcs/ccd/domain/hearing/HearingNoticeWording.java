package uk.gov.hmcts.reform.pcs.ccd.domain.hearing;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

/**
 * The wording staff choose for a notice of hearing. Each wording has its own Docmosis template, in English and Welsh.
 */
@Getter
@AllArgsConstructor
public enum HearingNoticeWording implements HasLabel {

    TPL("TPL - will take place on", "CV-PCS-HNO-ENG-Hearing-Notice.docx",
        "CV-PCS-HNO-WEL-Hearing-Notice.docx"),
    ADJ("ADJ - has been adjourned until", "CV-PCS-HNO-ENG-Hearing-Notice-Adjourned.docx",
        "CV-PCS-HNO-WEL-Hearing-Notice-Adjourned.docx"),
    RES("RES - has been restored to", "CV-PCS-HNO-ENG-Hearing-Notice-Restored.docx",
        "CV-PCS-HNO-WEL-Hearing-Notice-Restored.docx");

    private final String label;
    private final String templateId;
    private final String welshTemplateId;
}
