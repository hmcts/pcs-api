package uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;

import static org.assertj.core.api.Assertions.assertThat;

class StartTransferToHighCourtTest extends BasePageTest {

    @BeforeEach
    void setUp() {
        setPageUnderTest(new StartTransferToHighCourt());
    }

    @Test
    void shouldShowOnlyForTransferToHighCourt() {
        assertThat(event.getFields().getPageShowConditions())
            .containsEntry("startTransferToHighCourt", "xui_genapp_ApplicationType=\"TRANSFER_TO_HIGH_COURT\"");
    }

}
