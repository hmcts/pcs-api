package uk.gov.hmcts.reform.pcs.paperscan.review;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.service.AddressValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.DefendantValidator;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Address;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.DailyRate;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Defendant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Rent;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Tenancy;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityStatus;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaperClaimReviewValidatorTest {

    private static final Address ADDRESS = new Address("14 Acacia Avenue", "", "", "Manchester", "", "M21 9TB");

    @Mock
    private AddressValidator addressValidator;
    @Mock
    private DefendantValidator defendantValidator;
    @Mock
    private EligibilityService eligibilityService;

    private PaperClaimReviewValidator underTest;

    @BeforeEach
    void setUp() {
        underTest = new PaperClaimReviewValidator(addressValidator, defendantValidator, eligibilityService);
        lenient().when(addressValidator.validateAddressFields(any(AddressUK.class))).thenReturn(List.of());
        lenient().when(defendantValidator.validateDefendant1(any(), anyBoolean())).thenReturn(List.of());
        lenient().when(eligibilityService.checkEligibility(any(), any())).thenReturn(
            EligibilityResult.builder().status(EligibilityStatus.ELIGIBLE)
                .legislativeCountry(LegislativeCountry.ENGLAND).build());
    }

    @Test
    void shouldAcceptAClaimThatIsComplete() {
        assertThat(underTest.validate(valid())).isEmpty();
    }

    @Test
    void shouldGiveTheOnlinePageAddressErrors() {
        // Given
        when(addressValidator.validateAddressFields(any(AddressUK.class)))
            .thenReturn(List.of("Enter a valid postcode"));

        // When / Then
        assertThat(underTest.validate(valid())).containsExactly("Enter a valid postcode");
    }

    @Test
    void shouldAcceptOnlyEnglandOrWales() {
        assertThat(underTest.validate(with(valid(), "SCOTLAND", "PRIVATE_LANDLORD")))
            .containsExactly("The property must be located in England or Wales.");
        assertThat(underTest.validate(with(valid(), null, "PRIVATE_LANDLORD")))
            .containsExactly("Select the country the property is in.");
    }

    @Test
    void shouldRefuseAPostcodeWithNoCourt() {
        // Given
        when(eligibilityService.checkEligibility("M21 9TB", null))
            .thenReturn(EligibilityResult.builder().status(EligibilityStatus.NO_MATCH_FOUND).build());

        // When / Then
        assertThat(underTest.validate(valid())).containsExactly(PaperClaimReviewValidator.NO_COURT_FOR_POSTCODE);
    }

    @Test
    void shouldRefuseACountryThatIsNotThePostcodes() {
        // Given
        when(eligibilityService.checkEligibility("M21 9TB", null)).thenReturn(EligibilityResult.builder()
            .status(EligibilityStatus.ELIGIBLE).legislativeCountry(LegislativeCountry.WALES).build());

        // When / Then
        assertThat(underTest.validate(valid())).containsExactly("This postcode is in Wales.");
    }

    @Test
    void shouldRequireTheCountryOfABorderPostcodeToBeOneItBorders() {
        // Given
        when(eligibilityService.checkEligibility("M21 9TB", null)).thenReturn(EligibilityResult.builder()
            .status(EligibilityStatus.LEGISLATIVE_COUNTRY_REQUIRED)
            .legislativeCountries(List.of(LegislativeCountry.WALES, LegislativeCountry.SCOTLAND)).build());

        // When / Then
        assertThat(underTest.validate(valid())).singleElement().asString().contains("border of Wales and Scotland");
    }

    @Test
    void shouldRefuseABorderPostcodeWithNoCourtInTheChosenCountry() {
        // Given
        when(eligibilityService.checkEligibility("M21 9TB", null)).thenReturn(EligibilityResult.builder()
            .status(EligibilityStatus.LEGISLATIVE_COUNTRY_REQUIRED)
            .legislativeCountries(List.of(LegislativeCountry.ENGLAND, LegislativeCountry.WALES)).build());
        when(eligibilityService.checkEligibility("M21 9TB", LegislativeCountry.ENGLAND))
            .thenReturn(EligibilityResult.builder().status(EligibilityStatus.NO_MATCH_FOUND).build());

        // When / Then
        assertThat(underTest.validate(valid())).containsExactly(PaperClaimReviewValidator.NO_COURT_FOR_POSTCODE);
    }

    @Test
    void shouldRequireTheClaimantNameAndAValidType() {
        assertThat(underTest.validate(withClaimant(valid(), " ", null)))
            .containsExactly("Enter the claimant's name.", "Select the type of claimant.");
        assertThat(underTest.validate(withClaimant(valid(), "Priya Raman", "COMMUNITY_LANDLORD")))
            .containsExactly("The claimant type Community landlord is not available for a property in England.");
        assertThat(underTest.validate(withClaimant(valid(), "Priya Raman", "NONSENSE")))
            .containsExactly("Select a type of claimant from the list.");
    }

    @Test
    void shouldRequireAtLeastOneDefendant() {
        assertThat(underTest.validate(withDefendants(valid(), List.of())))
            .containsExactly("Add at least one defendant.");
    }

    @Test
    void shouldRequireWhatTheOnlineDefendantPageRequires() {
        // Given
        Defendant noName = new Defendant(true, "", "Kowalski", true, true, null);
        Defendant noAddress = new Defendant(true, "Elena", "Kowalska", true, false, null);

        // When
        List<String> errors = underTest.validate(withDefendants(valid(), List.of(noName, noAddress)));

        // Then
        assertThat(errors).containsExactly("Enter the first and last name of defendant 1.",
                                           "Enter the address for service of defendant 2.");
    }

    @Test
    void shouldRunTheOnlineDefendantValidationOnEveryDefendant() {
        // Given
        Defendant first = new Defendant(true, "Tomasz", "Kowalski", true, false, ADDRESS);
        Defendant second = new Defendant(false, null, null, false, null, null);
        when(defendantValidator.validateDefendant1(any(DefendantDetails.class), eq(true)))
            .thenReturn(List.of("Enter a valid postcode"));
        when(defendantValidator.validateAdditionalDefendants(any())).thenReturn(List.of("Town or City is required"));

        // When
        List<String> errors = underTest.validate(withDefendants(valid(), List.of(first, second)));

        // Then
        assertThat(errors).containsExactly("Enter a valid postcode", "Town or City is required");
        verify(defendantValidator).validateAdditionalDefendants(any());
    }

    @Test
    void shouldRequireTheRentAndHowOftenItIsPaid() {
        assertThat(underTest.validate(withRent(valid(), new Rent(null, null, null, null), null)))
            .containsExactly("Enter the rent as an amount in pounds.", "Select how often the rent is paid.");
        assertThat(underTest.validate(withRent(valid(), new Rent("12 50", "MONTHLY", null, null),
                                               new DailyRate(null, true, null))))
            .containsExactly("Enter the rent as an amount in pounds, for example 650.00.");
    }

    @Test
    void shouldAskWhetherTheDailyChargeIsCorrectForAFixedFrequency() {
        assertThat(underTest.validate(withRent(valid(), new Rent("650.00", "MONTHLY", null, null),
                                               new DailyRate("21.37", null, null))))
            .containsExactly("Say whether the amount per day that unpaid rent should be charged at is correct.");
        assertThat(underTest.validate(withRent(valid(), new Rent("650.00", "MONTHLY", null, null),
                                               new DailyRate("21.37", false, " "))))
            .containsExactly("Enter the amount per day that unpaid rent should be charged at, in pounds.");
    }

    @Test
    void shouldRequireHowOftenAndTheDailyChargeForAnotherFrequency() {
        assertThat(underTest.validate(withRent(valid(), new Rent("650.00", "OTHER", "", null), null)))
            .containsExactly("Enter how often the rent is paid, in up to 60 characters.",
                             "Enter the amount per day that unpaid rent should be charged at, in pounds.");
        assertThat(underTest.validate(withRent(valid(), new Rent("650.00", "OTHER", "every 4 weeks", "21.37"), null)))
            .isEmpty();
    }

    @Test
    void shouldRequireTheTenancyTypeForTheCountryAndDetailsForOther() {
        assertThat(underTest.validate(withTenancy(valid(), new Tenancy(null, null, null, null, null))))
            .containsExactly("Select the type of tenancy or licence.");
        assertThat(underTest.validate(withTenancy(valid(), new Tenancy("OTHER", " ", null, null, null))))
            .containsExactly("Give details of the type of tenancy or licence.");
        assertThat(underTest.validate(withTenancy(valid(), new Tenancy("ASSURED_TENANCY", null, null, null,
                                                                       "2019-02-31"))))
            .containsExactly("Enter the date the tenancy or licence began as a real date.");
    }

    @Test
    void shouldRequireTheWelshTypeForAPropertyInWales() {
        // Given
        when(eligibilityService.checkEligibility("M21 9TB", null)).thenReturn(EligibilityResult.builder()
            .status(EligibilityStatus.ELIGIBLE).legislativeCountry(LegislativeCountry.WALES).build());
        PaperClaimReviewRequest wales = with(valid(), "WALES", "PRIVATE_LANDLORD");

        // When / Then
        assertThat(underTest.validate(wales)).containsExactly("Select the type of occupation contract or licence.");
        assertThat(underTest.validate(withTenancy(wales, new Tenancy(null, null, "OTHER", "", null))))
            .containsExactly("Give details of the type of occupation contract or licence.");
        assertThat(underTest.validate(withTenancy(wales, new Tenancy(null, null, "STANDARD_CONTRACT", null, null))))
            .isEmpty();
    }

    @Test
    void shouldRequireTheArrearsToBeAnAmountWhenGiven() {
        assertThat(underTest.validate(withArrears(valid(), "1250.555")))
            .containsExactly("Enter the total arrears as an amount in pounds, for example 1250.50.");
        assertThat(underTest.validate(withArrears(valid(), null))).isEmpty();
    }

    private static PaperClaimReviewRequest valid() {
        return PaperClaimReviewServiceTest.validRequest();
    }

    private static PaperClaimReviewRequest with(PaperClaimReviewRequest r, String country, String type) {
        return new PaperClaimReviewRequest(r.propertyAddress(), country, r.claimantName(), type, r.defendants(),
                                           r.tenancy(), r.rent(), r.dailyRate(), r.arrearsTotal());
    }

    private static PaperClaimReviewRequest withClaimant(PaperClaimReviewRequest r, String name, String type) {
        return new PaperClaimReviewRequest(r.propertyAddress(), r.legislativeCountry(), name, type, r.defendants(),
                                           r.tenancy(), r.rent(), r.dailyRate(), r.arrearsTotal());
    }

    private static PaperClaimReviewRequest withDefendants(PaperClaimReviewRequest r, List<Defendant> defendants) {
        return new PaperClaimReviewRequest(r.propertyAddress(), r.legislativeCountry(), r.claimantName(),
                                           r.claimantType(), defendants, r.tenancy(), r.rent(), r.dailyRate(),
                                           r.arrearsTotal());
    }

    private static PaperClaimReviewRequest withRent(PaperClaimReviewRequest r, Rent rent, DailyRate dailyRate) {
        return new PaperClaimReviewRequest(r.propertyAddress(), r.legislativeCountry(), r.claimantName(),
                                           r.claimantType(), r.defendants(), r.tenancy(), rent, dailyRate,
                                           r.arrearsTotal());
    }

    private static PaperClaimReviewRequest withTenancy(PaperClaimReviewRequest r, Tenancy tenancy) {
        return new PaperClaimReviewRequest(r.propertyAddress(), r.legislativeCountry(), r.claimantName(),
                                           r.claimantType(), r.defendants(), tenancy, r.rent(), r.dailyRate(),
                                           r.arrearsTotal());
    }

    private static PaperClaimReviewRequest withArrears(PaperClaimReviewRequest r, String arrears) {
        return new PaperClaimReviewRequest(r.propertyAddress(), r.legislativeCountry(), r.claimantName(),
                                           r.claimantType(), r.defendants(), r.tenancy(), r.rent(), r.dailyRate(),
                                           arrears);
    }
}
