package uk.gov.hmcts.reform.pcs.ccd.page.paperscan;

import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;

public class UploadPaperScan implements CcdPageConfiguration {

    private static final String INFO_MARKDOWN = """
        <p class="govuk-body govuk-!-font-size-19">
        Upload the scanned N5 claim form and N119 particulars of claim as one PDF. The claim details are read from
        the scan, and you will check them before the claim is submitted.
        </p>
        """;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("uploadPaperScan")
            .pageLabel("Upload the scanned paper claim")
            .label("uploadPaperScan-lineSeparator", "---")
            .label("uploadPaperScan-info", INFO_MARKDOWN)
            .mandatory(PCSCase::getPaperScanDocument);
    }
}
