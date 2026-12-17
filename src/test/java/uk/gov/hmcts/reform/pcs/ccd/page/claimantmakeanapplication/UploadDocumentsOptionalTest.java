package uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.testutil.DocumentTestData;

import static org.assertj.core.api.Assertions.assertThat;

class UploadDocumentsOptionalTest extends BasePageTest {

    @BeforeEach
    void setUp() {
        setPageUnderTest(new UploadDocumentsOptional(DocumentTestData.restrictionEnabledFileUploadValidationService()));
    }

    @Test
    @DisplayName("Shows only for transfer to the High Court")
    void whenTheApplicationIsATransferThenThePageIsShown() {
        assertThat(event.getFields().getPageShowConditions())
            .containsEntry("uploadDocumentsOptional", "xui_genapp_ApplicationType=\"TRANSFER_TO_HIGH_COURT\"");
    }

}
