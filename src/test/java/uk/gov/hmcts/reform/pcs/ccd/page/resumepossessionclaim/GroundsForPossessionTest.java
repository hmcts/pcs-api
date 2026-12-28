package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredNoArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordTenancyAnswersCleaner;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class GroundsForPossessionTest extends BasePageTest {

    @BeforeEach
    void setUp() {
        setPageUnderTest(new GroundsForPossession(new PrivateLandlordTenancyAnswersCleaner()));
    }

    @Test
    void shouldClearGroundsOptionsWhenGroundsForPossessionIsYes() {
        // Given: One mandatory and one discretionary is selected
        CaseDetails<PCSCase, State> caseDetails = new CaseDetails<>();
        PCSCase caseData = PCSCase.builder()
            .noRentArrearsGroundsOptions(
                AssuredNoArrearsPossessionGrounds.builder()
                    .mandatoryGrounds(Set.of(AssuredMandatoryGround.ANTISOCIAL_BEHAVIOUR_GROUND7A))
                    .discretionaryGrounds(
                        Set.of(AssuredDiscretionaryGround.DOMESTIC_VIOLENCE_GROUND14A))
                    .build()
            )
            .claimDueToRentArrears(YesOrNo.YES)
            .build();

        caseDetails.setData(caseData);

        // When: Mid event is executed
        callMidEventHandler(caseData);

        // Then: Sets should be cleared
        assertThat(caseDetails.getData().getNoRentArrearsGroundsOptions()
                       .getMandatoryGrounds()).isEmpty();
        assertThat(caseDetails.getData().getNoRentArrearsGroundsOptions()
                       .getDiscretionaryGrounds()).isEmpty();

    }

    @Test
    void shouldNotClearGroundsOptionsWhenGroundsForPossessionIsNo() {
        // Given: One mandatory and one discretionary is selected
        CaseDetails<PCSCase, State> caseDetails = new CaseDetails<>();
        PCSCase caseData = PCSCase.builder()
            .noRentArrearsGroundsOptions(
                AssuredNoArrearsPossessionGrounds.builder()
                    .mandatoryGrounds(Set.of(AssuredMandatoryGround.ANTISOCIAL_BEHAVIOUR_GROUND7A))
                    .discretionaryGrounds(
                        Set.of(AssuredDiscretionaryGround.DOMESTIC_VIOLENCE_GROUND14A))
                    .build()
            )
            .claimDueToRentArrears(YesOrNo.NO)
            .build();

        caseDetails.setData(caseData);

        // When: Mid event is executed
        callMidEventHandler(caseData);


        // Then: Sets should not be cleared
        assertThat(caseDetails.getData().getNoRentArrearsGroundsOptions()
                       .getMandatoryGrounds()).isNotEmpty();
        assertThat(caseDetails.getData().getNoRentArrearsGroundsOptions()
                       .getDiscretionaryGrounds()).isNotEmpty();
    }

    @Test
    void shouldDropTheOtherRoutesGroundsForAPrivateLandlord() {
        PCSCase caseData = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .claimDueToRentArrears(YesOrNo.NO)
            .hasOtherAdditionalGrounds(YesOrNo.YES)
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .groundsForPossession(PrivateLandlordGroundsForPossession.builder()
                    .additionalMandatoryGrounds(Set.of(PrivateLandlordAssuredAdditionalMandatoryGround.GROUND_1A))
                    .noArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround.GROUND_6))
                    .build())
                .build())
            .build();

        PCSCase result = callMidEventHandler(caseData).getData();

        PrivateLandlordGroundsForPossession grounds = result.privateLandlordClaim().getGroundsForPossession();
        assertThat(grounds.getAdditionalMandatoryGrounds()).isEmpty();
        assertThat(result.getHasOtherAdditionalGrounds()).isNull();
        assertThat(grounds.getNoArrearsMandatoryGrounds())
            .containsExactly(PrivateLandlordAssuredMandatoryGround.GROUND_6);
    }

    @Test
    void shouldNotAskAPrivateLandlordsRegulatedExcludedOrOtherTenancyAboutRentArrearsFirst() {
        assertThat(event.getFields().getPageShowConditions().get("groundsForPossession"))
            .contains("tenancy_PrivateLandlordTypeOfTenancyLicence!=\"REGULATED_TENANCY\"",
                      "tenancy_PrivateLandlordTypeOfTenancyLicence!=\"EXCLUDED_TENANCY\"",
                      "tenancy_PrivateLandlordTypeOfTenancyLicence!=\"OTHER\"");
    }
}
