package uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.ClaimantGenAppType;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.XuiGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

import static org.assertj.core.api.Assertions.assertThat;

class ChooseAnApplicationTest extends BasePageTest {

    @BeforeEach
    void setUp() {
        setPageUnderTest(new ChooseAnApplication());
    }

    @Test
    void shouldCopyClaimantGenAppTypeToGenAppType() {
        // Given
        PCSCase caseData = PCSCase.builder()
            .xuiGenAppRequest(XuiGenAppRequest.builder()
                                  .claimantGenAppType(DynamicStringList.builder()
                                                          .value(DynamicStringListElement.builder()
                                                                     .code(ClaimantGenAppType.SET_ASIDE.name())
                                                                     .build())
                                                          .build())
                                  .build())
            .build();

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getData().getXuiGenAppRequest().getApplicationType()).isEqualTo(GenAppType.SET_ASIDE);
    }

}
