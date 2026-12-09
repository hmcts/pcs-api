package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordTenancyAnswersCleaner;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.testutil.DocumentTestData;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class TenancyLicenceDetailsPagePrivateLandlordTest extends BasePageTest {

    @BeforeEach
    void setUp() {
        setPageUnderTest(new TenancyLicenceDetailsPage(
            Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), ZoneId.of("Europe/London")),
            new TextAreaValidationService(),
            DocumentTestData.restrictionEnabledFileUploadValidationService(),
            new PrivateLandlordTenancyAnswersCleaner()));
    }

    @Test
    void shouldAskAPrivateLandlordTheirOwnTenancyTypesAndEveryoneElseTheCurrentOnes() {
        Map<String, Field<?, ?, ?, ?>> fields = fields();

        assertThat(fields.get("tenancy_TypeOfTenancyLicence").getShowCondition())
            .isEqualTo("claimantTypePrivateLandlord!=\"Yes\"");
        assertThat(fields.get("tenancy_PrivateLandlordTypeOfTenancyLicence").getShowCondition())
            .isEqualTo("claimantTypePrivateLandlord=\"Yes\"");
        assertThat(fields.get("tenancy_DetailsOfOtherTypeOfTenancyLicence").getShowCondition())
            .isEqualTo("tenancy_TypeOfTenancyLicence=\"OTHER\""
                           + " OR tenancy_PrivateLandlordTypeOfTenancyLicence=\"OTHER\"");
        assertThat(event.getFields().getPageShowConditions())
            .containsEntry("tenancyLicenceDetails", "legislativeCountry=\"England\"");
    }

    @Test
    void shouldOfferAPrivateLandlordTheirTypesInTheStoriesOrder() {
        assertThat(PrivateLandlordTenancyLicenceType.values())
            .extracting(PrivateLandlordTenancyLicenceType::getLabel)
            .containsExactly("Assured or assured periodic tenancy", "Excluded tenancy or licence",
                             "Regulated tenancy", "Other");
        assertThat(TenancyLicenceType.values())
            .extracting(TenancyLicenceType::getLabel)
            .containsExactly("Assured tenancy", "Secure tenancy", "Introductory tenancy", "Flexible tenancy",
                             "Demoted tenancy", "Other");
    }

    @Test
    void shouldDropTheOtherTypeDetailsAndTheSocialTypeForAPrivateLandlord() {
        PCSCase caseData = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .typeOfTenancyLicence(TenancyLicenceType.SECURE_TENANCY)
                                       .privateLandlordTypeOfTenancyLicence(
                                           PrivateLandlordTenancyLicenceType.REGULATED_TENANCY)
                                       .detailsOfOtherTypeOfTenancyLicence("Company let")
                                       .hasCopyOfTenancyLicence(VerticalYesNo.NO)
                                       .build())
            .build();

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        TenancyLicenceDetails tenancy = response.getData().getTenancyLicenceDetails();
        assertThat(response.getErrorMessageOverride()).isNull();
        assertThat(tenancy.getTypeOfTenancyLicence()).isNull();
        assertThat(tenancy.getDetailsOfOtherTypeOfTenancyLicence()).isNull();
        assertThat(tenancy.getPrivateLandlordTypeOfTenancyLicence())
            .isEqualTo(PrivateLandlordTenancyLicenceType.REGULATED_TENANCY);
    }

    @Test
    void shouldKeepTheOtherTypeDetailsForAPrivateLandlordsOtherTenancy() {
        PCSCase caseData = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .privateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.OTHER)
                                       .detailsOfOtherTypeOfTenancyLicence("Company let")
                                       .hasCopyOfTenancyLicence(VerticalYesNo.NO)
                                       .build())
            .build();

        TenancyLicenceDetails tenancy = callMidEventHandler(caseData).getData().getTenancyLicenceDetails();

        assertThat(tenancy.getDetailsOfOtherTypeOfTenancyLicence()).isEqualTo("Company let");
    }

    @Test
    void shouldDropAPrivateLandlordTypeLeftOnASocialLandlordsClaimAndKeepTheirAnswers() {
        PCSCase caseData = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.NO)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .typeOfTenancyLicence(TenancyLicenceType.OTHER)
                                       .privateLandlordTypeOfTenancyLicence(
                                           PrivateLandlordTenancyLicenceType.REGULATED_TENANCY)
                                       .detailsOfOtherTypeOfTenancyLicence("Company let")
                                       .hasCopyOfTenancyLicence(VerticalYesNo.NO)
                                       .build())
            .build();

        TenancyLicenceDetails tenancy = callMidEventHandler(caseData).getData().getTenancyLicenceDetails();

        assertThat(tenancy.getPrivateLandlordTypeOfTenancyLicence()).isNull();
        assertThat(tenancy.getTypeOfTenancyLicence()).isEqualTo(TenancyLicenceType.OTHER);
        assertThat(tenancy.getDetailsOfOtherTypeOfTenancyLicence()).isEqualTo("Company let");
    }

    private Map<String, Field<?, ?, ?, ?>> fields() {
        return event.getFields().getFields().stream()
            .map(fieldBuilder -> (Field<?, ?, ?, ?>) fieldBuilder.build())
            .collect(Collectors.toMap(Field::getId, Function.identity(), (first, second) -> first));
    }

}
