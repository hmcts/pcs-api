package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeType;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.CitizenClaimRentProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentIntervalUnit;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPaymentPattern;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWeekday;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWhoIsClaiming;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaimFixtures;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class CitizenPossessionClaimValidatorTest {

    private final CitizenPossessionClaimValidator underTest = new CitizenPossessionClaimValidator();
    private final CitizenPossessionClaimApplicableAnswers applicableAnswers =
        new CitizenPossessionClaimApplicableAnswers(CitizenPossessionClaimFixtures.draftObjectMapper());

    private List<String> validate(CitizenPossessionClaim claim) {
        return underTest.validateForSubmit(applicableAnswers.of(claim));
    }

    @Test
    void shouldAcceptACompleteClaim() {
        assertThat(validate(CitizenPossessionClaimFixtures.completeClaim())).isEmpty();
    }

    private static CitizenPossessionClaim withHelpWithFees(
        VerticalYesNo need, VerticalYesNo applied, String reference) {
        return CitizenPossessionClaimFixtures.completeClaim().toBuilder()
            .helpWithFees(CitizenClaimHelpWithFees.builder()
                              .needHwf(need)
                              .appliedForHwf(applied)
                              .hwfReference(reference)
                              .build())
            .build();
    }

    @Test
    void shouldRequireTheHelpWithFeesQuestion() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setHelpWithFees(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:helpWithFees.needHwf");
    }

    @Test
    void shouldAcceptAClaimNeedingNoHelpWithFees() {
        assertThat(validate(withHelpWithFees(VerticalYesNo.NO, null, null))).isEmpty();
    }

    @Test
    void shouldIgnoreAnAppliedAnswerAndReferenceLeftOverFromNeedingHelp() {
        assertThat(validate(withHelpWithFees(VerticalYesNo.NO, VerticalYesNo.NO, "x".repeat(200)))).isEmpty();
    }

    @Test
    void shouldAcceptAHelpWithFeesReference() {
        assertThat(validate(withHelpWithFees(VerticalYesNo.YES, VerticalYesNo.YES, "HWF-A1B-23C"))).isEmpty();
    }

    @Test
    void shouldRequireWhetherTheClaimantHasAppliedForHelpWithFees() {
        assertThat(validate(withHelpWithFees(VerticalYesNo.YES, null, null)))
            .containsExactly("REQUIRED:helpWithFees.appliedForHwf");
    }

    @Test
    void shouldRefuseAClaimantWhoNeedsHelpWithFeesButHasNotAppliedForIt() {
        assertThat(validate(withHelpWithFees(VerticalYesNo.YES, VerticalYesNo.NO, null)))
            .containsExactly(CitizenPossessionClaimValidator.MUST_APPLY_FOR_HELP_WITH_FEES);
    }

    @Test
    void shouldRequireTheHelpWithFeesReferenceOnceAppliedFor() {
        assertThat(validate(withHelpWithFees(VerticalYesNo.YES, VerticalYesNo.YES, "  ")))
            .containsExactly("REQUIRED:helpWithFees.hwfReference");
    }

    @ParameterizedTest
    @ValueSource(strings = {"HWF-A1B-23C", "hwf-a1b-23c", "HWFA1B23C", "HWF-A1B23C", " HWF-A1B-23C ", "HWF A1B 23C"})
    void shouldAcceptAHelpWithFeesReferenceInTheHelpWithFeesFormat(String reference) {
        assertThat(validate(withHelpWithFees(VerticalYesNo.YES, VerticalYesNo.YES, reference))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345", "HWF-A1B-23", "HWF-A1B-23CD", "HWF--A1B-23C", "ABC-A1B-23C", "HWF-A1B-2_C"})
    void shouldRefuseAHelpWithFeesReferenceNotInTheHelpWithFeesFormat(String reference) {
        assertThat(validate(withHelpWithFees(VerticalYesNo.YES, VerticalYesNo.YES, reference)))
            .containsExactly("INVALID_FORMAT:helpWithFees.hwfReference");
    }

    @Test
    void shouldRefuseAHelpWithFeesReferenceLongerThanTheColumn() {
        assertThat(validate(withHelpWithFees(VerticalYesNo.YES, VerticalYesNo.YES, "x".repeat(61))))
            .containsExactly("TOO_LONG:helpWithFees.hwfReference");
    }

    @Test
    void shouldNotRequireAnyConfirmedSections() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setConfirmedSections(Set.of());

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldReportEveryMissingRequiredAnswer() {
        assertThat(validate(CitizenPossessionClaim.builder().build())).containsExactly(
            CitizenPossessionClaimValidator.CLAIMANT_TYPE_NOT_ELIGIBLE,
            CitizenPossessionClaimValidator.CLAIM_AGAINST_TRESPASSERS_NOT_ELIGIBLE,
            CitizenPossessionClaimValidator.WHO_IS_CLAIMING_NOT_ELIGIBLE,
            "REQUIRED:claimant",
            "REQUIRED:defendants",
            "REQUIRED:tenancy_PrivateLandlordTypeOfTenancyLicence",
            "REQUIRED:grounds",
            "REQUIRED:noticeServed",
            "REQUIRED:helpWithFees.needHwf",
            "REQUIRED:languageUsed",
            "REQUIRED:statementOfTruth.agreementClaimant"
        );
    }

    @Test
    void shouldRefuseIneligibleAnswers() {
        CitizenClaimEligibility eligibility = CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PROVIDER_OF_SOCIAL_HOUSING)
            .isTrespass(VerticalYesNo.YES)
            .whoIsClaiming(CitizenClaimWhoIsClaiming.SOLICITOR)
            .build();

        assertThat(underTest.validateEligibility(eligibility)).containsExactly(
            CitizenPossessionClaimValidator.CLAIMANT_TYPE_NOT_ELIGIBLE,
            CitizenPossessionClaimValidator.CLAIM_AGAINST_TRESPASSERS_NOT_ELIGIBLE,
            CitizenPossessionClaimValidator.WHO_IS_CLAIMING_NOT_ELIGIBLE
        );
    }

    @Test
    void shouldRefuseAnswersLeftOut() {
        CitizenClaimEligibility eligibility = CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD)
            .build();

        assertThat(underTest.validateEligibility(eligibility)).containsExactly(
            CitizenPossessionClaimValidator.CLAIM_AGAINST_TRESPASSERS_NOT_ELIGIBLE,
            CitizenPossessionClaimValidator.WHO_IS_CLAIMING_NOT_ELIGIBLE
        );
    }

    @Test
    void shouldAcceptAPrivateLandlordClaimingForThemselvesAgainstATenant() {
        CitizenClaimEligibility eligibility = CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD)
            .isTrespass(VerticalYesNo.NO)
            .whoIsClaiming(CitizenClaimWhoIsClaiming.MYSELF)
            .build();

        assertThat(underTest.validateEligibility(eligibility)).isEmpty();
    }

    @Test
    void shouldNeedAnAdditionalClaimantWhenThereAreOtherClaimants() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setHasAdditionalClaimants(VerticalYesNo.YES);

        assertThat(validate(claim)).containsExactly("REQUIRED:additionalClaimants");
    }

    @Test
    void shouldAcceptACompleteAdditionalClaimant() {
        CitizenPossessionClaim claim = claimWithAdditionalClaimant(additionalIndividual());

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldReportEveryMissingAdditionalClaimantAnswer() {
        CitizenPossessionClaim claim = claimWithAdditionalClaimant(AdditionalClaimantDetails.builder().build());

        assertThat(validate(claim)).containsExactly(
            "REQUIRED:additionalClaimants[0].claimantType",
            "REQUIRED:additionalClaimants[0].address",
            "REQUIRED:additionalClaimants[0].contactByPhone",
            "REQUIRED:additionalClaimants[0].contactByText"
        );
    }

    @Test
    void shouldNeedTheNumbersAnAdditionalClaimantAgreedToBeContactedOn() {
        AdditionalClaimantDetails additional = additionalIndividual();
        additional.setContactByPhone(VerticalYesNo.YES);
        additional.setContactByText(VerticalYesNo.YES);
        CitizenPossessionClaim claim = claimWithAdditionalClaimant(additional);

        assertThat(validate(claim)).containsExactly("REQUIRED:additionalClaimants[0].phoneNumber");

        additional.setPhoneNumber("07700900111");
        assertThat(validate(claim)).isEmpty();

        additional.setContactByPhone(VerticalYesNo.NO);
        assertThat(validate(claim)).containsExactly("REQUIRED:additionalClaimants[0].textMessageNumber");
    }

    @Test
    void shouldCheckAdditionalClaimantNameLengths() {
        AdditionalClaimantDetails additional = additionalIndividual();
        additional.setFirstName("a".repeat(40));
        additional.setLastName("b".repeat(40));

        assertThat(validate(claimWithAdditionalClaimant(additional)))
            .containsExactly("TOO_LONG:additionalClaimants[0].name");
    }

    @Test
    void shouldIgnoreAdditionalClaimantsWhenThereAreNoOtherClaimants() {
        CitizenPossessionClaim claim = claimWithAdditionalClaimant(AdditionalClaimantDetails.builder().build());
        claim.setHasAdditionalClaimants(VerticalYesNo.NO);

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldAskTheExcludedTenancyGroundsInsteadOfTheAssuredOnes() {
        CitizenPossessionClaim claim = excludedClaim();

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds.hasExcludedGrounds");
    }

    @Test
    void shouldNeedAGroundAndAReasonOnAnExcludedTenancy() {
        CitizenPossessionClaim claim = excludedClaim();
        claim.getGrounds().setHasExcludedGrounds(VerticalYesNo.YES);

        assertThat(validate(claim))
            .containsExactly("REQUIRED:grounds.excludedGrounds", "REQUIRED:grounds.excludedReason");
    }

    @Test
    void shouldNeedDetailsOfAnOtherExcludedGround() {
        CitizenPossessionClaim claim = excludedClaim();
        claim.getGrounds().setHasExcludedGrounds(VerticalYesNo.YES);
        claim.getGrounds().setExcludedGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.OTHER));
        claim.getGrounds().setExcludedReason("They are a lodger");

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds.excludedOtherGroundDetails");
    }

    @Test
    void shouldNeedTheArrearsForAnExcludedRentArrearsGround() {
        CitizenPossessionClaim claim = excludedClaim();
        claim.getGrounds().setHasExcludedGrounds(VerticalYesNo.YES);
        claim.getGrounds().setExcludedGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS));
        claim.getGrounds().setExcludedReason("Unpaid rent");
        claim.getRentArrears().setCurrentArrears(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:rentArrears.currentArrears");
    }

    @Test
    void shouldAcceptAnExcludedTenancyWithNoGroundsAndDropTheArrears() {
        CitizenPossessionClaim claim = excludedClaim();
        claim.getGrounds().setHasExcludedGrounds(VerticalYesNo.NO);
        claim.getGrounds().setExcludedReason("Lodger of the landlord");

        assertThat(validate(claim)).isEmpty();
        assertThat(applicableAnswers.of(claim).getRentArrears()).isNull();
    }

    private static AdditionalClaimantDetails additionalIndividual() {
        return AdditionalClaimantDetails.builder()
            .claimantType(AdditionalClaimantType.INDIVIDUAL)
            .firstName("Sam")
            .lastName("Sharer")
            .address(AddressUK.builder().addressLine1("3 Joint Road").postTown("Leeds").postCode("LS1 1AA").build())
            .contactByPhone(VerticalYesNo.NO)
            .contactByText(VerticalYesNo.NO)
            .build();
    }

    private static CitizenPossessionClaim claimWithAdditionalClaimant(AdditionalClaimantDetails additional) {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setHasAdditionalClaimants(VerticalYesNo.YES);
        claim.setAdditionalClaimants(List.of(ListValue.<AdditionalClaimantDetails>builder()
                                                 .id("1").value(additional).build()));
        return claim;
    }

    private static CitizenPossessionClaim excludedClaim() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getTenancyLicenceDetails()
            .setPrivateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.EXCLUDED_TENANCY);
        return claim;
    }

    @Test
    void shouldNeedTheRentAmountAndFrequencyForARentArrearsGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentAmount(null);
        claim.getRentArrears().setRentFrequency(null);

        assertThat(validate(claim)).containsExactly(
            "REQUIRED:rentArrears.rentAmount",
            "REQUIRED:rentArrears.rentFrequency");
    }

    @Test
    void shouldNeedTheRentPaymentPatternWhenTheRentFrequencyIsOther() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.OTHER);
        claim.getRentArrears().setRentPaymentPattern(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:rentArrears.rentPaymentPattern");

        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.INFORMAL);
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedTheIntervalForRentPaidAtFixedIntervalsWithACreatedStatement() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.OTHER);
        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        claim.getRentArrears().setProofType(CitizenClaimRentProofType.TABLE);

        assertThat(validate(claim)).containsExactlyInAnyOrder(
            "REQUIRED:rentArrears.rentIntervalCount", "REQUIRED:rentArrears.rentIntervalUnit");

        claim.getRentArrears().setRentIntervalCount(0);
        claim.getRentArrears().setRentIntervalUnit(CitizenClaimRentIntervalUnit.MONTHS);
        assertThat(validate(claim)).containsExactly("REQUIRED:rentArrears.rentIntervalCount");

        claim.getRentArrears().setRentIntervalCount(2);
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNotNeedAnIntervalForRentPaidAtFixedIntervalsWithAnUploadedStatement() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.OTHER);
        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        claim.getRentArrears().setProofType(CitizenClaimRentProofType.UPLOAD_STATEMENT);

        assertThat(validate(claim)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -2})
    void shouldRefuseAnIntervalCountUnderOneWhateverTheProof(int count) {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.OTHER);
        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        claim.getRentArrears().setProofType(CitizenClaimRentProofType.UPLOAD_STATEMENT);
        claim.getRentArrears().setRentIntervalCount(count);
        claim.getRentArrears().setRentIntervalUnit(CitizenClaimRentIntervalUnit.WEEKS);

        assertThat(validate(claim)).containsExactly("REQUIRED:rentArrears.rentIntervalCount");
    }

    @Test
    void shouldNotNeedAnIntervalForInformalRent() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.OTHER);
        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.INFORMAL);

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNotNeedTheOtherFrequencyDetails() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.OTHER);
        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        claim.getRentArrears().setRentIntervalCount(1);
        claim.getRentArrears().setRentIntervalUnit(CitizenClaimRentIntervalUnit.WEEKS);
        claim.getRentArrears().setOtherFrequencyDetails(null);

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedTheRentDueWeekdayForWeeklyRentWithACreatedStatement() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.WEEKLY);
        claim.getRentArrears().setProofType(CitizenClaimRentProofType.TABLE);
        claim.getRentArrears().setRentDueWeekday(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:rentArrears.rentDueWeekday");

        claim.getRentArrears().setRentDueWeekday(CitizenClaimWeekday.FRIDAY);
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNotNeedTheRentDueWeekdayUnlessWeeklyWithACreatedStatement() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.WEEKLY);
        claim.getRentArrears().setProofType(CitizenClaimRentProofType.UPLOAD_STATEMENT);

        assertThat(validate(claim)).isEmpty();

        claim.getRentArrears().setProofType(CitizenClaimRentProofType.TABLE);
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.MONTHLY);
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldStillAcceptFortnightlyRent() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.FORTNIGHTLY);

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedTheRentForAWalesRentArrearsGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getRentArrears().setRentAmount(null);

        assertThat(validate(claim)).contains("REQUIRED:rentArrears.rentAmount");
    }

    @Test
    void shouldNeedTheArrearsForARentArrearsGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setCurrentArrears(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:rentArrears.currentArrears");
    }

    @Test
    void shouldOnlyAllowArrearsGroundsInTheRentArrearsList() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setRentArrearsGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_1A));

        assertThat(validate(claim))
            .containsExactly(CitizenPossessionClaimValidator.RENT_ARREARS_GROUND_NOT_ALLOWED);
    }

    @Test
    void shouldNeedDetailsOfAnOtherTenancyType() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeOtherTenancyClaim();
        claim.getTenancyLicenceDetails().setDetailsOfOtherTypeOfTenancyLicence(null);

        assertThat(validate(claim))
            .containsExactly("REQUIRED:tenancy_DetailsOfOtherTypeOfTenancyLicence");
    }

    @Test
    void shouldAcceptACompleteOtherTenancyClaimInEnglandOrWales() {
        assertThat(validate(CitizenPossessionClaimFixtures.completeOtherTenancyClaim())).isEmpty();
        assertThat(validate(CitizenPossessionClaimFixtures.completeWalesOtherContractClaim())).isEmpty();
    }

    @Test
    void shouldNeedAGroundOnAnOtherTenancyAndNotTheAssuredGrounds() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeOtherTenancyClaim();
        claim.getGrounds().setOtherTenancyGrounds(null);
        claim.getGrounds().setHasRentArrearsGrounds(VerticalYesNo.YES);
        claim.getGrounds().setRentArrearsGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_8));

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds.otherTenancyGrounds");
    }

    @Test
    void shouldNeedAReasonForEachGroundOfAnOtherTenancyButRentArrears() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeOtherTenancyClaim();
        claim.getGrounds().setOtherTenancyGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.values()));
        claim.getGrounds().setOtherTenancyGroundReasons(List.of(
            CitizenPossessionClaimFixtures.otherTenancyReason(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL,
                                                              "x".repeat(501))));

        assertThat(validate(claim)).containsExactly(
            "TOO_LONG:grounds.otherTenancyGroundReasons.ANTI_SOCIAL",
            "REQUIRED:grounds.otherTenancyGroundReasons.BREACH_OF_THE_TENANCY",
            "REQUIRED:grounds.otherTenancyGroundReasons.ABSOLUTE_GROUNDS",
            "REQUIRED:grounds.otherTenancyGroundReasons.OTHER");
    }

    @Test
    void shouldNeedTheArrearsOnlyWhenAnOtherTenancyClaimsRentArrears() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeOtherTenancyClaim();
        claim.setRentArrears(null);

        assertThat(validate(claim)).contains("REQUIRED:rentArrears.currentArrears");

        claim.getGrounds().setOtherTenancyGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS));
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedAnEstateManagementGroundAndAReasonForEachWithSection160() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getGrounds().setWalesEstateManagementGrounds(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds.walesEstateManagementGrounds");

        claim.getGrounds().setWalesEstateManagementGrounds(Set.of(EstateManagementGroundsWales.CHARITIES));
        assertThat(validate(claim)).containsExactly("REQUIRED:grounds.walesGroundReasons.CHARITIES");
    }

    @Test
    void shouldDropTheStandardContractOnlyMandatoryGroundsOfASecureContract() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getOccupationLicenceDetailsWales()
            .setOccupationLicenceTypeWales(OccupationLicenceTypeWales.SECURE_CONTRACT);
        claim.getGrounds().setWalesDiscretionaryGrounds(null);
        claim.getGrounds().setOtherGrounds(null);
        claim.getGrounds().setWalesMandatoryGrounds(Set.of(MandatoryGroundWales.CONVERTED_FIXED_TERM_SCH12_25B2));

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds");

        claim.getGrounds().setWalesMandatoryGrounds(Set.of(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199));
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldRefuseAStandardContractOnlyGroundOnASecureContractWhenNotReducedFirst() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getOccupationLicenceDetailsWales()
            .setOccupationLicenceTypeWales(OccupationLicenceTypeWales.SECURE_CONTRACT);
        claim.getGrounds().setWalesMandatoryGrounds(Set.of(MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181));

        assertThat(underTest.validateForSubmit(claim)).contains("REQUIRED:grounds.walesMandatoryGrounds");
    }

    @Test
    void shouldNeedTheOccupationContractTypeInsteadOfTheTenancyTypeForAPropertyInWales() {
        CitizenPossessionClaim claim = walesClaim();

        assertThat(validate(claim))
            .containsExactly("REQUIRED:occupationLicenceDetailsWales.occupationLicenceTypeWales");

        claim.getOccupationLicenceDetailsWales()
            .setOccupationLicenceTypeWales(OccupationLicenceTypeWales.STANDARD_CONTRACT);
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedDetailsOfAnOtherOccupationContract() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesOtherContractClaim();
        claim.getOccupationLicenceDetailsWales().setOtherLicenceTypeDetails(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:occupationLicenceDetailsWales.otherLicenceTypeDetails");

        claim.getOccupationLicenceDetailsWales().setOtherLicenceTypeDetails("x".repeat(501));
        assertThat(validate(claim)).containsExactly("TOO_LONG:occupationLicenceDetailsWales.otherLicenceTypeDetails");
    }

    @Test
    void shouldNotAskAPropertyInEnglandForTheOccupationContract() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setOccupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
            .occupationLicenceTypeWales(OccupationLicenceTypeWales.OTHER)
            .build());

        assertThat(validate(claim)).isEmpty();
    }

    private static CitizenPossessionClaim walesClaim() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getOccupationLicenceDetailsWales().setOccupationLicenceTypeWales(null);
        return claim;
    }

    @Test
    void shouldAcceptACompleteClaimOnARegulatedTenancy() {
        assertThat(validate(CitizenPossessionClaimFixtures.completeRegulatedClaim())).isEmpty();
    }

    @Test
    void shouldNeedARegulatedGroundOrOthersOnARegulatedTenancy() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeRegulatedClaim();
        claim.getGrounds().setRegulatedGrounds(null);
        claim.getGrounds().setOtherGrounds(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds");

        claim.getGrounds().setOtherGrounds(Set.of(PrivateLandlordAssuredGround.OTHER));
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedAReasonForEachRegulatedGroundAndDetailsOfOthers() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeRegulatedClaim();
        claim.getGrounds().setRegulatedGroundReasons(null);
        claim.getGrounds().setOtherGroundsDetails(null);

        assertThat(validate(claim)).containsExactly(
            "REQUIRED:grounds.otherGroundsDetails",
            "REQUIRED:grounds.regulatedGroundReasons.REGULATED_GROUND_13",
            "REQUIRED:grounds.regulatedGroundReasons.REGULATED_GROUND_1"
        );
    }

    @Test
    void shouldAskWhetherRentIsOwedOnlyWithRegulatedGroundOne() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeRegulatedClaim();
        claim.getGrounds().setHasRentArrearsGrounds(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds.hasRentArrearsGrounds");

        claim.getGrounds().setRegulatedGrounds(Set.of(PrivateLandlordRegulatedGround.REGULATED_GROUND_13));
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedTheRentArrearsOnlyWhenRentIsOwedOnARegulatedTenancy() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeRegulatedClaim();
        claim.getRentArrears().setCurrentArrears(null);
        claim.getRentArrears().setRentAmount(null);

        assertThat(validate(claim)).contains("REQUIRED:rentArrears.currentArrears", "REQUIRED:rentArrears.rentAmount");

        claim.getGrounds().setHasRentArrearsGrounds(VerticalYesNo.NO);
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldAcceptACompleteClaimForAPropertyInWales() {
        assertThat(validate(CitizenPossessionClaimFixtures.completeWalesClaim())).isEmpty();
    }

    @Test
    void shouldAskAPropertyInWalesWhetherItCanUploadEachRequiredDocument() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getTenancy().setHasEnergyPerformanceCertificate(null);
        claim.getTenancy().setHasGasSafetyReport(VerticalYesNo.NO);
        claim.getTenancy().setNoGasSafetyReportReason(" ");
        claim.getTenancy().setHasElectricalInstallationConditionReport(VerticalYesNo.NO);
        claim.getTenancy().setNoElectricalInstallationConditionReason("x".repeat(501));

        assertThat(validate(claim)).containsExactly(
            "REQUIRED:tenancy.hasEnergyPerformanceCertificate",
            "REQUIRED:tenancy.noGasSafetyReportReason",
            "TOO_LONG:tenancy.noElectricalInstallationConditionReason");
    }

    @Test
    void shouldNeedAReasonForEachWalesGroundExceptRentArrearsAndOthers() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getGrounds().setWalesGroundReasons(List.of());
        claim.getGrounds().setOtherGroundsDetails(null);

        assertThat(validate(claim)).containsExactlyInAnyOrder(
            "REQUIRED:grounds.otherGroundsDetails",
            "REQUIRED:grounds.walesGroundReasons.BUILDING_WORKS",
            "REQUIRED:grounds.walesGroundReasons.RESERVE_SUCCESSORS",
            "REQUIRED:grounds.walesGroundReasons.LANDLORD_BREAK_CLAUSE_S199");
    }

    @Test
    void shouldNeedAWalesGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getGrounds().setWalesDiscretionaryGrounds(null);
        claim.getGrounds().setWalesMandatoryGrounds(null);
        claim.getGrounds().setOtherGrounds(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds");
    }

    @Test
    void shouldNeedTheArrearsOfAWalesRentArrearsGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getGrounds().setWalesDiscretionaryGrounds(Set.of());
        claim.getGrounds().setWalesMandatoryGrounds(Set.of(MandatoryGroundWales.SERIOUS_ARREARS_FIXED_TERM_S187));
        claim.getRentArrears().setCurrentArrears(null);

        assertThat(validate(claim)).contains("REQUIRED:rentArrears.currentArrears");
    }

    @Test
    void shouldRefuseTextLongerThanItsColumn() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setFirstName("x".repeat(61));

        assertThat(validate(claim)).containsExactly("TOO_LONG:claimant.firstName");
    }

    @Test
    void shouldTreatGroundsWithoutAnySelectionAsMissing() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setGrounds(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds");
    }

    @Test
    void shouldTreatGroundSetsHoldingOnlyNullsAsMissing() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setRentArrearsGrounds(setOf((PrivateLandlordAssuredGround) null));
        claim.getGrounds().setOtherGrounds(setOf((PrivateLandlordAssuredGround) null));

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds");
    }

    @Test
    void shouldTreatANullRentArrearsGroundAsAMissingAnswer() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.draftObjectMapper().readValue(
            "{\"grounds\":{\"rentArrearsGrounds\":[null,\"GROUND_8\"]}}", CitizenPossessionClaim.class);
        CitizenPossessionClaim complete = CitizenPossessionClaimFixtures.completeClaim();
        complete.getGrounds().setRentArrearsGrounds(claim.getGrounds().getRentArrearsGrounds());

        assertThat(complete.getGrounds().getRentArrearsGrounds()).containsNull();
        assertThat(validate(complete)).containsExactly("REQUIRED:grounds.rentArrearsGrounds");
    }

    @Test
    void shouldAllowExactlyTheRentArrearsGroundsInTheRentArrearsList() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setRentArrearsGrounds(Arrays.stream(PrivateLandlordAssuredGround.values())
                                                     .filter(PrivateLandlordAssuredGround::isRentArrears)
                                                     .collect(Collectors.toSet()));

        assertThat(claim.getGrounds().getRentArrearsGrounds()).containsExactlyInAnyOrder(
            PrivateLandlordAssuredGround.GROUND_8, PrivateLandlordAssuredGround.GROUND_10,
            PrivateLandlordAssuredGround.GROUND_11);
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedDetailsForTheOtherGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setOtherGrounds(Set.of(PrivateLandlordAssuredGround.OTHER));

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds.otherGroundsDetails");

        claim.getGrounds().setOtherGroundsDetails("The tenant sublet without consent.");
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedAReasonForEveryGroundThatIsNotARentArrearsGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setGroundReasons(null);

        assertThat(validate(claim)).containsExactlyInAnyOrder(
            "REQUIRED:grounds.groundReasons.GROUND_1A",
            "REQUIRED:grounds.groundReasons.GROUND_14");
    }

    @Test
    void shouldTreatANullOtherGroundAsAMissingAnswer() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setOtherGrounds(setOf(PrivateLandlordAssuredGround.GROUND_1A, null));

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds.otherGrounds");
    }

    @Test
    void shouldAcceptRentArrearsGroundsInTheOtherGroundsList() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setOtherGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_1A,
                                                  PrivateLandlordAssuredGround.GROUND_11));

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedTheArrearsWhenARentArrearsGroundIsOnlyInTheOtherGroundsList() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setHasRentArrearsGrounds(VerticalYesNo.NO);
        claim.getGrounds().setRentArrearsGrounds(null);
        claim.getGrounds().setOtherGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_1A,
                                                  PrivateLandlordAssuredGround.GROUND_14,
                                                  PrivateLandlordAssuredGround.GROUND_10));
        claim.getRentArrears().setCurrentArrears(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:rentArrears.currentArrears");
    }

    @Test
    void shouldNeedTheDescriptionOfAnOtherNoticeType() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getNoticeServedDetails().setNoticeType(NoticeType.OTHER);

        assertThat(validate(claim)).containsExactly("REQUIRED:notice_OtherNoticeTypeDetails");

        claim.getNoticeServedDetails().setOtherNoticeTypeDetails("Section 8 notice (old form)");
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldRefuseRentArrearsTextLongerThanItsColumn() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRecoverySteps("x".repeat(501));
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.OTHER);
        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        claim.getRentArrears().setRentIntervalCount(1);
        claim.getRentArrears().setRentIntervalUnit(CitizenClaimRentIntervalUnit.WEEKS);
        claim.getRentArrears().setOtherFrequencyDetails("x".repeat(61));

        assertThat(validate(claim)).containsExactly(
            "TOO_LONG:rentArrears.otherFrequencyDetails",
            "TOO_LONG:rentArrears.recoverySteps");
    }

    @Test
    void shouldRefuseAddressesLongerThanTheirColumns() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().getAddress().setAddressLine1("x".repeat(101));
        claim.getDefendants().get(1).getValue().getCorrespondenceAddress().setPostCode("x".repeat(15));

        assertThat(validate(claim)).containsExactly(
            "TOO_LONG:claimant.address.AddressLine1",
            "TOO_LONG:defendants[1].correspondenceAddress.PostCode");
    }

    @Test
    void shouldAcceptEmailAddressesUpToTheRfcLimit() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setEmailAddress(emailOfLength(254));
        claim.getNoticeServedDetails().setEmailAddress(emailOfLength(254));

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldRefuseEmailAddressesOverTheRfcLimit() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setEmailAddress(emailOfLength(255));
        claim.getNoticeServedDetails().setEmailAddress(emailOfLength(255));

        assertThat(validate(claim))
            .containsExactly("TOO_LONG:claimant.emailAddress", "TOO_LONG:notice_EmailAddress");
    }

    @Test
    void shouldNeedEachDefendantsNameAndAddressAnswers() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        DefendantDetails first = claim.getDefendants().get(0).getValue();
        first.setNameKnown(null);
        first.setAddressKnown(null);
        DefendantDetails second = claim.getDefendants().get(1).getValue();
        second.setNameKnown(VerticalYesNo.YES);
        second.setAddressSameAsPossession(null);

        assertThat(validate(claim)).containsExactly(
            "REQUIRED:defendants[0].nameKnown",
            "REQUIRED:defendants[0].addressKnown",
            "REQUIRED:defendants[1].firstName",
            "REQUIRED:defendants[1].lastName",
            "REQUIRED:defendants[1].addressSameAsPossession");
    }

    @Test
    void shouldNeedADefendantsAddressWhenItIsNotTheProperty() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getDefendants().get(1).getValue().setCorrespondenceAddress(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:defendants[1].correspondenceAddress");
    }

    @Test
    void shouldNeedTheDetailsOfAServedNotice() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getNoticeServedDetails().setNoticeType(null);
        claim.getNoticeServedDetails().setServiceMethods(Set.of(NoticeServiceMethod.PERSONALLY_HANDED,
                                                  NoticeServiceMethod.OTHER));

        assertThat(validate(claim)).containsExactly(
            "REQUIRED:notice_NoticeType",
            "REQUIRED:notice_PersonName",
            "REQUIRED:notice_HandedOverDate",
            "REQUIRED:notice_OtherExplanation",
            "REQUIRED:notice_OtherDate");
    }

    @Test
    void shouldNeedAtLeastOneNoticeMethodAndTheDatesOfEachChosenOne() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getNoticeServedDetails().setServiceMethods(null);
        assertThat(validate(claim)).containsExactly("REQUIRED:notice_ServiceMethods");

        claim.getNoticeServedDetails().setServiceMethods(Set.of(NoticeServiceMethod.EMAIL));
        claim.getNoticeServedDetails().setEmailSentDate(null);
        assertThat(validate(claim)).containsExactly("REQUIRED:notice_EmailSentDate");
    }

    @Test
    void shouldNeedTheArrearsAtTheNoticeDateWhenNoticeWasServedForARentArrearsGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setArrearsAtNoticeDate(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:rentArrears.arrearsAtNoticeDate");
    }

    @Test
    void shouldNotNeedTheArrearsAtTheNoticeDateWhenNoticeWasNotServed() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setNoticeServed(YesOrNo.NO);
        claim.getRentArrears().setArrearsAtNoticeDate(null);

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNotNeedNoticeDetailsWhenNoticeWasNotServed() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setNoticeServed(YesOrNo.NO);
        claim.getNoticeServedDetails().setNoticeType(null);
        claim.getNoticeServedDetails().setServiceMethods(null);

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedTheStatementOfTruthName() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getStatementOfTruth().setFullNameParty(" ");

        assertThat(validate(claim)).containsExactly("REQUIRED:statementOfTruth.fullNameParty");

        claim.getStatementOfTruth().setFullNameParty("x".repeat(101));
        assertThat(validate(claim)).containsExactly("TOO_LONG:statementOfTruth.fullNameParty");
    }

    @Test
    void shouldRefuseAnIndividualNameThatWouldNotFitTheClaimantNameColumn() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setFirstName("x".repeat(30));
        claim.getClaimant().setLastName("y".repeat(29));
        assertThat(validate(claim)).isEmpty();

        claim.getClaimant().setLastName("y".repeat(30));
        assertThat(validate(claim)).containsExactly("TOO_LONG:claimant.name");
    }

    @Test
    void shouldRequireWhetherTheClaimantIsAnIndividualOrAnOrganisation() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setClientClaimantType(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:claimant.clientClaimantType");
    }

    @Test
    void shouldNotCheckAnswersOnBranchesTheCitizenDidNotTake() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setHasOtherGrounds(VerticalYesNo.NO);
        claim.getGrounds().setOtherGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_11));
        claim.getNoticeServedDetails().setServiceMethods(Set.of(NoticeServiceMethod.FIRST_CLASS_POST));
        claim.getNoticeServedDetails().setEmailAddress("x".repeat(300));
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.MONTHLY);
        claim.getRentArrears().setOtherFrequencyDetails("x".repeat(61));
        claim.setAdditionalDefendants(VerticalYesNo.NO);
        claim.getDefendants().get(1).getValue().setNameKnown(null);

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNameTheMissingPartsOfAnAddress() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().getAddress().setAddressLine1(" ");
        claim.getClaimant().getAddress().setPostCode(null);

        assertThat(validate(claim))
            .containsExactly("REQUIRED:claimant.address.AddressLine1", "REQUIRED:claimant.address.PostCode");
    }

    @Test
    void shouldNotCheckAReasonOnAGroundThatIsNeverAskedForOne() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        List<ListValue<CitizenClaimGroundReason>> reasons = new ArrayList<>(claim.getGrounds().getGroundReasons());
        reasons.add(ListValue.<CitizenClaimGroundReason>builder()
                        .value(CitizenClaimGroundReason.builder()
                                   .ground(PrivateLandlordAssuredGround.GROUND_8)
                                   .reason("x".repeat(600))
                                   .build())
                        .build());
        claim.getGrounds().setGroundReasons(reasons);

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedTheEmailAddressWhateverTheEmailAnswer() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setEmailAddress(null);
        assertThat(validate(claim)).containsExactly("REQUIRED:claimant.emailAddress");

        claim.getClaimant().setContactByEmail(VerticalYesNo.NO);
        assertThat(validate(claim)).containsExactly("REQUIRED:claimant.emailAddress");

        claim.getClaimant().setContactByEmail(null);
        assertThat(validate(claim)).containsExactly("REQUIRED:claimant.emailAddress");
    }

    @Test
    void shouldNeedThePhoneNumberWhenContactByPhoneIsYes() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setPhoneNumber(" ");

        assertThat(validate(claim)).containsExactly("REQUIRED:claimant.phoneNumber");
    }

    @Test
    void shouldAcceptTextsToThePhoneNumberWhenNoTextNumberIsGiven() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setContactByText(VerticalYesNo.YES);
        claim.getClaimant().setTextMessageNumber(null);

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedATextNumberWhenThereIsNoPhoneNumberToTextInstead() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setContactByPhone(VerticalYesNo.NO);
        claim.getClaimant().setPhoneNumber(null);
        claim.getClaimant().setContactByText(VerticalYesNo.YES);

        assertThat(validate(claim)).containsExactly("REQUIRED:claimant.textMessageNumber");

        claim.getClaimant().setTextMessageNumber("07700900111");
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldLimitTheNoNoticeReasonOnlyWhenNoNoticeWasServed() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setNoticeNotServedReason("x".repeat(501));
        assertThat(validate(claim)).isEmpty();

        claim.setNoticeServed(YesOrNo.NO);
        assertThat(validate(claim)).containsExactly("TOO_LONG:noticeNotServedReason");

        claim.setNoticeNotServedReason("x".repeat(500));
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNotTextALeftoverPhoneNumberWhenTheClaimantSaidNoToCalls() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setContactByPhone(VerticalYesNo.NO);
        claim.getClaimant().setContactByText(VerticalYesNo.YES);
        claim.getClaimant().setTextMessageNumber(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:claimant.textMessageNumber");
    }

    @Test
    void shouldReportOnlyThePhoneNumberWhenCallsAndTextsHaveNoNumber() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setPhoneNumber(null);
        claim.getClaimant().setContactByText(VerticalYesNo.YES);
        claim.getClaimant().setTextMessageNumber(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:claimant.phoneNumber");
    }

    private static String emailOfLength(int length) {
        String domain = "@test.test";
        return "x".repeat(length - domain.length()) + domain;
    }

    private static Set<PrivateLandlordAssuredGround> setOf(PrivateLandlordAssuredGround... grounds) {
        return new LinkedHashSet<>(Arrays.asList(grounds));
    }

}
