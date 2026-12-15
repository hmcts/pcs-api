package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import java.time.Clock;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalOtherGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeType;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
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
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CitizenPossessionClaimValidatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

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
            "REQUIRED:claimDueToRentArrears",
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

        assertThat(validate(claim))
            .containsExactly("REQUIRED:introGrounds_HasIntroductoryDemotedOtherGroundsForPossession");
    }

    @Test
    void shouldNeedAGroundOnAnExcludedTenancy() {
        CitizenPossessionClaim claim = excludedClaim(VerticalYesNo.YES);

        assertThat(validate(claim)).containsExactly("REQUIRED:introGrounds_IntroductoryDemotedOrOtherGrounds");
    }

    @Test
    void shouldNeedAReasonForEachExcludedGroundButRentArrears() {
        CitizenPossessionClaim claim = excludedClaim(VerticalYesNo.YES, IntroductoryDemotedOrOtherGrounds.values());
        claim.getIntroductoryDemotedOrOtherGroundsForPossession().setOtherGroundDescription("Unlicensed occupier");
        claim.getIntroductoryDemotedOtherGroundReason().setAntiSocialBehaviourGround("x".repeat(501));

        assertThat(validate(claim)).containsExactly(
            "TOO_LONG:antiSocialBehaviourGround",
            "REQUIRED:breachOfTheTenancyGround",
            "REQUIRED:absoluteGrounds",
            "REQUIRED:otherGround");
    }

    @Test
    void shouldNeedDetailsOfAnOtherExcludedGround() {
        CitizenPossessionClaim claim = excludedClaim(VerticalYesNo.YES, IntroductoryDemotedOrOtherGrounds.OTHER);
        claim.getIntroductoryDemotedOtherGroundReason().setOtherGround("They are a lodger");

        assertThat(validate(claim)).containsExactly("REQUIRED:introGrounds_OtherGroundDescription");
    }

    @Test
    void shouldNeedTheArrearsForAnExcludedRentArrearsGround() {
        CitizenPossessionClaim claim = excludedClaim(VerticalYesNo.YES, IntroductoryDemotedOrOtherGrounds.RENT_ARREARS);
        claim.getRentArrears().setTotal(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:rentArrears_Total");
    }

    @Test
    void shouldAcceptAnExcludedTenancyWithNoGroundsAndDropTheArrears() {
        CitizenPossessionClaim claim = excludedClaim(VerticalYesNo.NO);

        assertThat(validate(claim)).containsExactly("REQUIRED:noGrounds");

        claim.getIntroductoryDemotedOtherGroundReason().setNoGrounds("Lodger of the landlord");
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

    private static CitizenPossessionClaim excludedClaim(VerticalYesNo hasGrounds,
                                                        IntroductoryDemotedOrOtherGrounds... grounds) {
        CitizenPossessionClaim claim = excludedClaim();
        claim.setIntroductoryDemotedOrOtherGroundsForPossession(IntroductoryDemotedOtherGroundsForPossession.builder()
            .hasIntroductoryDemotedOtherGroundsForPossession(hasGrounds)
            .introductoryDemotedOrOtherGrounds(grounds.length == 0 ? null : Set.of(grounds))
            .build());
        claim.setIntroductoryDemotedOtherGroundReason(new IntroductoryDemotedOtherGroundReason());
        return claim;
    }

    @Test
    void shouldNeedTheRentAmountAndFrequencyForARentArrearsGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentDetails().setCurrentRent(null);
        claim.getRentDetails().setFrequency(null);

        assertThat(validate(claim)).containsExactly(
            "REQUIRED:rentDetails_CurrentRent",
            "REQUIRED:rentDetails_Frequency");
    }

    @Test
    void shouldNeedTheRentPaymentPatternWhenTheRentFrequencyIsOther() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentDetails().setFrequency(RentPaymentFrequency.OTHER);
        claim.getRentStatement().setRentPaymentPattern(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:rentStatement.rentPaymentPattern");

        claim.getRentStatement().setRentPaymentPattern(CitizenClaimRentPaymentPattern.INFORMAL);
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedTheIntervalForRentPaidAtFixedIntervalsWithACreatedStatement() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentDetails().setFrequency(RentPaymentFrequency.OTHER);
        claim.getRentStatement().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        claim.getRentArrears().setProofType(RentArrearsProofType.TABLE);

        assertThat(validate(claim)).containsExactlyInAnyOrder(
            "REQUIRED:rentStatement.rentIntervalCount", "REQUIRED:rentStatement.rentIntervalUnit");

        claim.getRentStatement().setRentIntervalCount(0);
        claim.getRentStatement().setRentIntervalUnit(CitizenClaimRentIntervalUnit.MONTHS);
        assertThat(validate(claim)).containsExactly("REQUIRED:rentStatement.rentIntervalCount");

        claim.getRentStatement().setRentIntervalCount(2);
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNotNeedAnIntervalForRentPaidAtFixedIntervalsWithAnUploadedStatement() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentDetails().setFrequency(RentPaymentFrequency.OTHER);
        claim.getRentStatement().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        withUploadedStatement(claim);

        assertThat(validate(claim)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -2})
    void shouldRefuseAnIntervalCountUnderOneWhateverTheProof(int count) {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentDetails().setFrequency(RentPaymentFrequency.OTHER);
        claim.getRentStatement().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        withUploadedStatement(claim);
        claim.getRentStatement().setRentIntervalCount(count);
        claim.getRentStatement().setRentIntervalUnit(CitizenClaimRentIntervalUnit.WEEKS);

        assertThat(validate(claim)).containsExactly("REQUIRED:rentStatement.rentIntervalCount");
    }

    @Test
    void shouldNotNeedAnIntervalForInformalRent() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentDetails().setFrequency(RentPaymentFrequency.OTHER);
        claim.getRentStatement().setRentPaymentPattern(CitizenClaimRentPaymentPattern.INFORMAL);

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldAcceptAnOtherFrequencyGivenAsAFixedInterval() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentDetails().setFrequency(RentPaymentFrequency.OTHER);
        claim.getRentStatement().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        claim.getRentStatement().setRentIntervalCount(1);
        claim.getRentStatement().setRentIntervalUnit(CitizenClaimRentIntervalUnit.WEEKS);

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedTheRentDueWeekdayForWeeklyRentWithACreatedStatement() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentDetails().setFrequency(RentPaymentFrequency.WEEKLY);
        claim.getRentArrears().setProofType(RentArrearsProofType.TABLE);
        claim.getRentStatement().setRentDueWeekday(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:rentStatement.rentDueWeekday");

        claim.getRentStatement().setRentDueWeekday(CitizenClaimWeekday.FRIDAY);
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNotNeedTheRentDueWeekdayUnlessWeeklyWithACreatedStatement() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentDetails().setFrequency(RentPaymentFrequency.WEEKLY);
        withUploadedStatement(claim);

        assertThat(validate(claim)).isEmpty();

        claim.getRentArrears().setProofType(RentArrearsProofType.TABLE);
        claim.getRentDetails().setFrequency(RentPaymentFrequency.MONTHLY);
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldStillAcceptFortnightlyRent() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentDetails().setFrequency(RentPaymentFrequency.FORTNIGHTLY);

        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedTheRentForAWalesRentArrearsGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getRentDetails().setCurrentRent(null);

        assertThat(validate(claim)).contains("REQUIRED:rentDetails_CurrentRent");
    }

    @Test
    void shouldNeedTheArrearsForARentArrearsGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setTotal(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:rentArrears_Total");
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
        claim.getIntroductoryDemotedOrOtherGroundsForPossession().setIntroductoryDemotedOrOtherGrounds(null);
        claim.setClaimDueToRentArrears(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:introGrounds_IntroductoryDemotedOrOtherGrounds");
    }

    @Test
    void shouldNeedAReasonForEachGroundOfAnOtherTenancyButRentArrears() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeOtherTenancyClaim();
        claim.getIntroductoryDemotedOrOtherGroundsForPossession()
            .setIntroductoryDemotedOrOtherGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.values()));
        claim.setIntroductoryDemotedOtherGroundReason(
            IntroductoryDemotedOtherGroundReason.builder().antiSocialBehaviourGround("x".repeat(501)).build());

        assertThat(validate(claim)).containsExactly(
            "TOO_LONG:antiSocialBehaviourGround",
            "REQUIRED:breachOfTheTenancyGround",
            "REQUIRED:absoluteGrounds",
            "REQUIRED:otherGround");
    }

    @Test
    void shouldNeedTheArrearsOnlyWhenAnOtherTenancyClaimsRentArrears() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeOtherTenancyClaim();
        claim.setRentArrears(null);

        assertThat(validate(claim)).contains("REQUIRED:rentArrears_Total");

        claim.getIntroductoryDemotedOrOtherGroundsForPossession()
            .setIntroductoryDemotedOrOtherGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS));
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedAnEstateManagementGroundAndAReasonForEachWithSection160() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getGroundsForPossessionWales().setEstateManagementGrounds(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:possessionGroundsWales_EstateManagementGrounds");

        claim.getGroundsForPossessionWales().setEstateManagementGrounds(Set.of(EstateManagementGroundsWales.CHARITIES));
        assertThat(validate(claim)).containsExactly("REQUIRED:walesCharitiesReason");
    }

    @Test
    void shouldAcceptACompleteClaimOnASecureContractAndNeedItsOwnReasons() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesSecureContractClaim();

        assertThat(validate(claim)).isEmpty();

        claim.getGroundsReasonsWales().setSecureCharitiesReason(null);
        claim.getGroundsReasonsWales().setCharitiesReason("The standard contract reason");
        assertThat(validate(claim)).containsExactly("REQUIRED:walesSecureCharitiesReason");
    }

    @Test
    void shouldNeedASecureContractGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesSecureContractClaim();
        claim.setSecureContractGroundsForPossessionWales(null);
        claim.setGroundsForPossessionWales(CitizenPossessionClaimFixtures.completeWalesClaim()
                                               .getGroundsForPossessionWales());

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds");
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

    @Test
    void shouldRefuseANoticeServiceDateThatIsNotBeforeToday() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getNoticeServedDetails().setPostedDate(TODAY);
        claim.getNoticeServedDetails().setEmailSentDate(TODAY.plusDays(1));

        assertThat(validateOn(claim))
            .containsExactly("NOT_IN_PAST:notice_PostedDate", "NOT_IN_PAST:notice_EmailSentDate");
    }

    @Test
    void shouldRefuseATenancyOrContractThatBeginsTodayOrLater() {
        CitizenPossessionClaim england = CitizenPossessionClaimFixtures.completeClaim();
        england.getTenancyLicenceDetails().setTenancyLicenceDate(TODAY);
        CitizenPossessionClaim wales = CitizenPossessionClaimFixtures.completeWalesClaim();
        wales.getOccupationLicenceDetailsWales().setLicenceStartDate(TODAY.plusDays(1));

        assertThat(validateOn(england)).containsExactly("NOT_IN_PAST:tenancy_TenancyLicenceDate");
        assertThat(validateOn(wales)).containsExactly("NOT_IN_PAST:occupationLicenceDetailsWales.licenceStartDate");
    }

    @Test
    void shouldRefuseAWelshDocumentServedTodayOrLater() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getWelshCompliance().getWrittenTermsService().setMethods(Set.of(NoticeServiceMethod.FIRST_CLASS_POST));
        claim.getWelshCompliance().getWrittenTermsService().setPostedDate(TODAY);

        assertThat(validateOn(claim)).containsExactly("NOT_IN_PAST:welshCompliance.writtenTermsService.postedDate");
    }

    @Test
    void shouldNeedTheTownOfEveryAddressAsTheLegalRepJourneyDoes() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().getAddress().setPostTown(" ");
        claim.getDefendants().getFirst().getValue().setAddressKnown(VerticalYesNo.YES);
        claim.getDefendants().getFirst().getValue().setAddressSameAsPossession(VerticalYesNo.NO);
        claim.getDefendants().getFirst().getValue().setCorrespondenceAddress(
            AddressUK.builder().addressLine1("1 Other Road").postCode("LS2 2BB").build());

        assertThat(validate(claim)).containsExactly(
            "REQUIRED:claimant.address.PostTown", "REQUIRED:defendants[0].correspondenceAddress.PostTown");
    }

    @Test
    void shouldCheckTheFormatOfAClaimantsPostcodeButNotADefendantsAsTheLegalRepJourneyDoes() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().getAddress().setPostCode("12345");
        claim.getDefendants().getFirst().getValue().setAddressKnown(VerticalYesNo.YES);
        claim.getDefendants().getFirst().getValue().setAddressSameAsPossession(VerticalYesNo.NO);
        claim.getDefendants().getFirst().getValue().setCorrespondenceAddress(
            AddressUK.builder().addressLine1("1 Other Road").postTown("Leeds").postCode("12345").build());

        assertThat(validate(claim)).containsExactly("INVALID_FORMAT:claimant.address.PostCode");
    }

    @Test
    void shouldNeedEachDocumentTheClaimantSaysTheyCanUpload() {
        CitizenPossessionClaim england = CitizenPossessionClaimFixtures.completeClaim();
        england.getTenancyLicenceDetails().setTenancyLicenceDocuments(null);
        england.getNoticeServedDetails().setDocuments(List.of());
        england.getRentArrears().setProofType(RentArrearsProofType.UPLOAD_STATEMENT);
        CitizenPossessionClaim wales = CitizenPossessionClaimFixtures.completeWalesClaim();
        wales.getRequiredDocumentsWales().setEnergyPerformance(null);

        assertThat(validate(england)).containsExactly(
            "REQUIRED:tenancy_TenancyLicenceDocuments", "REQUIRED:notice_Documents",
            "REQUIRED:rentArrears_StatementDocuments");
        assertThat(validate(wales)).containsExactly("REQUIRED:walesDocs_EnergyPerformance");
    }

    private List<String> validateOn(CitizenPossessionClaim claim) {
        return new CitizenPossessionClaimValidator(Clock.fixed(TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(),
                                                               ZoneOffset.UTC))
            .validateForSubmit(applicableAnswers.of(claim));
    }

    private static void withUploadedStatement(CitizenPossessionClaim claim) {
        claim.getRentArrears().setProofType(RentArrearsProofType.UPLOAD_STATEMENT);
        claim.getRentArrears().setStatementDocuments(claim.getTenancyLicenceDetails().getTenancyLicenceDocuments());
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
        claim.getGroundsForPossession().setRegulatedMandatoryGrounds(null);
        claim.getGroundsForPossession().setRegulatedDiscretionaryGrounds(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds");

        claim.getGroundsForPossession()
            .setRegulatedDiscretionaryGrounds(Set.of(PrivateLandlordRegulatedDiscretionaryGround.OTHERS));
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedAReasonForEachRegulatedGroundAndDetailsOfOthers() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeRegulatedClaim();
        claim.setRegulatedGroundReasons(null);
        claim.getGroundsForPossession().setRegulatedOtherGroundDescription(null);

        assertThat(validate(claim)).containsExactlyInAnyOrder(
            "REQUIRED:plGrounds_RegulatedOtherGroundDescription",
            "REQUIRED:plRegulatedReasons_Ground13",
            "REQUIRED:plRegulatedReasons_Ground1"
        );
    }

    @Test
    void shouldAskWhetherRentIsOwedOnlyWithRegulatedGroundOne() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeRegulatedClaim();
        claim.getGroundsForPossession().setRegulatedOwedRent(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:plGrounds_RegulatedOwedRent");

        claim.getGroundsForPossession()
            .setRegulatedDiscretionaryGrounds(Set.of(PrivateLandlordRegulatedDiscretionaryGround.OTHERS));
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedTheRentArrearsOnlyWhenRentIsOwedOnARegulatedTenancy() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeRegulatedClaim();
        claim.getRentArrears().setTotal(null);
        claim.getRentDetails().setCurrentRent(null);

        assertThat(validate(claim)).contains("REQUIRED:rentArrears_Total", "REQUIRED:rentDetails_CurrentRent");

        claim.getGroundsForPossession().setRegulatedOwedRent(VerticalYesNo.NO);
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldAcceptACompleteClaimForAPropertyInWales() {
        assertThat(validate(CitizenPossessionClaimFixtures.completeWalesClaim())).isEmpty();
    }

    @Test
    void shouldAskAPropertyInWalesWhetherItCanUploadEachRequiredDocument() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getRequiredDocumentsWales().setHasEnergyPerformanceCertificate(null);
        claim.getRequiredDocumentsWales().setHasGasSafetyReport(VerticalYesNo.NO);
        claim.getRequiredDocumentsWales().setNoGasReportReason(" ");
        claim.getRequiredDocumentsWales().setHasElectricalInstallationConditionReport(VerticalYesNo.NO);
        claim.getRequiredDocumentsWales().setNoEicrReason("x".repeat(501));

        assertThat(validate(claim)).containsExactly(
            "REQUIRED:walesDocs_HasEnergyPerformanceCertificate",
            "REQUIRED:walesDocs_NoGasReportReason",
            "TOO_LONG:walesDocs_NoEicrReason");
    }

    @Test
    void shouldNeedAReasonForEachWalesGroundExceptRentArrearsAndOthers() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.setGroundsReasonsWales(null);
        claim.getGroundsForPossessionWales().setPrivateLandlordOtherGroundsDetails(null);

        assertThat(validate(claim)).containsExactlyInAnyOrder(
            "REQUIRED:possessionGroundsWales_PrivateLandlordOtherGroundsDetails",
            "REQUIRED:walesBuildingWorksReason",
            "REQUIRED:walesReserveSuccessorsReason",
            "REQUIRED:walesLandlordBreakClauseS199Reason");
    }

    @Test
    void shouldNeedAWalesGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.setGroundsForPossessionWales(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds");
    }

    @Test
    void shouldNeedTheArrearsOfAWalesRentArrearsGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getGroundsForPossessionWales().setPrivateLandlordDiscretionaryGrounds(Set.of());
        claim.getGroundsForPossessionWales()
            .setMandatoryGrounds(Set.of(MandatoryGroundWales.SERIOUS_ARREARS_FIXED_TERM_S187));
        claim.getGroundsReasonsWales().setSeriousArrearsFixedTermS187Reason("Eight weeks unpaid");
        claim.getRentArrears().setTotal(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:rentArrears_Total");
    }

    @Test
    void shouldRefuseTextLongerThanItsColumn() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setFirstName("x".repeat(61));

        assertThat(validate(claim)).containsExactly("TOO_LONG:claimant.firstName");
    }

    @Test
    void shouldAskWhetherTheClaimIsForRentArrears() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        CitizenPossessionClaimFixtures.withoutGrounds(claim);

        assertThat(validate(claim)).containsExactly("REQUIRED:claimDueToRentArrears");
    }

    @Test
    void shouldNeedTheRentArrearsGroundsAndWhetherThereAreOthers() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setAssuredRentArrearsPossessionGrounds(null);
        claim.setHasOtherAdditionalGrounds(null);

        assertThat(validate(claim))
            .containsExactly("REQUIRED:rentArrears_RentArrearsGrounds", "REQUIRED:hasOtherAdditionalGrounds");
    }

    @Test
    void shouldNeedAGroundWhenTheClaimIsNotForRentArrears() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setClaimDueToRentArrears(YesOrNo.NO);

        assertThat(validate(claim)).containsExactly("REQUIRED:grounds");

        claim.getGroundsForPossession()
            .setNoArrearsDiscretionaryGrounds(Set.of(PrivateLandlordAssuredDiscretionaryGround.GROUND_12));
        assertThat(validate(claim)).containsExactly("REQUIRED:plAssuredReasons_Ground12");
    }

    @Test
    void shouldTreatGroundSetsHoldingOnlyNullsAsMissing() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getAssuredRentArrearsPossessionGrounds().setRentArrearsGrounds(setOf((AssuredRentArrearsGround) null));
        claim.getGroundsForPossession().setAdditionalMandatoryGrounds(
            setOf((PrivateLandlordAssuredAdditionalMandatoryGround) null));
        claim.getGroundsForPossession().setAdditionalDiscretionaryGrounds(null);

        assertThat(validate(claim)).containsExactly("REQUIRED:rentArrears_RentArrearsGrounds", "REQUIRED:grounds");
    }

    @Test
    void shouldTreatANullRentArrearsGroundAsAMissingAnswer() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.draftObjectMapper().readValue(
            "{\"rentArrears_RentArrearsGrounds\":[null,\"SERIOUS_RENT_ARREARS_GROUND8\"]}",
            CitizenPossessionClaim.class);
        CitizenPossessionClaim complete = CitizenPossessionClaimFixtures.completeClaim();
        complete.getAssuredRentArrearsPossessionGrounds()
            .setRentArrearsGrounds(claim.getAssuredRentArrearsPossessionGrounds().getRentArrearsGrounds());

        assertThat(complete.getAssuredRentArrearsPossessionGrounds().getRentArrearsGrounds()).containsNull();
        assertThat(validate(complete)).containsExactly("REQUIRED:rentArrears_RentArrearsGrounds");
    }

    @Test
    void shouldNeedDetailsForTheOtherGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGroundsForPossession().setAdditionalOtherGround(Set.of(AssuredAdditionalOtherGround.OTHER));

        assertThat(validate(claim)).containsExactly("REQUIRED:plGrounds_AdditionalOtherGroundDescription");

        claim.getGroundsForPossession().setAdditionalOtherGroundDescription("The tenant sublet without consent.");
        assertThat(validate(claim)).isEmpty();
    }

    @Test
    void shouldNeedAReasonForEveryGroundThatIsNotARentArrearsGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setAssuredGroundReasons(null);

        assertThat(validate(claim)).containsExactlyInAnyOrder(
            "REQUIRED:plAssuredReasons_Ground1A",
            "REQUIRED:plAssuredReasons_Ground14");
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
        claim.getRentArrears().setRecoveryAttemptDetails("x".repeat(501));
        claim.getRentDetails().setFrequency(RentPaymentFrequency.OTHER);
        claim.getRentStatement().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        claim.getRentStatement().setRentIntervalCount(1);
        claim.getRentStatement().setRentIntervalUnit(CitizenClaimRentIntervalUnit.WEEKS);

        assertThat(validate(claim)).containsExactly("TOO_LONG:rentArrears_RecoveryAttemptDetails");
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

        assertThat(validate(claim)).containsExactly("REQUIRED:rentArrears_ArrearsAtNoticeDate");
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
        claim.setHasOtherAdditionalGrounds(YesOrNo.NO);
        claim.setAssuredGroundReasons(null);
        claim.getNoticeServedDetails().setServiceMethods(Set.of(NoticeServiceMethod.FIRST_CLASS_POST));
        claim.getNoticeServedDetails().setEmailAddress("x".repeat(300));
        claim.getRentDetails().setFrequency(RentPaymentFrequency.MONTHLY);
        claim.getRentStatement().setRentIntervalCount(0);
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

    @SafeVarargs
    private static <T> Set<T> setOf(T... values) {
        return new LinkedHashSet<>(Arrays.asList(values));
    }

}
