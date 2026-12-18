package uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication.WhyMakingApplication.ERROR_MESSAGE;

class WhyMakingApplicationTest extends BasePageTest {

    @BeforeEach
    void setUp() {
        setPageUnderTest(new WhyMakingApplication());
    }

    @Test
    void shouldShowOnlyForTransferToHighCourt() {
        assertThat(event.getFields().getPageShowConditions())
            .containsEntry("whyMakingApplication", "xui_genapp_ApplicationType=\"TRANSFER_TO_HIGH_COURT\"");
    }

    @Test
    void shouldBlockTheJourneyUntilTheTransferScreensExist() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(PCSCase.builder().build());

        assertThat(response.getErrorMessageOverride()).isEqualTo(ERROR_MESSAGE);
    }

}
