package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.page.ShowConditionEvaluator;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.AdditionalClaimantsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.AssuredNoArrearsGroundsForPossessionPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.GroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.IntroductoryDemotedOrOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.IntroductoryDemotedOtherGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.NoRentArrearsGroundsForPossessionReason;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.RentArrearsGroundForPossessionAdditionalGrounds;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.RentArrearsGroundsForPossessionPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.RentArrearsGroundsForPossessionReasons;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.SecureOrFlexibleGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.util.PossessionGroundsValidationUtil;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.GroundsForPossessionWalesPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.PrivateLandlordOtherContractGroundsWalesPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.PrivateLandlordOtherContractReasonsWalesPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.SecureContractGroundsForPossessionWalesPage;
import uk.gov.hmcts.reform.pcs.ccd.service.AddressValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordTenancyAnswersCleaner;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static org.mockito.Mockito.mock;

/**
 * Which of the grounds pages and the additional claimants page Manage Case shows, worked out from their show
 * conditions, for a social landlord with the flag off and on, and for a private landlord.
 */
class PrivateLandlordPageVisibilityTest extends BasePageTest {

    private static final String FLAG_OFF = null;
    private static final String SOCIAL_LANDLORD = "No";
    private static final String PRIVATE_LANDLORD = "Yes";

    private final Map<String, String> pageShowConditions = new LinkedHashMap<>();

    @BeforeEach
    void setUp() {
        TextAreaValidationService textAreaValidationService = mock(TextAreaValidationService.class);
        PossessionGroundsValidationUtil validationUtil = new PossessionGroundsValidationUtil(textAreaValidationService);
        List<CcdPageConfiguration> pages = List.of(
            new AdditionalClaimantsPage(mock(AddressValidator.class)),
            new SecureOrFlexibleGroundsForPossession(validationUtil),
            new IntroductoryDemotedOrOtherGroundsForPossession(textAreaValidationService),
            new IntroductoryDemotedOtherGroundsReasons(textAreaValidationService),
            new GroundsForPossession(new PrivateLandlordTenancyAnswersCleaner()),
            new RentArrearsGroundsForPossessionPage(),
            new RentArrearsGroundForPossessionAdditionalGrounds(validationUtil),
            new PrivateLandlordAssuredAdditionalGroundsPage(validationUtil),
            new RentArrearsGroundsForPossessionReasons(textAreaValidationService),
            new AssuredNoArrearsGroundsForPossessionPage(validationUtil),
            new PrivateLandlordAssuredNoArrearsGroundsPage(validationUtil),
            new NoRentArrearsGroundsForPossessionReason(textAreaValidationService),
            new PrivateLandlordAssuredGroundsReasonsPage(textAreaValidationService),
            new PrivateLandlordRegulatedGroundsPage(textAreaValidationService),
            new PrivateLandlordRegulatedOwedRentPage(),
            new PrivateLandlordRegulatedGroundsReasonsPage(textAreaValidationService),
            new GroundsForPossessionWalesPage(textAreaValidationService),
            new SecureContractGroundsForPossessionWalesPage(textAreaValidationService),
            new PrivateLandlordOtherContractGroundsWalesPage(),
            new PrivateLandlordOtherContractReasonsWalesPage(textAreaValidationService)
        );
        for (CcdPageConfiguration page : pages) {
            setPageUnderTest(page);
            pageShowConditions.putAll(event.getFields().getPageShowConditions());
        }
    }

    @ParameterizedTest
    @MethodSource("journeys")
    void shouldShowOnlyThePagesOfTheJourney(Map<String, Object> caseData, Set<String> expectedPages) {
        Set<String> shownPages = pageShowConditions.entrySet().stream()
            .filter(entry -> ShowConditionEvaluator.matches(entry.getValue(), caseData))
            .map(Map.Entry::getKey)
            .collect(Collectors.toCollection(TreeSet::new));

        assertThat(shownPages).containsExactlyInAnyOrderElementsOf(expectedPages);
    }

