package uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.writ;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.writ.CannotApplyForWritInfoPage.ERROR_MESSAGE;

@DisplayName("CannotApplyForWritInfoPage tests")
class CannotApplyForWritInfoPageTest extends BasePageTest {

    @BeforeEach
    void setUp() {
        setPageUnderTest(new CannotApplyForWritInfoPage());
    }

    @Test
    @DisplayName("Should link to the claimant's Transfer to the High Court event in a new tab")
    void shouldLinkToClaimantTransferToHighCourtInNewTab() {
        assertThat(event.getFields().getFields()).map(Field.FieldBuilder::build)
            .filteredOn(field -> "cannotApplyForWritInfo-text".equals(field.getId()))
            .singleElement()
            .extracting(Field::getLabel)
            .asString()
            .contains("href=\"/cases/case-details/${[CASE_REFERENCE]}/trigger/claimantTransferToHighCourt\"")
            .contains("target=\"_blank\" rel=\"noopener noreferrer\"");
    }

    @Nested
    @DisplayName("Mid-event callback tests")
    class MidEventCallbackTests {

        @Test
        @DisplayName("Should always return error to block progression")
        void shouldAlwaysReturnError() {
            // Given
            PCSCase caseData = PCSCase.builder()
                    .enforcementOrder(EnforcementOrder.builder().build())
                    .build();

            // When
            AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

            // Then
            assertThat(response.getErrorMessageOverride()).isEqualTo(ERROR_MESSAGE);
        }
    }
}
