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
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Claimant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.DailyRate;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Defendant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Fees;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Rent;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.StatementOfTruth;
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
        assertThat(underTest.validate(withClaimant(valid(), null, null)))
            .containsExactly("Say whether the claimant is a person or an organisation.",
                             "Select the type of claimant.");
        assertThat(underTest.validate(withClaimant(valid(), PERSON, "COMMUNITY_LANDLORD")))
            .containsExactly("The claimant type Community landlord is not available for a property in England.");
        assertThat(underTest.validate(withClaimant(valid(), PERSON, "NONSENSE")))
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
        assertThat(underTest.validate(withGrounds(valid(), new Tenancy("OTHER", " ", null, null, null),
                                                  "PRIVATE_LANDLORD", List.of("RENT_ARREARS"), null)))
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
        PaperClaimReviewRequest wales = withGrounds(with(valid(), "WALES", "COMMUNITY_LANDLORD"), valid().tenancy(),
            "COMMUNITY_LANDLORD", List.of("RENT_ARREARS_S157"), null);

        // When / Then
        assertThat(underTest.validate(wales)).containsExactly("Select the type of occupation contract or licence.");
        assertThat(underTest.validate(withTenancy(wales, new Tenancy(null, null, "OTHER", "", null))))
            .containsExactly("Give details of the type of occupation contract or licence.");
        assertThat(underTest.validate(withTenancy(wales, new Tenancy(null, null, "STANDARD_CONTRACT", null, null))))
            .isEmpty();
    }

    @Test
    void shouldRequireTheClaimantToBeAPersonWithBothNamesOrAnOrganisationWithAName() {
        assertThat(underTest.validate(withClaimant(valid(), new Claimant("PERSON", "Priya", " ", null, ADDRESS),
                                                   "PRIVATE_LANDLORD")))
            .containsExactly("Enter the first and last name of the claimant.");
        assertThat(underTest.validate(withClaimant(valid(), new Claimant("ORGANISATION", null, null, " ", ADDRESS),
                                                   "PRIVATE_LANDLORD")))
            .containsExactly("Enter the name of the organisation that is the claimant.");
        assertThat(underTest.validate(withClaimant(
            valid(), new Claimant("ORGANISATION", null, null, "G".repeat(61), ADDRESS), "PRIVATE_LANDLORD")))
            .containsExactly("The name of the organisation that is the claimant must be 60 characters or fewer.");
        assertThat(underTest.validate(withClaimant(valid(), new Claimant("COMPANY", null, null, "Greenfield", ADDRESS),
                                                   "PRIVATE_LANDLORD")))
            .containsExactly("Say whether the claimant is a person or an organisation.");
    }

    @Test
    void shouldCheckEachFurtherClaimantAsClaimantNumberedFromTwo() {
        assertThat(underTest.validate(withAdditionalClaimants(valid(), List.of(
            new Claimant("PERSON", "Dev", "Raman", null, ADDRESS),
            new Claimant("PERSON", null, "Raman", null, ADDRESS)))))
            .containsExactly("Enter the first and last name of claimant 3.");
    }

    @Test
    void shouldRequireAtLeastOneGround() {
        assertThat(underTest.validate(withGrounds(valid(), valid().tenancy(), "PRIVATE_LANDLORD", List.of(), null)))
            .containsExactly("Select at least one ground for possession.");
        assertThat(underTest.validate(withGrounds(valid(), valid().tenancy(), "PRIVATE_LANDLORD", null, null)))
            .containsExactly("Select at least one ground for possession.");
    }

    @Test
    void shouldRefuseGroundsThatAreNotOfferedForTheTenancyAndClaimant() {
        assertThat(underTest.validate(withGrounds(valid(), new Tenancy("SECURE_TENANCY", null, null, null, null),
                                                  "PROVIDER_OF_SOCIAL_HOUSING", List.of("GROUND_8"), null)))
            .containsExactly("Select the grounds for possession from the list for this type of tenancy or contract.");
        assertThat(underTest.validate(withGrounds(valid(), valid().tenancy(), "PROVIDER_OF_SOCIAL_HOUSING",
                                                  List.of("GROUND_8"), null)))
            .containsExactly("Select the grounds for possession from the list for this type of tenancy or contract.");
        assertThat(underTest.validate(withGrounds(valid(), valid().tenancy(), "PROVIDER_OF_SOCIAL_HOUSING",
                                                  List.of("SERIOUS_RENT_ARREARS_GROUND8"), null))).isEmpty();
    }

    @Test
    void shouldRequireTheDetailsOfTheOtherGroundWhenItIsChosenAsTheOnlineClaimDoes() {
        Tenancy secure = new Tenancy("SECURE_TENANCY", null, null, null, null);
        assertThat(underTest.validate(withGrounds(valid(), secure, "PROVIDER_OF_SOCIAL_HOUSING", List.of("OTHER"),
                                                  " ")))
            .containsExactly("Give details of the other ground for possession.");
        assertThat(underTest.validate(withGrounds(valid(), secure, "PROVIDER_OF_SOCIAL_HOUSING", List.of("OTHER"),
                                                  "x".repeat(501))))
            .containsExactly("The details of the other ground for possession must be 500 characters or fewer.");
        assertThat(underTest.validate(withGrounds(valid(), secure, "PROVIDER_OF_SOCIAL_HOUSING", List.of("OTHER"),
                                                  "Illegal use of the garage"))).isEmpty();
        assertThat(underTest.validate(withGrounds(valid(), secure, "PROVIDER_OF_SOCIAL_HOUSING",
                                                  List.of("SECURE_RENT_ARREARS"), null))).isEmpty();
    }

    @Test
    void shouldOfferTheWelshGroundsOfAnOccupationContract() {
        PaperClaimReviewRequest wales = withGrounds(with(valid(), "WALES", "COMMUNITY_LANDLORD"),
            new Tenancy(null, null, "STANDARD_CONTRACT", null, null), "COMMUNITY_LANDLORD",
            List.of("SERIOUS_ARREARS_PERIODIC_S181", "BUILDING_WORKS"), null);
        assertThat(underTest.validate(wales)).noneMatch(error -> error.contains("ground"));
    }

    @Test
    void shouldRequireTheArrearsToBeAnAmountWhenGiven() {
        assertThat(underTest.validate(withArrears(valid(), "1250.555")))
            .containsExactly("Enter the total arrears as an amount in pounds, for example 1250.50.");
        assertThat(underTest.validate(withArrears(valid(), null))).isEmpty();
    }

    private static final Claimant PERSON = new Claimant("PERSON", "Priya", "Raman", null, ADDRESS);

    @Test
    void shouldAskHowTheCourtFeeIsPaidWhenNothingIsAnswered() {
        assertThat(underTest.validate(withFees(valid(), null)))
            .containsExactly("Say whether payment of the court fee is included or why it is not.");
        assertThat(underTest.validate(withFees(valid(), new Fees(null, null, null, " ", null, null))))
            .containsExactly("Say whether payment of the court fee is included or why it is not.");
    }

    @Test
    void shouldRefuseAReasonForNoPaymentTogetherWithAPaymentMethod() {
        assertThat(underTest.validate(withFees(valid(), new Fees("HWF_EX160", null, null, "CARD", null, null))))
            .containsExactly("Choose either why payment of the court fee is not included or how it is paid, not "
                                 + "both.");
    }

    @Test
    void shouldRequireAValidHelpWithFeesReferenceAsTheOnlineClaimDoes() {
        assertThat(underTest.validate(withFees(valid(), new Fees("HWF_ONLINE", null, null, null, null, null))))
            .containsExactly("Enter the Help with Fees reference number.");
        assertThat(underTest.validate(withFees(valid(), new Fees("HWF_ONLINE", "12345", null, null, null, null))))
            .containsExactly("Enter the Help with Fees reference number in the format HWF-A1B-23C.");
        assertThat(underTest.validate(withFees(valid(), new Fees("HWF_ONLINE", "HWF-A1B-23C".repeat(6), null, null,
                                                                  null, null))))
            .containsExactly("The Help with Fees reference number must be 60 characters or fewer.");
        assertThat(underTest.validate(withFees(valid(), new Fees("HWF_ONLINE", "hwf a1b 23c", null, null, null,
                                                                  null)))).isEmpty();
        assertThat(underTest.validate(withFees(valid(), new Fees("HWF_ONLINE", "HWFA1B23C", null, null, null,
                                                                  null)))).isEmpty();
    }

    @Test
    void shouldAcceptHelpWithFeesBeingAppliedForWithoutAReference() {
        assertThat(underTest.validate(withFees(valid(), new Fees("HWF_EX160", null, null, null, null, null))))
            .isEmpty();
    }

    @Test
    void shouldRequireAnExplanationWhenThePaymentIsNotIncludedForAnotherReason() {
        assertThat(underTest.validate(withFees(valid(), new Fees("OTHER", null, " ", null, null, null))))
            .containsExactly("Explain why payment of the court fee is not included.");
        assertThat(underTest.validate(withFees(valid(), new Fees("OTHER", null, "x".repeat(251), null, null, null))))
            .containsExactly("The reason payment of the court fee is not included must be 250 characters or "
                                 + "fewer.");
        assertThat(underTest.validate(withFees(valid(), new Fees("OTHER", null, "Waiting for the account to be "
            + "opened", null, null, null)))).isEmpty();
    }

    @Test
    void shouldRefuseAFeeAnswerThatIsNotInTheList() {
        assertThat(underTest.validate(withFees(valid(), new Fees("PAID_LATER", null, null, null, null, null))))
            .containsExactly("Select why payment of the court fee is not included from the list.");
        assertThat(underTest.validate(withFees(valid(), new Fees(null, null, null, "BITCOIN", null, null))))
            .containsExactly("Select how the court fee is paid from the list.");
    }

    @Test
    void shouldAcceptEachPaymentMethodThatNeedsNoAccount() {
        for (String method : List.of("CARD", "PHONE", "EMAIL", "CHEQUE", "IN_PERSON")) {
            assertThat(underTest.validate(withFees(valid(), new Fees(null, null, null, method, null, null))))
                .as(method).isEmpty();
        }
    }

    @Test
    void shouldRequireAFeeAccountNumberForPaymentByAccount() {
        assertThat(underTest.validate(withFees(valid(), new Fees(null, null, null, "PBA", null, null))))
            .containsExactly("Enter the fee account number.");
        assertThat(underTest.validate(withFees(valid(), new Fees(null, null, null, "PBA", "PBA12", null))))
            .containsExactly("Enter the fee account number as PBA followed by 7 numbers, for example PBA1234567.");
        assertThat(underTest.validate(withFees(valid(), new Fees(null, null, null, "PBA", "1234567", "Case 42"))))
            .isEmpty();
        assertThat(underTest.validate(withFees(valid(), new Fees(null, null, null, "PBA", "pba 123 4567", null))))
            .isEmpty();
        assertThat(underTest.validate(withFees(valid(), new Fees(null, null, null, "PBA", "PBA1234567",
                                                                  "x".repeat(251)))))
            .containsExactly("The fee account reference must be 250 characters or fewer.");
    }

    @Test
    void shouldAskWhoSignedTheStatementOfTruth() {
        assertThat(underTest.validate(withStatementOfTruth(valid(), null)))
            .containsExactly("Say who signed the statement of truth.");
        assertThat(underTest.validate(withStatementOfTruth(valid(),
            new StatementOfTruth(null, "BELIEVE_TRUE", "Priya Raman", null, null, null))))
            .containsExactly("Say who signed the statement of truth.");
        assertThat(underTest.validate(withStatementOfTruth(valid(),
            new StatementOfTruth("LITIGATION_FRIEND", "BELIEVE_TRUE", "Priya Raman", null, null, null))))
            .containsExactly("Select who signed the statement of truth from the list.");
    }

    @Test
    void shouldRequireTheClaimantsStatementAndFullNameButNotAPosition() {
        assertThat(underTest.validate(withStatementOfTruth(valid(),
            new StatementOfTruth("CLAIMANT", null, " ", null, null, null))))
            .containsExactly("Confirm that you believe the facts stated in the claim form are true.",
                             "Enter the full name of the person who signed the statement of truth.");
        assertThat(underTest.validate(withStatementOfTruth(valid(),
            new StatementOfTruth("CLAIMANT", "AGREED", "Priya Raman", null, null, null))))
            .containsExactly("Confirm that you believe the facts stated in the claim form are true.");
        assertThat(underTest.validate(withStatementOfTruth(valid(),
            new StatementOfTruth("CLAIMANT", "BELIEVE_TRUE", "Priya Raman", null, null, "2026-12-10")))).isEmpty();
    }

    @Test
    void shouldLimitTheStatementOfTruthNamesAsTheOnlineClaimDoes() {
        assertThat(underTest.validate(withStatementOfTruth(valid(),
            new StatementOfTruth("CLAIMANT", "BELIEVE_TRUE", "x".repeat(101), "y".repeat(101), null, null))))
            .containsExactly("The full name of the person who signed the statement of truth must be 100 characters "
                                 + "or fewer.",
                             "The position or office held must be 100 characters or fewer.");
    }

    @Test
    void shouldRequireTheFirmAndPositionOfALegalRepresentativeAsTheOnlineClaimDoes() {
        assertThat(underTest.validate(withStatementOfTruth(valid(),
            new StatementOfTruth("LEGAL_REPRESENTATIVE", "AGREED", "Sarah Okafor", null, " ", null))))
            .containsExactly("Enter the name of the firm of the claimant's legal representative.",
                             "Enter the position or office held of the claimant's legal representative.");
        assertThat(underTest.validate(withStatementOfTruth(valid(),
            new StatementOfTruth("LEGAL_REPRESENTATIVE", "BELIEVE_TRUE", "Sarah Okafor", "Partner", "Okafor & Co",
                                 null))))
            .containsExactly("Confirm that the claimant believes the facts stated in the claim form are true and "
                                 + "that you are authorised to sign the statement.");
        assertThat(underTest.validate(withStatementOfTruth(valid(),
            new StatementOfTruth("LEGAL_REPRESENTATIVE", "AGREED", "Sarah Okafor", "Partner", "Okafor & Co",
                                 "2026-12-10")))).isEmpty();
    }

    @Test
    void shouldRefuseADateSignedThatIsNotARealDate() {
        assertThat(underTest.validate(withStatementOfTruth(valid(),
            new StatementOfTruth("CLAIMANT", "BELIEVE_TRUE", "Priya Raman", null, null, "31/02/2026"))))
            .containsExactly("Enter the date the statement of truth was signed as a real date.");
    }

    @Test
    void shouldRequireTheAddressOfEveryClaimantAsTheOnlineClaimDoes() {
        // Given
        Claimant noAddress = new Claimant("PERSON", "Priya", "Raman", null);
        Claimant noTown = new Claimant("PERSON", "Dev", "Raman", null,
                                       new Address("22 Mill Lane", "", "", " ", "", "LS6 2QR"));

        // When / Then
        assertThat(underTest.validate(withClaimant(valid(), noAddress, "PRIVATE_LANDLORD")))
            .containsExactly("Enter the address of the claimant.");
        assertThat(underTest.validate(withAdditionalClaimants(valid(), List.of(noAddress, noTown))))
            .containsExactly("Enter the address of claimant 2.",
                             "Enter the town or city of the address of claimant 3.");
    }

    @Test
    void shouldCheckTheLinesAndPostcodeOfAClaimantsAddress() {
        // Given
        Address bad = new Address(" ", "x".repeat(101), "", "Leeds", "", "NOT A POSTCODE");

        // When / Then
        assertThat(underTest.validate(withClaimant(valid(), new Claimant("PERSON", "Priya", "Raman", null, bad),
                                                   "PRIVATE_LANDLORD")))
            .containsExactly("Enter the first line of the address of the claimant.",
                             "Enter a valid postcode for the address of the claimant.",
                             "Each line of the address of the claimant must be 100 characters or fewer.");
    }

    @Test
    void shouldAcceptNoDetailsForDocumentsAndCheckThoseGiven() {
        // Given
        Address incomplete = new Address("Suite 5", "", "", "", "", "");
        PaperClaimReviewRequest.Contact contact = new PaperClaimReviewRequest.Contact(
            incomplete, "not-an-email", "0161 496");

        // When / Then
        assertThat(underTest.validate(withContact(valid(), null))).isEmpty();
        assertThat(underTest.validate(withContact(valid(), new PaperClaimReviewRequest.Contact(
            new Address("", "", "", "", "", ""), "", " ")))).isEmpty();
        assertThat(underTest.validate(withContact(valid(), contact)))
            .containsExactly("Enter the town or city of the address for documents.",
                             "Enter the postcode of the address for documents.",
                             "Enter the email address in the format name@example.com.",
                             "Enter the phone number as 11 digits starting with 0, for example 01614960734.");
    }

    @Test
    void shouldAcceptAPhoneNumberWithSpacesAndAnEmailAddressAsTheOnlineClaimDoes() {
        assertThat(underTest.validate(withContact(valid(), new PaperClaimReviewRequest.Contact(
            new Address("Suite 5, Notreal House", "200 Deansgate", "", "Manchester", "", "M3 4LZ"),
            "harriet@example.com", "0161 496 0734")))).isEmpty();
        assertThat(underTest.validate(withContact(valid(), new PaperClaimReviewRequest.Contact(
            null, "a".repeat(250) + "@b.com", null))))
            .containsExactly("The email address must be 254 characters or fewer.");
    }

    @Test
    void shouldCheckTheAnswersOnlyThePaperFormsAskAsFullSentences() {
        // Given
        PaperClaimReviewRequest.PaperOnly paperOnly = new PaperClaimReviewRequest.PaperOnly(
            true, false, "p".repeat(501), "seventy", "5.555", "r".repeat(251), "d".repeat(251));

        // When / Then
        assertThat(underTest.validate(withPaperOnly(valid(), paperOnly)))
            .containsExactly("The persons in possession of the property must be 500 characters or fewer.",
                             "Enter the legal representative's costs as an amount in pounds, for example 79.50.",
                             "Enter the total amount as an amount in pounds, for example 483.50.",
                             "The reference number must be 250 characters or fewer.",
                             "The DX number must be 250 characters or fewer.");
        assertThat(underTest.validate(withPaperOnly(valid(), new PaperClaimReviewRequest.PaperOnly(
            false, true, "Jasper Mockridge and his son", "79.50", "483.50", "QF/FICT/017", "DX 700999"))))
            .isEmpty();
    }

    private static PaperClaimReviewRequest withContact(PaperClaimReviewRequest r,
                                                       PaperClaimReviewRequest.Contact contact) {
        return r.withContactAndPaperOnly(contact, r.paperOnly());
    }

    private static PaperClaimReviewRequest withPaperOnly(PaperClaimReviewRequest r,
                                                         PaperClaimReviewRequest.PaperOnly paperOnly) {
        return r.withContactAndPaperOnly(r.contact(), paperOnly);
    }

    private static PaperClaimReviewRequest withFees(PaperClaimReviewRequest r, Fees fees) {
        return r.withFeesAndStatementOfTruth(fees, r.statementOfTruth());
    }

    private static PaperClaimReviewRequest withStatementOfTruth(PaperClaimReviewRequest r,
                                                                StatementOfTruth statementOfTruth) {
        return r.withFeesAndStatementOfTruth(r.fees(), statementOfTruth);
    }

    private static PaperClaimReviewRequest valid() {
        return PaperClaimReviewServiceTest.validRequest();
    }

    private static PaperClaimReviewRequest with(PaperClaimReviewRequest r, String country, String type) {
        return copy(r, country, r.claimant(), r.additionalClaimants(), type, r.defendants(), r.tenancy(), r.rent(),
                    r.dailyRate(), r.arrearsTotal(), r.grounds(), r.otherGroundDescription());
    }

    private static PaperClaimReviewRequest withClaimant(PaperClaimReviewRequest r, Claimant claimant, String type) {
        return copy(r, r.legislativeCountry(), claimant, r.additionalClaimants(), type, r.defendants(), r.tenancy(),
                    r.rent(), r.dailyRate(), r.arrearsTotal(), r.grounds(), r.otherGroundDescription());
    }

    private static PaperClaimReviewRequest withAdditionalClaimants(PaperClaimReviewRequest r, List<Claimant> others) {
        return copy(r, r.legislativeCountry(), r.claimant(), others, r.claimantType(), r.defendants(), r.tenancy(),
                    r.rent(), r.dailyRate(), r.arrearsTotal(), r.grounds(), r.otherGroundDescription());
    }

    private static PaperClaimReviewRequest withDefendants(PaperClaimReviewRequest r, List<Defendant> defendants) {
        return copy(r, r.legislativeCountry(), r.claimant(), r.additionalClaimants(), r.claimantType(), defendants,
                    r.tenancy(), r.rent(), r.dailyRate(), r.arrearsTotal(), r.grounds(), r.otherGroundDescription());
    }

    private static PaperClaimReviewRequest withRent(PaperClaimReviewRequest r, Rent rent, DailyRate dailyRate) {
        return copy(r, r.legislativeCountry(), r.claimant(), r.additionalClaimants(), r.claimantType(),
                    r.defendants(), r.tenancy(), rent, dailyRate, r.arrearsTotal(), r.grounds(),
                    r.otherGroundDescription());
    }

    private static PaperClaimReviewRequest withTenancy(PaperClaimReviewRequest r, Tenancy tenancy) {
        return copy(r, r.legislativeCountry(), r.claimant(), r.additionalClaimants(), r.claimantType(),
                    r.defendants(), tenancy, r.rent(), r.dailyRate(), r.arrearsTotal(), r.grounds(),
                    r.otherGroundDescription());
    }

    private static PaperClaimReviewRequest withArrears(PaperClaimReviewRequest r, String arrears) {
        return copy(r, r.legislativeCountry(), r.claimant(), r.additionalClaimants(), r.claimantType(),
                    r.defendants(), r.tenancy(), r.rent(), r.dailyRate(), arrears, r.grounds(),
                    r.otherGroundDescription());
    }

    private static PaperClaimReviewRequest withGrounds(PaperClaimReviewRequest r, Tenancy tenancy, String claimantType,
                                                       List<String> grounds, String otherGroundDescription) {
        return copy(r, r.legislativeCountry(), r.claimant(), r.additionalClaimants(), claimantType, r.defendants(),
                    tenancy, r.rent(), r.dailyRate(), r.arrearsTotal(), grounds, otherGroundDescription);
    }

    private static PaperClaimReviewRequest copy(PaperClaimReviewRequest r, String country, Claimant claimant,
                                                List<Claimant> additionalClaimants, String claimantType,
                                                List<Defendant> defendants, Tenancy tenancy, Rent rent,
                                                DailyRate dailyRate, String arrears, List<String> grounds,
                                                String otherGroundDescription) {
        return new PaperClaimReviewRequest(r.propertyAddress(), country, claimant, additionalClaimants,
                                           claimantType, defendants, tenancy, rent, dailyRate, arrears, grounds,
                                           otherGroundDescription, r.fees(), r.statementOfTruth());
    }
}
