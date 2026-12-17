package uk.gov.hmcts.reform.pcs.ccd.page.paperscan;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.service.AddressValidator;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityStatus;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReviewScanPropertyTest {

    private static final LocalDate START = LocalDate.of(2019, 3, 1);

    private final AddressValidator addressValidator = mock(AddressValidator.class);
    private final EligibilityService eligibilityService = mock(EligibilityService.class);
    private final ReviewScanProperty underTest = new ReviewScanProperty(addressValidator, eligibilityService);

    @BeforeEach
    void setUp() {
        when(eligibilityService.checkEligibility(any(), any()))
            .thenReturn(EligibilityResult.builder().status(EligibilityStatus.ELIGIBLE).build());
    }

    @Test
    void shouldCopyTheScannedStartDateToTheWalesFieldsWhenTheCountryIsCorrectedToWales() {
        // Given
        PCSCase caseData = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.WALES)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder().tenancyLicenceDate(START).build())
            .build();

        // When
        PCSCase result = midEvent(caseData);

        // Then
        assertThat(result.getOccupationLicenceDetailsWales().getLicenceStartDate()).isEqualTo(START);
    }

    @Test
    void shouldNotReplaceAWalesStartDateThatIsAlreadySet() {
        // Given
        LocalDate chosen = LocalDate.of(2020, 1, 1);
        PCSCase caseData = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.WALES)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder().tenancyLicenceDate(START).build())
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder().licenceStartDate(chosen).build())
            .build();

        // When
        PCSCase result = midEvent(caseData);

        // Then
        assertThat(result.getOccupationLicenceDetailsWales().getLicenceStartDate()).isEqualTo(chosen);
    }

    @Test
    void shouldCopyTheWalesStartDateBackWhenTheCountryIsCorrectedToEngland() {
        // Given
        PCSCase caseData = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder().licenceStartDate(START).build())
            .build();

        // When
        PCSCase result = midEvent(caseData);

        // Then
        assertThat(result.getTenancyLicenceDetails().getTenancyLicenceDate()).isEqualTo(START);
    }

    @Test
    void shouldRejectAnInvalidPropertyAddressAsTheOnlinePageDoes() {
        // Given
        AddressUK address = AddressUK.builder().postCode("NOT A POSTCODE").build();
        PCSCase caseData = PCSCase.builder().propertyAddress(address).build();
        when(addressValidator.validateAddressFields(address)).thenReturn(List.of("Enter a valid postcode"));

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = respond(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).isEqualTo("Enter a valid postcode");
    }

    @Test
    void shouldRequireTheCountryToBeOneOfThoseABorderPostcodeCovers() {
        // Given
        AddressUK address = AddressUK.builder().postCode("SY13 3AA").build();
        PCSCase caseData = PCSCase.builder().propertyAddress(address)
            .legislativeCountry(LegislativeCountry.WALES).build();
        when(eligibilityService.checkEligibility("SY13 3AA", null)).thenReturn(EligibilityResult.builder()
            .status(EligibilityStatus.LEGISLATIVE_COUNTRY_REQUIRED)
            .legislativeCountries(List.of(LegislativeCountry.ENGLAND, LegislativeCountry.SCOTLAND)).build());

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = respond(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).contains("England and Scotland");
    }

    @Test
    void shouldAcceptABorderPostcodeWithOneOfItsCountries() {
        // Given
        AddressUK address = AddressUK.builder().postCode("SY13 3AA").build();
        PCSCase caseData = PCSCase.builder().propertyAddress(address)
            .legislativeCountry(LegislativeCountry.WALES).build();
        when(eligibilityService.checkEligibility("SY13 3AA", null)).thenReturn(EligibilityResult.builder()
            .status(EligibilityStatus.LEGISLATIVE_COUNTRY_REQUIRED)
            .legislativeCountries(List.of(LegislativeCountry.ENGLAND, LegislativeCountry.WALES)).build());

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = respond(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).isNull();
        assertThat(response.getData()).isSameAs(caseData);
    }

    @Test
    void shouldOnlyAcceptEnglandOrWales() {
        // Given
        AddressUK address = AddressUK.builder().postCode("EH1 1AA").build();
        PCSCase caseData = PCSCase.builder().propertyAddress(address)
            .legislativeCountry(LegislativeCountry.SCOTLAND).build();

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = respond(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).isEqualTo("The property must be located in England or Wales");
    }

    @Test
    void shouldRejectACountryThatDoesNotMatchThePostcode() {
        // Given
        AddressUK address = AddressUK.builder().postCode("CF10 1AA").build();
        PCSCase caseData = PCSCase.builder().propertyAddress(address)
            .legislativeCountry(LegislativeCountry.ENGLAND).build();
        when(eligibilityService.checkEligibility("CF10 1AA", null)).thenReturn(EligibilityResult.builder()
            .status(EligibilityStatus.ELIGIBLE).legislativeCountry(LegislativeCountry.WALES).build());

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = respond(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).isEqualTo("This postcode is in Wales");
    }

    @Test
    void shouldBlockAPostcodeWithNoCourt() {
        // Given
        AddressUK address = AddressUK.builder().postCode("ZZ1 1AA").build();
        PCSCase caseData = PCSCase.builder().propertyAddress(address)
            .legislativeCountry(LegislativeCountry.ENGLAND).build();
        when(eligibilityService.checkEligibility("ZZ1 1AA", null))
            .thenReturn(EligibilityResult.builder().status(EligibilityStatus.NO_MATCH_FOUND).build());

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = respond(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).contains("cannot determine which court");
    }

    @Test
    void shouldBlockAPostcodeWithSeveralCourts() {
        // Given
        AddressUK address = AddressUK.builder().postCode("ZZ1 1AA").build();
        PCSCase caseData = PCSCase.builder().propertyAddress(address)
            .legislativeCountry(LegislativeCountry.ENGLAND).build();
        when(eligibilityService.checkEligibility("ZZ1 1AA", null))
            .thenReturn(EligibilityResult.builder().status(EligibilityStatus.MULTIPLE_MATCHES_FOUND).build());

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = respond(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).contains("cannot determine which court");
    }

    @Test
    void shouldBlockABorderPostcodeWithNoCourtInTheChosenCountry() {
        // Given
        AddressUK address = AddressUK.builder().postCode("SY13 3AA").build();
        PCSCase caseData = PCSCase.builder().propertyAddress(address)
            .legislativeCountry(LegislativeCountry.WALES).build();
        when(eligibilityService.checkEligibility("SY13 3AA", null)).thenReturn(EligibilityResult.builder()
            .status(EligibilityStatus.LEGISLATIVE_COUNTRY_REQUIRED)
            .legislativeCountries(List.of(LegislativeCountry.ENGLAND, LegislativeCountry.WALES)).build());
        when(eligibilityService.checkEligibility("SY13 3AA", LegislativeCountry.WALES))
            .thenReturn(EligibilityResult.builder().status(EligibilityStatus.NO_MATCH_FOUND).build());

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = respond(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).contains("cannot determine which court");
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> respond(PCSCase caseData) {
        CaseDetails<PCSCase, State> details = new CaseDetails<>();
        details.setData(caseData);
        return underTest.midEvent(details, null);
    }

    private PCSCase midEvent(PCSCase caseData) {
        CaseDetails<PCSCase, State> details = new CaseDetails<>();
        details.setData(caseData);
        return underTest.midEvent(details, null).getData();
    }
}