    private static Stream<Arguments> journeys() {
        return Stream.of(
            argumentSet("Social landlord, flag off, assured with additional grounds",
                        england(FLAG_OFF, "tenancy_TypeOfTenancyLicence", "ASSURED_TENANCY",
                                "claimDueToRentArrears", "Yes", "hasOtherAdditionalGrounds", "Yes"),
                        Set.of("groundsForPossession", "groundForPossessionRentArrears",
                               "groundForPossessionAdditionalGrounds", "rentArrearsGroundsForPossessionReasons")),
            argumentSet("Social landlord, flag on, assured with additional grounds",
                        england(SOCIAL_LANDLORD, "tenancy_TypeOfTenancyLicence", "ASSURED_TENANCY",
                                "claimDueToRentArrears", "Yes", "hasOtherAdditionalGrounds", "Yes"),
                        Set.of("groundsForPossession", "groundForPossessionRentArrears",
                               "groundForPossessionAdditionalGrounds", "rentArrearsGroundsForPossessionReasons")),
            argumentSet("Social landlord, assured, no rent arrears",
                        england(SOCIAL_LANDLORD, "tenancy_TypeOfTenancyLicence", "ASSURED_TENANCY",
                                "claimDueToRentArrears", "No", "noRentArrears_ShowGroundReasonPage", "Yes"),
                        Set.of("groundsForPossession", "assuredNoArrearsGroundsForPossession",
                               "noRentArrearsGroundsForPossessionReason")),
            argumentSet("Social landlord, flag off, other tenancy",
                        england(FLAG_OFF, "tenancy_TypeOfTenancyLicence", "OTHER",
                                "showIntroductoryDemotedOtherGroundReasonPage", "Yes"),
                        Set.of("introductoryDemotedOrOtherGroundsForPossession",
                               "introductoryDemotedOtherGroundsReasons")),
            argumentSet("Social landlord, secure tenancy",
                        england(SOCIAL_LANDLORD, "tenancy_TypeOfTenancyLicence", "SECURE_TENANCY"),
                        Set.of("secureOrFlexibleGroundsForPossession")),
            argumentSet("Private landlord, assured with rent arrears and additional grounds",
                        england(PRIVATE_LANDLORD, "tenancy_PrivateLandlordTypeOfTenancyLicence", "ASSURED_TENANCY",
                                "claimDueToRentArrears", "Yes", "hasOtherAdditionalGrounds", "Yes",
                                "plGrounds_ShowAssuredReasonsPage", "Yes"),
                        Set.of("groundsForPossession", "groundForPossessionRentArrears",
                               "privateLandlordAssuredAdditionalGrounds", "privateLandlordAssuredGroundsReasons")),
            argumentSet("Private landlord, assured with rent arrears grounds only",
                        england(PRIVATE_LANDLORD, "tenancy_PrivateLandlordTypeOfTenancyLicence", "ASSURED_TENANCY",
                                "claimDueToRentArrears", "Yes", "hasOtherAdditionalGrounds", "No",
                                "plGrounds_ShowAssuredReasonsPage", "Yes"),
                        Set.of("groundsForPossession", "groundForPossessionRentArrears")),
            argumentSet("Private landlord, assured, no rent arrears",
                        england(PRIVATE_LANDLORD, "tenancy_PrivateLandlordTypeOfTenancyLicence", "ASSURED_TENANCY",
                                "claimDueToRentArrears", "No", "plGrounds_ShowAssuredReasonsPage", "Yes"),
                        Set.of("groundsForPossession", "privateLandlordAssuredNoArrearsGrounds",
                               "privateLandlordAssuredGroundsReasons")),
            argumentSet("Private landlord, assured, only rent arrears grounds without rent arrears",
                        england(PRIVATE_LANDLORD, "tenancy_PrivateLandlordTypeOfTenancyLicence", "ASSURED_TENANCY",
                                "claimDueToRentArrears", "No", "plGrounds_ShowAssuredReasonsPage", "No"),
                        Set.of("groundsForPossession", "privateLandlordAssuredNoArrearsGrounds")),
            argumentSet("Private landlord, regulated with Ground 1",
                        england(PRIVATE_LANDLORD, "tenancy_PrivateLandlordTypeOfTenancyLicence", "REGULATED_TENANCY",
                                "plGrounds_RegulatedDiscretionaryGrounds", List.of("REGULATED_GROUND_1"),
                                "plGrounds_ShowRegulatedReasonsPage", "Yes"),
                        Set.of("privateLandlordRegulatedGrounds", "privateLandlordRegulatedOwedRent",
                               "privateLandlordRegulatedGroundsReasons")),
            argumentSet("Private landlord, regulated with Others only",
                        england(PRIVATE_LANDLORD, "tenancy_PrivateLandlordTypeOfTenancyLicence", "REGULATED_TENANCY",
                                "plGrounds_RegulatedMandatoryGrounds", List.of("OTHERS"),
                                "plGrounds_ShowRegulatedReasonsPage", "No"),
                        Set.of("privateLandlordRegulatedGrounds")),
            argumentSet("Private landlord, excluded tenancy",
                        england(PRIVATE_LANDLORD, "tenancy_PrivateLandlordTypeOfTenancyLicence", "EXCLUDED_TENANCY",
                                "showIntroductoryDemotedOtherGroundReasonPage", "Yes"),
                        Set.of("introductoryDemotedOrOtherGroundsForPossession",
                               "introductoryDemotedOtherGroundsReasons")),
            argumentSet("Private landlord, other tenancy",
                        england(PRIVATE_LANDLORD, "tenancy_PrivateLandlordTypeOfTenancyLicence", "OTHER",
                                "showIntroductoryDemotedOtherGroundReasonPage", "Yes"),
                        Set.of("introductoryDemotedOrOtherGroundsForPossession",
                               "introductoryDemotedOtherGroundsReasons")),
            argumentSet("Private landlord for a client",
                        england(PRIVATE_LANDLORD, "claimMadeFor", "A_CLIENT"),
                        Set.of("additionalClaimants", "groundsForPossession")),
            argumentSet("Private landlord for my organisation",
                        england(PRIVATE_LANDLORD, "claimMadeFor", "MY_ORGANISATION"),
                        Set.of("groundsForPossession")),
            argumentSet("Social landlord for a client",
                        england(SOCIAL_LANDLORD, "claimMadeFor", "A_CLIENT"),
                        Set.of("groundsForPossession")),
            argumentSet("Social landlord, flag off, standard contract in Wales",
                        wales(FLAG_OFF, "occupationLicenceTypeWales", "STANDARD_CONTRACT"),
                        Set.of("groundsForPossessionWales")),
            argumentSet("Social landlord, other contract in Wales",
                        wales(SOCIAL_LANDLORD, "occupationLicenceTypeWales", "OTHER"),
                        Set.of("groundsForPossessionWales")),
            argumentSet("Private landlord, standard contract in Wales",
                        wales(PRIVATE_LANDLORD, "occupationLicenceTypeWales", "STANDARD_CONTRACT",
                              "showPrivateLandlordOtherContractGroundsWales", "No"),
                        Set.of("groundsForPossessionWales")),
            argumentSet("Private landlord, secure contract in Wales",
                        wales(PRIVATE_LANDLORD, "occupationLicenceTypeWales", "SECURE_CONTRACT",
                              "showPrivateLandlordOtherContractGroundsWales", "No"),
                        Set.of("secureOrFlexibleGroundsForPossessionWales")),
            argumentSet("Private landlord, other contract in Wales",
                        wales(PRIVATE_LANDLORD, "occupationLicenceTypeWales", "OTHER",
                              "showPrivateLandlordOtherContractGroundsWales", "Yes",
                              "showPrivateLandlordOtherContractReasonsWales", "Yes"),
                        Set.of("privateLandlordOtherContractGroundsWales", "privateLandlordOtherContractReasonsWales"))
        );
    }

    private static Map<String, Object> england(String claimantTypePrivateLandlord, Object... fields) {
        return caseData("England", claimantTypePrivateLandlord, fields);
    }

    private static Map<String, Object> wales(String claimantTypePrivateLandlord, Object... fields) {
        return caseData("Wales", claimantTypePrivateLandlord, fields);
    }

    private static Map<String, Object> caseData(String country, String claimantTypePrivateLandlord,
                                                Object... fields) {
        Map<String, Object> data = new HashMap<>();
        data.put("legislativeCountry", country);
        data.put("claimMadeFor", "MY_ORGANISATION");
        if (claimantTypePrivateLandlord != null) {
            data.put("claimantTypePrivateLandlord", claimantTypePrivateLandlord);
        }
        for (int index = 0; index < fields.length; index += 2) {
            data.put((String) fields[index], fields[index + 1]);
        }
        return data;
    }

}
