package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.CitizenClaimRentProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentArrears;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentIntervalUnit;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPaymentPattern;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPeriodEntry;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimTenancy;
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
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaimFixtures.regulatedReason;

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
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getTenancyLicenceDetails()
            .setPrivateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.EXCLUDED_TENANCY);
        claim.getGrounds().setHasExcludedGrounds(VerticalYesNo.YES);
        claim.getGrounds().setExcludedGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL));
        claim.getGrounds().setExcludedOtherGroundDetails("Left from Other");
        claim.getGrounds().setExcludedReason("Noise");

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getGrounds().getRentArrearsGrounds()).isNull();
        assertThat(applicable.getGrounds().getOtherGrounds()).isNull();
        assertThat(applicable.getGrounds().getGroundReasons()).isNull();
        assertThat(applicable.getGrounds().getExcludedOtherGroundDetails()).isNull();
        assertThat(applicable.getGrounds().getExcludedReason()).isEqualTo("Noise");
        assertThat(applicable.hasRentArrearsGround()).isFalse();
        assertThat(applicable.getRentArrears()).isNull();
    }

    @Test
    void shouldKeepTheArrearsForAnExcludedRentArrearsGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getTenancyLicenceDetails()
            .setPrivateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.EXCLUDED_TENANCY);
        claim.getGrounds().setHasExcludedGrounds(VerticalYesNo.YES);
        claim.getGrounds().setExcludedGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS));

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.hasRentArrearsGround()).isTrue();
        assertThat(applicable.getRentArrears()).isNotNull();
    }

    @Test
    void shouldDropTheArrearsAtTheNoticeDateWhenNoRentArrearsGroundIsClaimed() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getTenancyLicenceDetails()
            .setPrivateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.EXCLUDED_TENANCY);
        claim.getGrounds().setHasExcludedGrounds(VerticalYesNo.YES);
        claim.getGrounds().setExcludedGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL));

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getRentArrears()).isNull();
    }

    @Test
    void shouldDropTheExcludedGroundsForOtherTenancyTypes() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setHasExcludedGrounds(VerticalYesNo.YES);
        claim.getGrounds().setExcludedGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.OTHER));
        claim.getGrounds().setExcludedReason("Stale");

        CitizenClaimGrounds grounds = underTest.of(claim).getGrounds();

        assertThat(grounds.getHasExcludedGrounds()).isNull();
        assertThat(grounds.getExcludedGrounds()).isNull();
        assertThat(grounds.getExcludedReason()).isNull();
        assertThat(grounds.getRentArrearsGrounds()).isNotEmpty();
    }

    @Test
    void shouldKeepOnlyTheWalesGroundsForAPropertyInWales() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getGrounds().setRentArrearsGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_8));
        claim.getGrounds().setHasOtherGrounds(VerticalYesNo.YES);
        claim.getGrounds().setOtherGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_1A,
                                                  PrivateLandlordAssuredGround.OTHER));

        CitizenClaimGrounds grounds = underTest.of(claim).getGrounds();

        assertThat(grounds.getRentArrearsGrounds()).isNull();
        assertThat(grounds.getHasOtherGrounds()).isNull();
        assertThat(grounds.getOtherGrounds()).containsExactly(PrivateLandlordAssuredGround.OTHER);
        assertThat(grounds.getWalesDiscretionaryGrounds()).hasSize(2);
        assertThat(grounds.getWalesGroundReasons()).hasSize(3);
        assertThat(underTest.of(claim).hasRentArrearsGround()).isTrue();
    }

    @Test
    void shouldKeepOnlyTheOfferedGroundsOfAnOtherTenancyAndTheReasonsOfThoseAskedOne() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeOtherTenancyClaim();
        claim.getGrounds().setHasRentArrearsGrounds(VerticalYesNo.YES);
        claim.getGrounds().setRentArrearsGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_8));
        claim.getGrounds().setOtherGrounds(Set.of(PrivateLandlordAssuredGround.OTHER));
        claim.getGrounds().setOtherGroundsDetails("Not asked");
        claim.getGrounds().setWalesDiscretionaryGrounds(Set.of(DiscretionaryGroundWales.RENT_ARREARS_S157));
        claim.getGrounds().setHasExcludedGrounds(VerticalYesNo.YES);
        claim.getGrounds().setOtherTenancyGroundReasons(List.of(
            CitizenPossessionClaimFixtures.otherTenancyReason(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL, "Noise"),
            CitizenPossessionClaimFixtures.otherTenancyReason(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS, "x"),
            CitizenPossessionClaimFixtures.otherTenancyReason(IntroductoryDemotedOrOtherGrounds.OTHER, "Unticked")));

        CitizenPossessionClaim applicable = underTest.of(claim);
        CitizenClaimGrounds grounds = applicable.getGrounds();

        assertThat(grounds.getOtherTenancyGrounds()).containsExactlyInAnyOrder(
            IntroductoryDemotedOrOtherGrounds.RENT_ARREARS, IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL,
            IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS);
        assertThat(grounds.getOtherTenancyGroundReasons()).extracting(item -> item.getValue().getGround())
            .containsExactly(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL);
        assertThat(grounds.getHasRentArrearsGrounds()).isNull();
        assertThat(grounds.getRentArrearsGrounds()).isNull();
        assertThat(grounds.getOtherGrounds()).isNull();
        assertThat(grounds.getOtherGroundsDetails()).isNull();
        assertThat(grounds.getWalesDiscretionaryGrounds()).isNull();
        assertThat(grounds.getHasExcludedGrounds()).isNull();
        assertThat(applicable.hasRentArrearsGround()).isTrue();
        assertThat(applicable.getRentArrears()).isNotNull();
    }

    @Test
    void shouldDropTheRentArrearsOfAnOtherTenancyWithoutTheRentArrearsGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesOtherContractClaim();
        claim.getGrounds().setOtherTenancyGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL));

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.hasRentArrearsGround()).isFalse();
        assertThat(applicable.getRentArrears()).isNull();
        assertThat(applicable.getGrounds().getWalesGroundReasons()).isNull();
    }

    @Test
    void shouldDropTheOtherTenancyGroundsOfAnyOtherTenancy() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setOtherTenancyGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL));
        claim.getGrounds().setOtherTenancyGroundReasons(List.of(
            CitizenPossessionClaimFixtures.otherTenancyReason(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL, "Noise")));

        CitizenClaimGrounds grounds = underTest.of(claim).getGrounds();

        assertThat(grounds.getOtherTenancyGrounds()).isNull();
        assertThat(grounds.getOtherTenancyGroundReasons()).isNull();
        assertThat(grounds.getRentArrearsGrounds()).isNotEmpty();
    }

    @Test
    void shouldDropTheEstateManagementGroundsAndTheirReasonsWithoutSection160() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getGrounds().setWalesDiscretionaryGrounds(Set.of(DiscretionaryGroundWales.RENT_ARREARS_S157));

        CitizenClaimGrounds grounds = underTest.of(claim).getGrounds();

        assertThat(grounds.getWalesEstateManagementGrounds()).isNull();
        assertThat(grounds.getWalesGroundReasons()).extracting(item -> item.getValue().getGround())
            .containsExactly("LANDLORD_BREAK_CLAUSE_S199");
    }

    @Test
    void shouldKeepOnlyTheSecureContractMandatoryGroundsOnASecureContract() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getOccupationLicenceDetailsWales()
            .setOccupationLicenceTypeWales(OccupationLicenceTypeWales.SECURE_CONTRACT);
        claim.getGrounds().setWalesMandatoryGrounds(Set.of(MandatoryGroundWales.values()));

        CitizenClaimGrounds grounds = underTest.of(claim).getGrounds();

        assertThat(grounds.getWalesMandatoryGrounds()).containsExactlyInAnyOrder(
            MandatoryGroundWales.FAILURE_TO_GIVE_UP_POSSESSION_S170, MandatoryGroundWales.LANDLORD_NOTICE_FT_END_S186,
            MandatoryGroundWales.FAIL_TO_GIVE_UP_BREAK_NOTICE_S191, MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199);
        assertThat(grounds.getWalesEstateManagementGrounds()).hasSize(2);
    }

    @Test
    void shouldDropTheWalesGroundsAndDocumentsForAPropertyInEngland() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setWalesDiscretionaryGrounds(Set.of(DiscretionaryGroundWales.RENT_ARREARS_S157));
        claim.getGrounds().setWalesMandatoryGrounds(Set.of(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199));
        claim.setTenancy(new CitizenClaimTenancy());
        claim.getTenancy().setHasEnergyPerformanceCertificate(VerticalYesNo.NO);
        claim.getTenancy().setNoEnergyPerformanceCertificateReason("Not asked");

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getGrounds().getWalesDiscretionaryGrounds()).isNull();
        assertThat(applicable.getGrounds().getWalesMandatoryGrounds()).isNull();
        assertThat(applicable.getTenancy().getHasEnergyPerformanceCertificate()).isNull();
        assertThat(applicable.getTenancy().getNoEnergyPerformanceCertificateReason()).isNull();
    }

    @Test
    void shouldKeepEverythingInTheSelfConsistentRegulatedFixture() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeRegulatedClaim();

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getGrounds()).isEqualTo(claim.getGrounds());
        assertThat(applicable.getRentArrears()).isEqualTo(claim.getRentArrears());
        assertThat(applicable.hasRentArrearsGround()).isTrue();
    }

    @Test
    void shouldKeepOnlyTheRegulatedGroundsForARegulatedTenancy() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeRegulatedClaim();
        claim.getGrounds().setRentArrearsGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_8));
        claim.getGrounds().setHasOtherGrounds(VerticalYesNo.YES);
        claim.getGrounds().setOtherGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_6,
                                                  PrivateLandlordAssuredGround.OTHER));
        claim.getGrounds().setGroundReasons(List.of(reason(PrivateLandlordAssuredGround.GROUND_6, "Stale")));
        claim.getGrounds().setRegulatedGroundReasons(List.of(
            regulatedReason(PrivateLandlordRegulatedGround.REGULATED_GROUND_13, "Kept"),
            regulatedReason(PrivateLandlordRegulatedGround.REGULATED_GROUND_9, "Stale")));

        CitizenClaimGrounds grounds = underTest.of(claim).getGrounds();

        assertThat(grounds.getRentArrearsGrounds()).isNull();
        assertThat(grounds.getHasOtherGrounds()).isNull();
        assertThat(grounds.getGroundReasons()).isNull();
        assertThat(grounds.getOtherGrounds()).containsExactly(PrivateLandlordAssuredGround.OTHER);
        assertThat(grounds.getRegulatedGrounds()).containsExactly(PrivateLandlordRegulatedGround.REGULATED_GROUND_13,
                                                                  PrivateLandlordRegulatedGround.REGULATED_GROUND_1);
        assertThat(grounds.getRegulatedGroundReasons()).extracting(item -> item.getValue().getGround())
            .containsExactly(PrivateLandlordRegulatedGround.REGULATED_GROUND_13);
    }

    @Test
    void shouldDropTheOwedRentAnswerAndTheArrearsWithoutRegulatedGroundOne() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeRegulatedClaim();
        claim.getGrounds().setRegulatedGrounds(Set.of(PrivateLandlordRegulatedGround.REGULATED_GROUND_13));

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getGrounds().getHasRentArrearsGrounds()).isNull();
        assertThat(applicable.hasRentArrearsGround()).isFalse();
        assertThat(applicable.getRentArrears()).isNull();
    }

    @Test
    void shouldDropTheArrearsWhenRegulatedGroundOneIsNotForRentOwed() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeRegulatedClaim();
        claim.getGrounds().setHasRentArrearsGrounds(VerticalYesNo.NO);

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getGrounds().getHasRentArrearsGrounds()).isEqualTo(VerticalYesNo.NO);
        assertThat(applicable.getRentArrears()).isNull();
    }

    @Test
    void shouldDropTheRegulatedGroundsForOtherTenancyTypes() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setRegulatedGrounds(Set.of(PrivateLandlordRegulatedGround.REGULATED_GROUND_13));
        claim.getGrounds().setRegulatedGroundReasons(List.of(
            regulatedReason(PrivateLandlordRegulatedGround.REGULATED_GROUND_13, "Stale")));

        CitizenClaimGrounds grounds = underTest.of(claim).getGrounds();

        assertThat(grounds.getRegulatedGrounds()).isNull();
        assertThat(grounds.getRegulatedGroundReasons()).isNull();
        assertThat(grounds.getRentArrearsGrounds()).isNotEmpty();
    }

    @Test
    void shouldKeepAReasonOrADocumentForEachRequiredDocumentAnswer() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getTenancy().setNoEnergyPerformanceCertificateReason("Left from Yes");
        claim.getTenancy().setGasSafetyReportDocuments(claim.getTenancy().getEnergyPerformanceDocuments());

        CitizenClaimTenancy tenancy = underTest.of(claim).getTenancy();

        assertThat(tenancy.getNoEnergyPerformanceCertificateReason()).isNull();
        assertThat(tenancy.getEnergyPerformanceDocuments()).hasSize(1);
        assertThat(tenancy.getGasSafetyReportDocuments()).isNull();
        assertThat(tenancy.getNoGasSafetyReportReason()).isEqualTo("The property has no gas supply");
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
        claim.getGrounds().setHasOtherGrounds(VerticalYesNo.NO);

        CitizenPossessionClaim applicable = underTest.of(claim);
        applicable.getTenancyLicenceDetails().getTenancyLicenceDocuments().getFirst().getValue()
            .setFilename("renamed.pdf");

        assertThat(claim.getGrounds().getOtherGrounds()).isNotEmpty();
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
    void shouldIgnoreRentArrearsGroundsWhenTheCitizenSaidNoToThem() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setHasRentArrearsGrounds(VerticalYesNo.NO);

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getGrounds().getRentArrearsGrounds()).isNull();
        assertThat(applicable.getRentArrears()).isNull();
    }

    @Test
    void shouldIgnoreOtherGroundsAndTheirReasonsWhenTheCitizenSaidNoToThem() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setHasOtherGrounds(VerticalYesNo.NO);

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getGrounds().getOtherGrounds()).isNull();
        assertThat(applicable.getGrounds().getGroundReasons()).isEmpty();
        assertThat(applicable.getGrounds().getRentArrearsGrounds())
            .containsExactlyInAnyOrder(PrivateLandlordAssuredGround.GROUND_8, PrivateLandlordAssuredGround.GROUND_10);
    }

    @Test
    void shouldKeepOnlyTheRentEvidenceTheProofTypeNames() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        CitizenClaimRentArrears rentArrears = claim.getRentArrears();
        rentArrears.setRentStatementDocuments(claim.getTenancyLicenceDetails().getTenancyLicenceDocuments());
        rentArrears.setRentHistoryTable(List.of(ListValue.<CitizenClaimRentPeriodEntry>builder()
                                                    .value(CitizenClaimRentPeriodEntry.builder().build())
                                                    .build()));

        rentArrears.setProofType(CitizenClaimRentProofType.TABLE);
        CitizenClaimRentArrears table = underTest.of(claim).getRentArrears();
        assertThat(table.getRentHistoryTable()).hasSize(1);
        assertThat(table.getRentStatementDocuments()).isNull();

        rentArrears.setProofType(CitizenClaimRentProofType.UPLOAD_STATEMENT);
        CitizenClaimRentArrears upload = underTest.of(claim).getRentArrears();
        assertThat(upload.getRentStatementDocuments()).hasSize(1);
        assertThat(upload.getRentHistoryTable()).isNull();
    }

    @Test
    void shouldIgnoreOtherFrequencyDetailsUnlessTheFrequencyIsOther() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setOtherFrequencyDetails("Every 3 weeks");

        assertThat(underTest.of(claim).getRentArrears().getOtherFrequencyDetails())
            .isNull();

        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.OTHER);
        assertThat(underTest.of(claim).getRentArrears().getOtherFrequencyDetails())
            .isEqualTo("Every 3 weeks");
    }

    @Test
    void shouldIgnoreTheRentPaymentPatternUnlessTheFrequencyIsOther() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.INFORMAL);

        assertThat(underTest.of(claim).getRentArrears().getRentPaymentPattern()).isNull();

        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.OTHER);
        assertThat(underTest.of(claim).getRentArrears().getRentPaymentPattern())
            .isEqualTo(CitizenClaimRentPaymentPattern.INFORMAL);
    }

    @Test
    void shouldKeepTheRentIntervalOnlyForFixedIntervalsOnOtherFrequencyRent() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.OTHER);
        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        claim.getRentArrears().setRentIntervalCount(2);
        claim.getRentArrears().setRentIntervalUnit(CitizenClaimRentIntervalUnit.WEEKS);

        assertThat(underTest.of(claim).getRentArrears().getRentIntervalCount()).isEqualTo(2);
        assertThat(underTest.of(claim).getRentArrears().getRentIntervalUnit())
            .isEqualTo(CitizenClaimRentIntervalUnit.WEEKS);

        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.INFORMAL);
        assertThat(underTest.of(claim).getRentArrears().getRentIntervalCount()).isNull();
        assertThat(underTest.of(claim).getRentArrears().getRentIntervalUnit()).isNull();
    }

    @Test
    void shouldKeepTheRentDueWeekdayOnlyForACreatedStatementOfWeeklyRent() {
        CitizenPossessionClaim weekly = CitizenPossessionClaimFixtures.completeClaim();
        weekly.getRentArrears().setRentFrequency(RentPaymentFrequency.WEEKLY);
        weekly.getRentArrears().setProofType(CitizenClaimRentProofType.TABLE);
        weekly.getRentArrears().setRentDueWeekday(CitizenClaimWeekday.TUESDAY);
        CitizenPossessionClaim upload = weekly.toBuilder().build();
        upload.setRentArrears(weekly.getRentArrears().toBuilder()
                                  .proofType(CitizenClaimRentProofType.UPLOAD_STATEMENT).build());
        CitizenPossessionClaim monthly = weekly.toBuilder().build();
        monthly.setRentArrears(weekly.getRentArrears().toBuilder()
                                   .rentFrequency(RentPaymentFrequency.MONTHLY).build());

        assertThat(underTest.of(weekly).getRentArrears().getRentDueWeekday())
            .isEqualTo(CitizenClaimWeekday.TUESDAY);
        assertThat(underTest.of(upload).getRentArrears().getRentDueWeekday()).isNull();
        assertThat(underTest.of(monthly).getRentArrears().getRentDueWeekday()).isNull();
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
        claim.setDefendantCircumstances(null);

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getClaimantCircumstances().getClaimantCircumstancesSelect())
            .isEqualTo(VerticalYesNo.NO);
        assertThat(applicable.getClaimantCircumstances().getClaimantCircumstancesDetails()).isNull();
        assertThat(applicable.getDefendantCircumstances().getHasDefendantCircumstancesInfo())
            .isEqualTo(VerticalYesNo.NO);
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
    void shouldKeepReasonsOnlyForGroundsThatAreAskedForOne() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        List<ListValue<CitizenClaimGroundReason>> reasons = new ArrayList<>(claim.getGrounds().getGroundReasons());
        reasons.add(reason(PrivateLandlordAssuredGround.GROUND_8, "x".repeat(600)));
        reasons.add(reason(PrivateLandlordAssuredGround.OTHER, "not asked"));
        reasons.add(null);
        claim.getGrounds().setGroundReasons(reasons);
        claim.getGrounds().setOtherGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_1A,
                                                  PrivateLandlordAssuredGround.GROUND_14,
                                                  PrivateLandlordAssuredGround.OTHER));

        assertThat(underTest.of(claim).getGrounds().getGroundReasons())
            .extracting(item -> item.getValue().getGround())
            .containsExactly(PrivateLandlordAssuredGround.GROUND_1A, PrivateLandlordAssuredGround.GROUND_14);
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

    private static ListValue<CitizenClaimGroundReason> reason(PrivateLandlordAssuredGround ground, String reason) {
        return ListValue.<CitizenClaimGroundReason>builder()
            .value(CitizenClaimGroundReason.builder().ground(ground).reason(reason).build())
            .build();
    }

    @Test
    void shouldKeepTheRentDueDayOnlyForACreatedStatementOfMonthlyRent() {
        CitizenPossessionClaim table = CitizenPossessionClaimFixtures.completeClaim();
        table.getRentArrears().setProofType(CitizenClaimRentProofType.TABLE);
        table.getRentArrears().setRentDueDay(15);
        CitizenPossessionClaim upload = table.toBuilder().build();
        upload.setRentArrears(table.getRentArrears().toBuilder()
                                  .proofType(CitizenClaimRentProofType.UPLOAD_STATEMENT).build());
        CitizenPossessionClaim weekly = table.toBuilder().build();
        weekly.setRentArrears(table.getRentArrears().toBuilder().rentFrequency(RentPaymentFrequency.WEEKLY).build());

        assertThat(underTest.of(table).getRentArrears().getRentDueDay()).isEqualTo(15);
        assertThat(underTest.of(upload).getRentArrears().getRentDueDay()).isNull();
        assertThat(underTest.of(weekly).getRentArrears().getRentDueDay()).isNull();
    }

    @Test
    void shouldIgnoreTheArrearsAtTheNoticeDateWhenNoNoticeWasServed() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setNoticeServed(YesOrNo.NO);

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable.getRentArrears().getArrearsAtNoticeDate()).isNull();
        assertThat(applicable.getRentArrears().getCurrentArrears()).isNotNull();
    }

}
