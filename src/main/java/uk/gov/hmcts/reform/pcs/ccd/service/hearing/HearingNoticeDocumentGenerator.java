package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.docassembly.domain.OutputType;
import uk.gov.hmcts.reform.pcs.document.service.DocAssemblyService;

/**
 * Thin Docmosis wrapper for the notice of hearing, the hearing change notice and the new hearing notice for a
 * hearing listed through HMC. The filename carries the notice number and recipient, e.g.
 * {@code Notice of hearing 1 - Defendant 1} or {@code Hearing Notice 1 - Defendant 1}.
 */
@Service
@AllArgsConstructor
public class HearingNoticeDocumentGenerator {

    static final String TEMPLATE_ID = "CV-PCS-HNO-ENG-Hearing-Notice.docx";
    static final String CHANGE_TEMPLATE_ID = "CV-PCS-HNO-ENG-Hearing-Change-Notice.docx";
    static final String WELSH_TEMPLATE_ID = "CV-PCS-HNO-WEL-Hearing-Notice.docx";
    static final String WELSH_CHANGE_TEMPLATE_ID = "CV-PCS-HNO-WEL-Hearing-Change-Notice.docx";
    static final String HMC_TEMPLATE_ID = "CV-PCS-HNO-ENG-New-Hearing-Notice.docx";
    static final String HMC_WELSH_TEMPLATE_ID = "CV-PCS-HNO-WEL-New-Hearing-Notice.docx";

    private final DocAssemblyService docAssemblyService;

    public String generate(HearingNoticeRenderContext context) {
        return docAssemblyService.generateDocument(context.payload(), context.templateId(), OutputType.PDF,
            context.filename());
    }

    public String generate(HmcHearingNoticeRenderContext context) {
        return docAssemblyService.generateDocument(context.payload(), context.templateId(), OutputType.PDF,
            context.filename());
    }
}
