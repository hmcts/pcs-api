package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.testutil.DocumentTestData;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class OccupationLicenceDetailsWalesPagePrivateLandlordTest extends BasePageTest {

    @BeforeEach
    void setUp() {
        setPageUnderTest(new OccupationLicenceDetailsWalesPage(
            Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), ZoneId.of("Europe/London")),
            new TextAreaValidationService(),
            DocumentTestData.restrictionEnabledFileUploadValidationService()));
    }

    @ParameterizedTest
    @CsvSource({"Yes, OTHER, YES", "Yes, STANDARD_CONTRACT, NO", "No, OTHER, NO"})
    void shouldOfferTheFiveGroundListOnlyToAPrivateLandlordsOtherContract(
        String privateLandlord, OccupationLicenceTypeWales contractType, YesOrNo expected) {
        PCSCase caseData = caseWith(YesOrNo.valueOf(privateLandlord.toUpperCase()), contractType);

        PCSCase result = callMidEventHandler(caseData).getData();

        assertThat(result.privateLandlordClaim().getShowPrivateLandlordOtherContractGroundsWales()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"OTHER", "SECURE_CONTRACT"})
    void shouldDropAPrivateLandlordsStandardContractGroundsWhenTheContractTypeChanges(
        OccupationLicenceTypeWales contractType) {
        PCSCase caseData = caseWith(YesOrNo.YES, contractType);

        PCSCase result = callMidEventHandler(caseData).getData();

        assertThat(result.getGroundsForPossessionWales().getDiscretionaryGrounds()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"STANDARD_CONTRACT"})
    void shouldDropAPrivateLandlordsOtherContractGroundsWhenTheContractTypeChanges(
        OccupationLicenceTypeWales contractType) {
        PCSCase caseData = caseWith(YesOrNo.YES, contractType);

        PCSCase result = callMidEventHandler(caseData).getData();

        assertThat(result.privateLandlordClaim().getPrivateLandlordOtherContractGroundsWales()).isEmpty();
        assertThat(result.getGroundsForPossessionWales().getDiscretionaryGrounds())
            .containsExactly(DiscretionaryGroundWales.RENT_ARREARS_S157);
    }

    @ParameterizedTest
    @CsvSource({"OTHER"})
    void shouldLeaveASocialLandlordsGroundsAsTheyAre(OccupationLicenceTypeWales contractType) {
        PCSCase caseData = caseWith(YesOrNo.NO, contractType);

        PCSCase result = callMidEventHandler(caseData).getData();

        assertThat(result.getGroundsForPossessionWales().getDiscretionaryGrounds())
            .containsExactly(DiscretionaryGroundWales.RENT_ARREARS_S157);
    }

    private static PCSCase caseWith(YesOrNo privateLandlord, OccupationLicenceTypeWales contractType) {
        return PCSCase.builder()
            .claimantTypePrivateLandlord(privateLandlord)
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
                                               .occupationLicenceTypeWales(contractType)
                                               .otherLicenceTypeDetails("Supported")
                                               .build())
            .groundsForPossessionWales(GroundsForPossessionWales.builder()
                                           .discretionaryGrounds(Set.of(DiscretionaryGroundWales.RENT_ARREARS_S157))
                                           .build())
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .privateLandlordOtherContractGroundsWales(Set.of(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL))
                .build())
            .build();
    }

}
