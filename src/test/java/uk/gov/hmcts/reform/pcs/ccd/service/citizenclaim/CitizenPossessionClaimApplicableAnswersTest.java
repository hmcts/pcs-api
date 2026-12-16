package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsReasonsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WelshCompliance;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import java.math.BigDecimal;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentIntervalUnit;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPaymentPattern;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPeriodEntry;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWeekday;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaimFixtures;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CitizenPossessionClaimApplicableAnswersTest {

    private final CitizenPossessionClaimApplicableAnswers underTest =
        new CitizenPossessionClaimApplicableAnswers(CitizenPossessionClaimFixtures.draftObjectMapper());

    @Test
    void shouldKeepEverythingInTheSelfConsistentFixture() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();

        assertThat(underTest.of(claim)).isEqualTo(claim);
    }

    @Test
    void shouldDropTheHelpWithFeesAnswersThatNoLongerApply() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setHelpWithFees(CitizenClaimHelpWithFees.builder()
                                  .needHwf(VerticalYesNo.NO)
                                  .appliedForHwf(VerticalYesNo.YES)
                                  .hwfReference("HWF-A1B-23C")
                                  .build());

        assertThat(underTest.of(claim).getHelpWithFees())
            .isEqualTo(CitizenClaimHelpWithFees.builder().needHwf(VerticalYesNo.NO).build());

        claim.setHelpWithFees(CitizenClaimHelpWithFees.builder()
                                  .needHwf(VerticalYesNo.YES)
                                  .appliedForHwf(VerticalYesNo.NO)
                                  .hwfReference("HWF-A1B-23C")
                                  .build());

        assertThat(underTest.of(claim).getHelpWithFees())
            .isEqualTo(CitizenClaimHelpWithFees.builder()
                           .needHwf(VerticalYesNo.YES)
                           .appliedForHwf(VerticalYesNo.NO)
                           .build());
    }

    @Test
    void shouldKeepTheHelpWithFeesReferenceOfAClaimantWhoAppliedForIt() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        CitizenClaimHelpWithFees helpWithFees = CitizenClaimHelpWithFees.builder()
            .needHwf(VerticalYesNo.YES)
            .appliedForHwf(VerticalYesNo.YES)
            .hwfReference("HWF-A1B-23C")
            .build();
        claim.setHelpWithFees(helpWithFees);

        assertThat(underTest.of(claim).getHelpWithFees()).isEqualTo(helpWithFees);
    }

    @Test
    void shouldKeepOnlyTheOccupationContractForAPropertyInWales() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getEligibility().setLegislativeCountry(LegislativeCountry.WALES);
        claim.setOccupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
            .occupationLicenceTypeWales(OccupationLicenceTypeWales.SECURE_CONTRACT)
            .otherLicenceTypeDetails("Left from Other")
            .licenceStartDate(LocalDate.of(2023, 4, 1))
            .hasCopyOfLicence(VerticalYesNo.YES)
            .reasonsForNoLicenceDocuments("Left from No")
            .licenceDocuments(claim.getTenancyLicenceDetails().getTenancyLicenceDocuments())
            .build());

        CitizenPossessionClaim applicable = underTest.of(claim);

        OccupationLicenceDetailsWales contract = applicable.getOccupationLicenceDetailsWales();
        assertThat(applicable.getTenancyLicenceDetails()).isNull();
        assertThat(contract.getOccupationLicenceTypeWales()).isEqualTo(OccupationLicenceTypeWales.SECURE_CONTRACT);
        assertThat(contract.getOtherLicenceTypeDetails()).isNull();
        assertThat(contract.getReasonsForNoLicenceDocuments()).isNull();
        assertThat(contract.getLicenceStartDate()).isEqualTo(LocalDate.of(2023, 4, 1));
        assertThat(contract.getLicenceDocuments()).hasSize(1);
    }

    @Test
    void shouldKeepAdditionalClaimantsOnlyWhenThereAreOtherClaimants() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setHasAdditionalClaimants(VerticalYesNo.YES);
        claim.setAdditionalClaimants(List.of(ListValue.<AdditionalClaimantDetails>builder().id("1").value(
            AdditionalClaimantDetails.builder()
                .claimantType(AdditionalClaimantType.ORGANISATION)
                .firstName("Left").lastName("Over").organisationName("Joint Lettings Ltd")
                .contactByPhone(VerticalYesNo.NO).phoneNumber("07700900000")
                .contactByText(VerticalYesNo.NO).textMessageNumber("07700900001")
                .build()).build()));

        AdditionalClaimantDetails kept = underTest.of(claim).getAdditionalClaimants().getFirst().getValue();

        assertThat(kept.getOrganisationName()).isEqualTo("Joint Lettings Ltd");
        assertThat(kept.getFirstName()).isNull();
        assertThat(kept.getLastName()).isNull();
        assertThat(kept.getPhoneNumber()).isNull();
        assertThat(kept.getTextMessageNumber()).isNull();

        claim.setHasAdditionalClaimants(VerticalYesNo.NO);
        assertThat(underTest.of(claim).getAdditionalClaimants()).isNull();
    }

    @Test
    void shouldAskOnlyTheExcludedGroundsForAnExcludedTenancy() {
        CitizenPossessionClaim claim = excludedClaim(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL);
        claim.getIntroductoryDemotedOrOtherGroundsForPossession().setOtherGroundDescription("Left from Other");
        claim.getIntroductoryDemotedOtherGroundReason().setAntiSocialBehaviourGround("Noise");
        claim.getIntroductoryDemotedOtherGroundReason().setOtherGround("Not chosen");
        claim.getIntroductoryDemotedOtherGroundReason().setNoGrounds("Not asked");

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getClaimDueToRentArrears()).isNull();
        assertThat(applicable.getAssuredRentArrearsPossessionGrounds()).isNull();
        assertThat(applicable.getGroundsForPossession()).isNull();
        assertThat(applicable.getAssuredGroundReasons()).isNull();
        assertThat(applicable.getIntroductoryDemotedOrOtherGroundsForPossession().getOtherGroundDescription())
            .isNull();
        IntroductoryDemotedOtherGroundReason reasons = applicable.getIntroductoryDemotedOtherGroundReason();
        assertThat(reasons.getAntiSocialBehaviourGround()).isEqualTo("Noise");
        assertThat(reasons.getOtherGround()).isNull();
        assertThat(reasons.getNoGrounds()).isNull();
        assertThat(applicable.hasRentArrearsGround()).isFalse();
        assertThat(applicable.getRentArrears()).isNull();
    }

    @Test
    void shouldKeepOnlyTheNoGroundsReasonWhenAnExcludedTenancyHasNoGrounds() {
        CitizenPossessionClaim claim = excludedClaim(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS);
        claim.getIntroductoryDemotedOrOtherGroundsForPossession()
            .setHasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.NO);
        claim.getIntroductoryDemotedOtherGroundReason().setNoGrounds("A lodger");

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getIntroductoryDemotedOrOtherGroundsForPossession()
                       .getIntroductoryDemotedOrOtherGrounds()).isNull();
        assertThat(applicable.getIntroductoryDemotedOtherGroundReason())
            .isEqualTo(IntroductoryDemotedOtherGroundReason.builder().noGrounds("A lodger").build());
        assertThat(applicable.hasRentArrearsGround()).isFalse();
    }

    @Test
    void shouldKeepTheArrearsForAnExcludedRentArrearsGround() {
        CitizenPossessionClaim applicable = underTest.of(excludedClaim(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS));

        assertThat(applicable.hasRentArrearsGround()).isTrue();
        assertThat(applicable.getRentArrears()).isNotNull();
    }

    @Test
    void shouldDropTheIntroductoryDemotedOtherGroundsForAnAssuredTenancy() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setIntroductoryDemotedOrOtherGroundsForPossession(IntroductoryDemotedOtherGroundsForPossession.builder()
            .introductoryDemotedOrOtherGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.OTHER)).build());
        claim.setIntroductoryDemotedOtherGroundReason(
            IntroductoryDemotedOtherGroundReason.builder().otherGround("Stale").build());

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getIntroductoryDemotedOrOtherGroundsForPossession()).isNull();
        assertThat(applicable.getIntroductoryDemotedOtherGroundReason()).isNull();
        assertThat(applicable.getAssuredRentArrearsPossessionGrounds().getRentArrearsGrounds()).isNotEmpty();
    }

    @Test
    void shouldKeepTheAssuredGroundsDownTheBranchTakenAndTheReasonsOfTheGroundsChosen() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGroundsForPossession().setNoArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround
            .GROUND_7A));
        claim.getGroundsForPossession().setAdditionalOtherGroundDescription("No Other ground chosen");
        claim.getGroundsForPossession().setRegulatedOwedRent(VerticalYesNo.YES);
        claim.getAssuredGroundReasons().setReasonFor(PrivateLandlordAssuredGround.GROUND_7A, "Not chosen");

        CitizenPossessionClaim applicable = underTest.of(claim);

        PrivateLandlordGroundsForPossession grounds = applicable.getGroundsForPossession();
        assertThat(grounds.getAdditionalMandatoryGrounds())
            .containsExactly(PrivateLandlordAssuredAdditionalMandatoryGround.GROUND_1A);
        assertThat(grounds.getNoArrearsMandatoryGrounds()).isNull();
        assertThat(grounds.getAdditionalOtherGroundDescription()).isNull();
        assertThat(grounds.getRegulatedOwedRent()).isNull();
        assertThat(applicable.getAssuredGroundReasons().reasonFor(PrivateLandlordAssuredGround.GROUND_1A))
            .isEqualTo("I am selling the property.");
        assertThat(applicable.getAssuredGroundReasons().reasonFor(PrivateLandlordAssuredGround.GROUND_7A)).isNull();
    }

    @Test
    void shouldDropTheRentArrearsGroundsAndAdditionalGroundsWhenTheClaimIsNotForRentArrears() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setClaimDueToRentArrears(YesOrNo.NO);
        claim.getGroundsForPossession().setNoArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround
            .GROUND_7A));

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getAssuredRentArrearsPossessionGrounds()).isNull();
        assertThat(applicable.getHasOtherAdditionalGrounds()).isNull();
        assertThat(applicable.getGroundsForPossession().getAdditionalMandatoryGrounds()).isNull();
        assertThat(applicable.getGroundsForPossession().getNoArrearsMandatoryGrounds())
            .containsExactly(PrivateLandlordAssuredMandatoryGround.GROUND_7A);
        assertThat(applicable.getAssuredGroundReasons().reasonFor(PrivateLandlordAssuredGround.GROUND_1A)).isNull();
        assertThat(applicable.hasRentArrearsGround()).isFalse();
        assertThat(applicable.getRentArrears()).isNull();
    }

    @Test
    void shouldDropTheAdditionalGroundsTheCitizenSaidNoTo() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setHasOtherAdditionalGrounds(YesOrNo.NO);

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getGroundsForPossession().getAdditionalMandatoryGrounds()).isNull();
        assertThat(applicable.getGroundsForPossession().getAdditionalDiscretionaryGrounds()).isNull();
        assertThat(applicable.getAssuredGroundReasons()).isEqualTo(new PrivateLandlordAssuredGroundReasons());
    }

    @Test
    void shouldKeepOnlyTheWalesGroundsForAPropertyInWales() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        CitizenPossessionClaim assured = CitizenPossessionClaimFixtures.completeClaim();
        claim.setClaimDueToRentArrears(YesOrNo.YES);
        claim.setAssuredRentArrearsPossessionGrounds(assured.getAssuredRentArrearsPossessionGrounds());
        claim.setGroundsForPossession(assured.getGroundsForPossession());
        claim.setAssuredGroundReasons(assured.getAssuredGroundReasons());

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getClaimDueToRentArrears()).isNull();
        assertThat(applicable.getAssuredRentArrearsPossessionGrounds()).isNull();
        assertThat(applicable.getGroundsForPossession()).isNull();
        assertThat(applicable.getAssuredGroundReasons()).isNull();
        assertThat(applicable.getSecureContractGroundsForPossessionWales()).isNull();
        assertThat(applicable.getGroundsForPossessionWales().getPrivateLandlordDiscretionaryGrounds()).hasSize(3);
        assertThat(applicable.getGroundsReasonsWales()).isEqualTo(claim.getGroundsReasonsWales());
        assertThat(applicable.hasRentArrearsGround()).isTrue();
    }

    @Test
    void shouldKeepOnlyTheOfferedGroundsOfAnOtherTenancyAndTheReasonsOfThoseAskedOne() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeOtherTenancyClaim();
        claim.setClaimDueToRentArrears(YesOrNo.YES);
        claim.setGroundsForPossession(CitizenPossessionClaimFixtures.completeClaim().getGroundsForPossession());
        claim.getIntroductoryDemotedOrOtherGroundsForPossession()
            .setHasIntroductoryDemotedOtherGroundsForPossession(null);
        claim.getIntroductoryDemotedOrOtherGroundsForPossession().setOtherGroundDescription("Not asked");
        claim.getIntroductoryDemotedOtherGroundReason().setOtherGround("Unticked");

        CitizenPossessionClaim applicable = underTest.of(claim);

        IntroductoryDemotedOtherGroundsForPossession grounds =
            applicable.getIntroductoryDemotedOrOtherGroundsForPossession();
        assertThat(grounds.getHasIntroductoryDemotedOtherGroundsForPossession()).isEqualTo(VerticalYesNo.YES);
        assertThat(grounds.getIntroductoryDemotedOrOtherGrounds()).containsExactlyInAnyOrder(
            IntroductoryDemotedOrOtherGrounds.RENT_ARREARS, IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL,
            IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS);
        assertThat(grounds.getOtherGroundDescription()).isNull();
        assertThat(applicable.getIntroductoryDemotedOtherGroundReason()).isEqualTo(
            IntroductoryDemotedOtherGroundReason.builder()
                .antiSocialBehaviourGround("Noise every night").absoluteGrounds("Serious offence").build());
        assertThat(applicable.getClaimDueToRentArrears()).isNull();
        assertThat(applicable.getGroundsForPossession()).isNull();
        assertThat(applicable.hasRentArrearsGround()).isTrue();
        assertThat(applicable.getRentArrears()).isNotNull();
    }

    @Test
    void shouldDropTheRentArrearsAndWalesGroundsOfAnOtherContractWithoutTheRentArrearsGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesOtherContractClaim();
        claim.getIntroductoryDemotedOrOtherGroundsForPossession()
            .setIntroductoryDemotedOrOtherGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL));
        claim.setGroundsForPossessionWales(CitizenPossessionClaimFixtures.completeWalesClaim()
                                               .getGroundsForPossessionWales());
        claim.setGroundsReasonsWales(CitizenPossessionClaimFixtures.completeWalesClaim().getGroundsReasonsWales());

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.hasRentArrearsGround()).isFalse();
        assertThat(applicable.getRentArrears()).isNull();
        assertThat(applicable.getGroundsForPossessionWales()).isNull();
        assertThat(applicable.getGroundsReasonsWales()).isNull();
    }

    @Test
    void shouldDropTheEstateManagementGroundsAndTheirReasonsWithoutSection160() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getGroundsForPossessionWales().setPrivateLandlordDiscretionaryGrounds(
            Set.of(PrivateLandlordDiscretionaryGroundWales.RENT_ARREARS_S157));

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getGroundsForPossessionWales().getEstateManagementGrounds()).isNull();
        assertThat(applicable.getGroundsForPossessionWales().getPrivateLandlordOtherGroundsDetails()).isNull();
        assertThat(applicable.getGroundsReasonsWales())
            .isEqualTo(GroundsReasonsWales.builder().landlordBreakClauseS199Reason("Break clause used").build());
    }

    @Test
    void shouldKeepOnlyTheSecureContractGroundsOnASecureContract() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesSecureContractClaim();
        claim.setGroundsForPossessionWales(CitizenPossessionClaimFixtures.completeWalesClaim()
                                               .getGroundsForPossessionWales());
        claim.getGroundsReasonsWales().setLandlordBreakClauseS199Reason("Standard contract only");

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getGroundsForPossessionWales()).isNull();
        assertThat(applicable.getSecureContractGroundsForPossessionWales())
            .isEqualTo(CitizenPossessionClaimFixtures.completeWalesSecureContractClaim()
                           .getSecureContractGroundsForPossessionWales());
        assertThat(applicable.getGroundsReasonsWales().getLandlordBreakClauseS199Reason()).isNull();
        assertThat(applicable.getGroundsReasonsWales().getSecureOtherBreachOfContractReason()).isEqualTo("Kept a dog");
    }

    @Test
    void shouldDropTheWalesGroundsAndDocumentsForAPropertyInEngland() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        CitizenPossessionClaim wales = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.setGroundsForPossessionWales(wales.getGroundsForPossessionWales());
        claim.setGroundsReasonsWales(wales.getGroundsReasonsWales());
        claim.setWelshCompliance(new WelshCompliance());
        claim.setRequiredDocumentsWales(new WalesDocuments());
        claim.getRequiredDocumentsWales().setHasEnergyPerformanceCertificate(VerticalYesNo.NO);
        claim.getRequiredDocumentsWales().setNoEpcReason("Not asked");

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getGroundsForPossessionWales()).isNull();
        assertThat(applicable.getGroundsReasonsWales()).isNull();
        assertThat(applicable.getRequiredDocumentsWales()).isNull();
        assertThat(applicable.getWelshCompliance()).isNull();
    }

    @Test
    void shouldKeepEverythingInTheSelfConsistentRegulatedFixture() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeRegulatedClaim();

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getGroundsForPossession()).isEqualTo(claim.getGroundsForPossession());
        assertThat(applicable.getRegulatedGroundReasons()).isEqualTo(claim.getRegulatedGroundReasons());
        assertThat(applicable.getRentArrears()).isEqualTo(claim.getRentArrears());
        assertThat(applicable.hasRentArrearsGround()).isTrue();
    }

    @Test
    void shouldKeepOnlyTheRegulatedGroundsForARegulatedTenancy() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeRegulatedClaim();
        CitizenPossessionClaim assured = CitizenPossessionClaimFixtures.completeClaim();
        claim.setClaimDueToRentArrears(YesOrNo.YES);
        claim.setAssuredRentArrearsPossessionGrounds(assured.getAssuredRentArrearsPossessionGrounds());
        claim.setAssuredGroundReasons(assured.getAssuredGroundReasons());
        claim.getGroundsForPossession().setAdditionalMandatoryGrounds(
            Set.of(PrivateLandlordAssuredAdditionalMandatoryGround.GROUND_1A));
        claim.getRegulatedGroundReasons().setReasonFor(PrivateLandlordRegulatedGround.REGULATED_GROUND_9, "Stale");

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getClaimDueToRentArrears()).isNull();
        assertThat(applicable.getAssuredRentArrearsPossessionGrounds()).isNull();
        assertThat(applicable.getAssuredGroundReasons()).isNull();
        assertThat(applicable.getGroundsForPossession().getAdditionalMandatoryGrounds()).isNull();
        assertThat(applicable.getGroundsForPossession().getRegulatedMandatoryGrounds())
            .containsExactly(PrivateLandlordRegulatedMandatoryGround.REGULATED_GROUND_13);
        assertThat(applicable.getRegulatedGroundReasons().reasonFor(PrivateLandlordRegulatedGround.REGULATED_GROUND_13))
            .isEqualTo("Let as a holiday home");
        assertThat(applicable.getRegulatedGroundReasons().reasonFor(PrivateLandlordRegulatedGround.REGULATED_GROUND_9))
            .isNull();
    }

    @Test
    void shouldDropTheOwedRentAnswerAndTheArrearsWithoutRegulatedGroundOne() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeRegulatedClaim();
        claim.getGroundsForPossession().setRegulatedDiscretionaryGrounds(null);

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getGroundsForPossession().getRegulatedOwedRent()).isNull();
        assertThat(applicable.getGroundsForPossession().getRegulatedOtherGroundDescription()).isNull();
        assertThat(applicable.hasRentArrearsGround()).isFalse();
        assertThat(applicable.getRentArrears()).isNull();
    }

    @Test
    void shouldDropTheArrearsWhenRegulatedGroundOneIsNotForRentOwed() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeRegulatedClaim();
        claim.getGroundsForPossession().setRegulatedOwedRent(VerticalYesNo.NO);

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getGroundsForPossession().getRegulatedOwedRent()).isEqualTo(VerticalYesNo.NO);
        assertThat(applicable.getRentArrears()).isNull();
    }

    @Test
    void shouldDropTheRegulatedGroundsForOtherTenancyTypes() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGroundsForPossession().setRegulatedMandatoryGrounds(
            Set.of(PrivateLandlordRegulatedMandatoryGround.REGULATED_GROUND_13));
        claim.setRegulatedGroundReasons(CitizenPossessionClaimFixtures.completeRegulatedClaim()
            .getRegulatedGroundReasons());

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getGroundsForPossession().getRegulatedMandatoryGrounds()).isNull();
        assertThat(applicable.getRegulatedGroundReasons()).isNull();
        assertThat(applicable.getAssuredRentArrearsPossessionGrounds().getRentArrearsGrounds()).isNotEmpty();
    }

    @Test
    void shouldKeepAReasonOrADocumentForEachRequiredDocumentAnswer() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getRequiredDocumentsWales().setNoEpcReason("Left from Yes");
        claim.getRequiredDocumentsWales().setGasSafetyReport(claim.getRequiredDocumentsWales().getEnergyPerformance());

        WalesDocuments documents = underTest.of(claim).getRequiredDocumentsWales();

        assertThat(documents.getNoEpcReason()).isNull();
        assertThat(documents.getEnergyPerformance()).hasSize(1);
        assertThat(documents.getGasSafetyReport()).isNull();
        assertThat(documents.getNoGasReportReason()).isEqualTo("The property has no gas supply");
    }

    @Test
    void shouldDropAnOccupationContractForAPropertyInEngland() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setOccupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
            .occupationLicenceTypeWales(OccupationLicenceTypeWales.OTHER)
            .otherLicenceTypeDetails("Not asked")
            .build());
        claim.getTenancyLicenceDetails().setDetailsOfOtherTypeOfTenancyLicence("Not asked for an assured tenancy");
        claim.getTenancyLicenceDetails().setReasonsForNoTenancyLicenceDocuments("Not asked with a copy");

        CitizenPossessionClaim applicable = underTest.of(claim);

        TenancyLicenceDetails tenancy = applicable.getTenancyLicenceDetails();
        assertThat(applicable.getOccupationLicenceDetailsWales()).isNull();
        assertThat(tenancy.getPrivateLandlordTypeOfTenancyLicence())
            .isEqualTo(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY);
        assertThat(tenancy.getDetailsOfOtherTypeOfTenancyLicence()).isNull();
        assertThat(tenancy.getReasonsForNoTenancyLicenceDocuments()).isNull();
        assertThat(tenancy.getTenancyLicenceDocuments()).hasSize(1);
    }

    @Test
    void shouldNotChangeTheOriginalOrShareItsObjects() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setHasOtherAdditionalGrounds(YesOrNo.NO);

        CitizenPossessionClaim applicable = underTest.of(claim);
        applicable.getTenancyLicenceDetails().getTenancyLicenceDocuments().getFirst().getValue()
            .setFilename("renamed.pdf");

        assertThat(claim.getGroundsForPossession().getAdditionalMandatoryGrounds()).isNotEmpty();
        assertThat(claim.getTenancyLicenceDetails().getTenancyLicenceDocuments().getFirst().getValue().getFilename())
            .isEqualTo("tenancy.pdf");
    }

    @Test
    void shouldLeaveOutTheConfirmedSectionsAsTheyAreJourneyStateNotAnAnswer() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setConfirmedSections(Set.of(CitizenClaimSection.CLAIMANT));

        assertThat(underTest.of(claim).getConfirmedSections()).isNull();
        assertThat(claim.getConfirmedSections()).containsExactly(CitizenClaimSection.CLAIMANT);
    }

    @Test
    void shouldKeepOnlyTheRentEvidenceTheProofTypeNames() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setStatementDocuments(claim.getTenancyLicenceDetails().getTenancyLicenceDocuments());
        claim.getRentStatement().setRentHistoryTable(List.of(ListValue.<CitizenClaimRentPeriodEntry>builder()
                                                               .value(CitizenClaimRentPeriodEntry.builder().build())
                                                               .build()));

        claim.getRentArrears().setProofType(RentArrearsProofType.TABLE);
        CitizenPossessionClaim table = underTest.of(claim);
        assertThat(table.getRentStatement().getRentHistoryTable()).hasSize(1);
        assertThat(table.getRentArrears().getStatementDocuments()).isNull();

        claim.getRentArrears().setProofType(RentArrearsProofType.UPLOAD_STATEMENT);
        CitizenPossessionClaim upload = underTest.of(claim);
        assertThat(upload.getRentArrears().getStatementDocuments()).hasSize(1);
        assertThat(upload.getRentStatement().getRentHistoryTable()).isNull();
    }

    @Test
    void shouldDescribeAnOtherFrequencyFromThePaymentPatternAndIgnoreItOtherwise() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentDetails().setOtherFrequency("Sent by the frontend");
        claim.getRentStatement().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        claim.getRentStatement().setRentIntervalCount(3);
        claim.getRentStatement().setRentIntervalUnit(CitizenClaimRentIntervalUnit.WEEKS);

        CitizenPossessionClaim monthly = underTest.of(claim);
        assertThat(monthly.getRentDetails().getOtherFrequency()).isNull();
        assertThat(monthly.getRentStatement().getRentPaymentPattern()).isNull();
        assertThat(monthly.getRentDetails().getCalculatedDailyCharge()).isNotNull();

        claim.getRentDetails().setFrequency(RentPaymentFrequency.OTHER);
        CitizenPossessionClaim other = underTest.of(claim);
        assertThat(other.getRentDetails().getOtherFrequency()).isEqualTo("Every 3 weeks");
        assertThat(other.getRentDetails().getDailyCharge()).isNotNull();
        assertThat(other.getRentDetails().getCalculatedDailyCharge()).isNull();
    }

    @Test
    void shouldIgnoreTheRentPaymentPatternUnlessTheFrequencyIsOther() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentStatement().setRentPaymentPattern(CitizenClaimRentPaymentPattern.INFORMAL);

        assertThat(underTest.of(claim).getRentStatement().getRentPaymentPattern()).isNull();

        claim.getRentDetails().setFrequency(RentPaymentFrequency.OTHER);
        assertThat(underTest.of(claim).getRentStatement().getRentPaymentPattern())
            .isEqualTo(CitizenClaimRentPaymentPattern.INFORMAL);
    }

    @Test
    void shouldKeepTheRentIntervalOnlyForFixedIntervalsOnOtherFrequencyRent() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentDetails().setFrequency(RentPaymentFrequency.OTHER);
        claim.getRentStatement().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        claim.getRentStatement().setRentIntervalCount(2);
        claim.getRentStatement().setRentIntervalUnit(CitizenClaimRentIntervalUnit.WEEKS);

        assertThat(underTest.of(claim).getRentStatement().getRentIntervalCount()).isEqualTo(2);
        assertThat(underTest.of(claim).getRentStatement().getRentIntervalUnit())
            .isEqualTo(CitizenClaimRentIntervalUnit.WEEKS);

        claim.getRentStatement().setRentPaymentPattern(CitizenClaimRentPaymentPattern.INFORMAL);
        assertThat(underTest.of(claim).getRentStatement().getRentIntervalCount()).isNull();
        assertThat(underTest.of(claim).getRentStatement().getRentIntervalUnit()).isNull();
    }

    @Test
    void shouldKeepTheRentDueWeekdayOnlyForACreatedStatementOfWeeklyRent() {
        CitizenPossessionClaim weekly = CitizenPossessionClaimFixtures.completeClaim();
        weekly.getRentDetails().setFrequency(RentPaymentFrequency.WEEKLY);
        weekly.getRentArrears().setProofType(RentArrearsProofType.TABLE);
        weekly.getRentStatement().setRentDueWeekday(CitizenClaimWeekday.TUESDAY);
        CitizenPossessionClaim upload = weekly.toBuilder().build();
        upload.setRentArrears(RentArrearsSection.builder().total(BigDecimal.TEN)
                                  .proofType(RentArrearsProofType.UPLOAD_STATEMENT).build());
        CitizenPossessionClaim monthly = weekly.toBuilder().build();
        monthly.setRentDetails(RentDetails.builder().currentRent(BigDecimal.TEN)
                                   .frequency(RentPaymentFrequency.MONTHLY).build());

        assertThat(underTest.of(weekly).getRentStatement().getRentDueWeekday())
            .isEqualTo(CitizenClaimWeekday.TUESDAY);
        assertThat(underTest.of(upload).getRentStatement().getRentDueWeekday()).isNull();
        assertThat(underTest.of(monthly).getRentStatement().getRentDueWeekday()).isNull();
    }

    @Test
    void shouldSignTheStatementOfTruthAsTheClaimant() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getStatementOfTruth().setCompletedBy(null);
        claim.getStatementOfTruth().setPositionParty(" ");
        claim.getStatementOfTruth().setFullNameLegalRep("Not asked");

        StatementOfTruthDetails statementOfTruth = underTest.of(claim).getStatementOfTruth();

        assertThat(statementOfTruth.getCompletedBy()).isEqualTo(StatementOfTruthCompletedBy.CLAIMANT);
        assertThat(statementOfTruth.getPositionParty()).isNull();
        assertThat(statementOfTruth.getFullNameLegalRep()).isNull();
        assertThat(statementOfTruth.getFullNameParty()).isEqualTo("Jane Landlord");
    }

    @Test
    void shouldRecordWhetherCircumstancesWereGivenFromTheTextAndTheAnsweredMarker() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimantCircumstances().setClaimantCircumstancesSelect(null);
        claim.getClaimantCircumstances().setClaimantCircumstancesDetails(" ");
        claim.setDefendantCircumstancesInfo(null);
        claim.setHasDefendantCircumstancesInfo(null);

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getClaimantCircumstances().getClaimantCircumstancesSelect())
            .isEqualTo(VerticalYesNo.NO);
        assertThat(applicable.getClaimantCircumstances().getClaimantCircumstancesDetails()).isNull();
        assertThat(applicable.getHasDefendantCircumstancesInfo()).isEqualTo(VerticalYesNo.NO);
    }

    @Test
    void shouldIgnoreNoticeDetailsUnlessNoticeWasServed() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setNoticeServed(YesOrNo.NO);
        claim.setNoticeNotServedReason("Not needed");

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getNoticeServed()).isEqualTo(YesOrNo.NO);
        assertThat(applicable.getNoticeNotServedReason()).isEqualTo("Not needed");
        assertThat(applicable.getNoticeServedDetails()).isNull();
        assertThat(applicable.getWalesNoticeDetails()).isNull();
    }

    @Test
    void shouldIgnoreTheDetailsOfNoticeMethodsThatWereNotChosen() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getNoticeServedDetails().setServiceMethods(Set.of(NoticeServiceMethod.FIRST_CLASS_POST));

        NoticeServedDetails notice = underTest.of(claim).getNoticeServedDetails();

        assertThat(notice.getPostedDate()).isNotNull();
        assertThat(notice.getEmailAddress()).isNull();
        assertThat(notice.getEmailSentDate()).isNull();
        assertThat(notice.getDocuments()).hasSize(1);
    }

    @Test
    void shouldKeepTheWalesNoticeStatementOnlyWhenNoNoticeWasServed() {
        CitizenPossessionClaim served = CitizenPossessionClaimFixtures.completeWalesClaim();
        served.getWalesNoticeDetails().setNoticeStatement("Not asked");
        CitizenPossessionClaim notServed = CitizenPossessionClaimFixtures.completeWalesClaim();
        notServed.getWalesNoticeDetails().setNoticeServed(YesOrNo.NO);
        notServed.getWalesNoticeDetails().setNoticeStatement("Not needed");

        CitizenPossessionClaim applicableServed = underTest.of(served);
        CitizenPossessionClaim applicableNotServed = underTest.of(notServed);

        assertThat(applicableServed.getWalesNoticeDetails().getNoticeStatement()).isNull();
        assertThat(applicableServed.getWalesNoticeDetails().getTypeOfNoticeServed()).isEqualTo("Form RHW20");
        assertThat(applicableServed.getNoticeServed()).isNull();
        assertThat(applicableNotServed.getWalesNoticeDetails().getNoticeStatement()).isEqualTo("Not needed");
        assertThat(applicableNotServed.getWalesNoticeDetails().getTypeOfNoticeServed()).isNull();
        assertThat(applicableNotServed.getNoticeServedDetails()).isNull();
    }

    @Test
    void shouldKeepOnlyTheFirstDefendantUnlessAdditionalDefendantsIsYes() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setAdditionalDefendants(VerticalYesNo.NO);

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getDefendants()).singleElement()
            .satisfies(defendant -> assertThat(defendant.getValue().getFirstName()).isEqualTo("Tom"));
    }

    @Test
    void shouldDropALeftoverPhoneNumberWhenTheClaimantSaidNoToCalls() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setContactByPhone(VerticalYesNo.NO);
        claim.getClaimant().setContactByText(VerticalYesNo.YES);
        claim.getClaimant().setTextMessageNumber(null);

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getClaimant().getPhoneNumber()).isNull();
        assertThat(applicable.getClaimant().effectiveTextNumber()).isNull();
    }

    @Test
    void shouldDropThePhoneNumberWhenNeitherCallsNorTextsUseIt() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setContactByPhone(VerticalYesNo.NO);
        claim.getClaimant().setContactByText(VerticalYesNo.YES);
        claim.getClaimant().setTextMessageNumber("07700900111");

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getClaimant().getPhoneNumber()).isNull();
        assertThat(applicable.getClaimant().getTextMessageNumber()).isEqualTo("07700900111");
    }

    @Test
    void shouldKeepTheRentDueDayOnlyForACreatedStatementOfMonthlyRent() {
        CitizenPossessionClaim table = CitizenPossessionClaimFixtures.completeClaim();
        table.getRentArrears().setProofType(RentArrearsProofType.TABLE);
        table.getRentStatement().setRentDueDay(15);
        CitizenPossessionClaim upload = table.toBuilder().build();
        upload.setRentArrears(RentArrearsSection.builder().total(BigDecimal.TEN)
                                  .proofType(RentArrearsProofType.UPLOAD_STATEMENT).build());
        CitizenPossessionClaim weekly = table.toBuilder().build();
        weekly.setRentDetails(RentDetails.builder().currentRent(BigDecimal.TEN)
                                  .frequency(RentPaymentFrequency.WEEKLY).build());

        assertThat(underTest.of(table).getRentStatement().getRentDueDay()).isEqualTo(15);
        assertThat(underTest.of(upload).getRentStatement().getRentDueDay()).isNull();
        assertThat(underTest.of(weekly).getRentStatement().getRentDueDay()).isNull();
    }

    @Test
    void shouldIgnoreTheArrearsAtTheNoticeDateWhenNoNoticeWasServed() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setNoticeServed(YesOrNo.NO);

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getRentArrears().getArrearsAtNoticeDate()).isNull();
        assertThat(applicable.getRentArrears().getTotal()).isNotNull();
    }


    private static CitizenPossessionClaim excludedClaim(IntroductoryDemotedOrOtherGrounds... grounds) {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getTenancyLicenceDetails()
            .setPrivateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.EXCLUDED_TENANCY);
        claim.setIntroductoryDemotedOrOtherGroundsForPossession(IntroductoryDemotedOtherGroundsForPossession.builder()
            .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES)
            .introductoryDemotedOrOtherGrounds(Set.of(grounds))
            .build());
        claim.setIntroductoryDemotedOtherGroundReason(new IntroductoryDemotedOtherGroundReason());
        return claim;
    }
}
