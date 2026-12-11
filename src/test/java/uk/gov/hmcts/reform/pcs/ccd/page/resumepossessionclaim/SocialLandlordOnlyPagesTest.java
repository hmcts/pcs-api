package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.ProhibitedConductWales;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static org.mockito.Mockito.mock;

class SocialLandlordOnlyPagesTest extends BasePageTest {

    private static final String NOT_PRIVATE_LANDLORD = "claimantTypePrivateLandlord!=\"Yes\"";

    @ParameterizedTest
    @MethodSource("socialLandlordOnlyPages")
    void shouldHidePageForPrivateLandlord(CcdPageConfiguration page, String pageId, String expectedShowCondition) {
        // Given
        setPageUnderTest(page);

        // Then
        assertThat(event.getFields().getPageShowConditions()).containsEntry(pageId, expectedShowCondition);
    }

    private static Stream<Arguments> socialLandlordOnlyPages() {
        TextAreaValidationService textAreaValidationService = mock(TextAreaValidationService.class);

        return Stream.of(
            argumentSet("Pre-action protocol",
                        new PreActionProtocol(textAreaValidationService), "preActionProtocol",
                        NOT_PRIVATE_LANDLORD),
            argumentSet("Alternatives to possession",
                        new AlternativesToPossessionOptions(), "alternativesToPossession",
                        "legislativeCountry!=\"Wales\" AND " + NOT_PRIVATE_LANDLORD),
            argumentSet("Suspension of right to buy Housing Act",
                        new SuspensionOfRightToBuyHousingActOptions(), "suspensionOfRightToBuyHousingActOptions",
                        "suspensionOfRTB_ShowHousingActsPage=\"Yes\" AND " + NOT_PRIVATE_LANDLORD),
            argumentSet("Suspension of right to buy reason",
                        new SuspensionOfRightToBuyOrderReason(textAreaValidationService),
                        "suspensionOfRightToBuyOrderReason",
                        "alternativesToPossession=\"SUSPENSION_OF_RIGHT_TO_BUY\" AND " + NOT_PRIVATE_LANDLORD),
            argumentSet("Demotion of tenancy Housing Act",
                        new DemotionOfTenancyHousingActOptions(), "demotionOfTenancyHousingActOptions",
                        "demotionOfTenancy_ShowHousingActsPage=\"Yes\" AND " + NOT_PRIVATE_LANDLORD),
            argumentSet("Suspension and demotion Housing Acts",
                        new SuspensionToBuyDemotionOfTenancyActs(), "suspensionToBuyDemotionOfTenancyActs",
                        "suspensionToBuyDemotionOfTenancyPages=\"Yes\" AND " + NOT_PRIVATE_LANDLORD),
            argumentSet("Statement of express terms",
                        new StatementOfExpressTerms(textAreaValidationService), "statementOfExpressTerms",
                        "(demotionOfTenancy_ShowHousingActsPage=\"Yes\""
                            + " OR suspensionToBuyDemotionOfTenancyPages=\"Yes\") AND " + NOT_PRIVATE_LANDLORD),
            argumentSet("Demotion of tenancy reason",
                        new DemotionOfTenancyOrderReason(textAreaValidationService), "demotionOfTenancyOrderReason",
                        "demotionOfTenancy_ShowHousingActsPage=\"Yes\" AND " + NOT_PRIVATE_LANDLORD),
            argumentSet("Suspension and demotion reasons",
                        new SuspensionToBuyDemotionOfTenancyOrderReasons(textAreaValidationService),
                        "suspensionToBuyDemotionOfTenancyOrderReasons",
                        "suspensionToBuyDemotionOfTenancyPages=\"Yes\" AND " + NOT_PRIVATE_LANDLORD),
            argumentSet("Prohibited conduct standard contract",
                        new ProhibitedConductWales(textAreaValidationService), "prohibitedConductWales",
                        "legislativeCountry=\"Wales\" AND " + NOT_PRIVATE_LANDLORD)
        );
    }

}
