package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.WALES;

@Component
public class DocumentsYouveUploadedChecklistPage implements CcdPageConfiguration {

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("documentsYouveUploadedChecklist")
            .pageLabel("Documents you've uploaded")
            .showCondition(WALES)
            .label("documentsYouveUploadedChecklist-separator", "---")
            .optional(PCSCase::getDocumentsYouveUploaded)
            .label("documentsYouveUploadedChecklist-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }
}
