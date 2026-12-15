package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import com.fasterxml.jackson.databind.ObjectMapper;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public final class CitizenPossessionClaimFixtures {

    public static final String COMPLETE_CLAIM_JSON = "/citizenclaim/complete-citizen-possession-claim.json";

    private CitizenPossessionClaimFixtures() {
    }

    public static ObjectMapper draftObjectMapper() {
        return new JacksonConfiguration().draftCaseDataObjectMapper();
    }

    public static CitizenPossessionClaim completeClaim() {
        try (InputStream json = CitizenPossessionClaimFixtures.class.getResourceAsStream(COMPLETE_CLAIM_JSON)) {
            return draftObjectMapper().readValue(json, PCSCase.class).getCitizenPossessionClaim();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * The complete claim for a property in Wales: the occupation contract, the Wales grounds (section 157 rent
     * arrears, section 160 with two estate management grounds, section 199 and Others) and the required documents.
     */
    public static CitizenPossessionClaim completeWalesClaim() {
        CitizenPossessionClaim claim = completeClaim();
        claim.getEligibility().setLegislativeCountry(LegislativeCountry.WALES);

        TenancyLicenceDetails englandTenancy = claim.getTenancyLicenceDetails();
        claim.setTenancyLicenceDetails(null);
        claim.setOccupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
            .occupationLicenceTypeWales(OccupationLicenceTypeWales.STANDARD_CONTRACT)
            .licenceStartDate(englandTenancy.getTenancyLicenceDate())
            .hasCopyOfLicence(englandTenancy.getHasCopyOfTenancyLicence())
            .licenceDocuments(englandTenancy.getTenancyLicenceDocuments())
            .build());

        CitizenClaimTenancy tenancy = new CitizenClaimTenancy();
        claim.setTenancy(tenancy);
        tenancy.setHasEnergyPerformanceCertificate(VerticalYesNo.YES);
        tenancy.setEnergyPerformanceDocuments(List.of(document("epc.pdf")));
        tenancy.setHasGasSafetyReport(VerticalYesNo.NO);
        tenancy.setNoGasSafetyReportReason("The property has no gas supply");
        tenancy.setHasElectricalInstallationConditionReport(VerticalYesNo.YES);
        tenancy.setElectricalInstallationDocuments(List.of(document("eicr.pdf")));
        tenancy.setEnergyPerformanceServed(VerticalYesNo.YES);
        tenancy.setEnergyPerformanceService(postedOn(LocalDate.of(2025, 1, 10)));
        tenancy.setGasSafetyReportServed(VerticalYesNo.NO);
        tenancy.setNoGasSafetyReportServedReason("The property has no gas supply");
        tenancy.setElectricalInstallationServed(VerticalYesNo.YES);
        tenancy.setElectricalInstallationService(postedOn(LocalDate.of(2025, 1, 10)));
        tenancy.setWrittenTermsServed(VerticalYesNo.YES);
        tenancy.setWrittenTermsService(postedOn(LocalDate.of(2025, 1, 2)));
        tenancy.setWrittenTermsAvailable(VerticalYesNo.YES);
        tenancy.setWrittenTermsDocuments(List.of(document("written-terms.pdf")));
        tenancy.setRentSmartWalesLicensed(VerticalYesNo.YES);
        tenancy.setLandlordRegistrationNumber("RN0001");
        tenancy.setDepositReceived(VerticalYesNo.YES);
        tenancy.setDepositProtected(VerticalYesNo.YES);
        tenancy.setDepositSchemeNumber("DPS-0001");
        tenancy.setHouseInMultipleOccupation(VerticalYesNo.NO);
        claim.setNoticeServed(null);
        claim.getNoticeServedDetails().setNoticeType(null);
        claim.setWalesNoticeDetails(WalesNoticeDetails.builder()
            .noticeServed(YesOrNo.YES)
            .typeOfNoticeServed("Form RHW20")
            .build());

        claim.setGrounds(CitizenClaimGrounds.builder()
            .hasRentArrearsGrounds(VerticalYesNo.YES)
            .walesDiscretionaryGrounds(Set.of(DiscretionaryGroundWales.RENT_ARREARS_S157,
                                              DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160))
            .walesMandatoryGrounds(Set.of(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199))
            .walesEstateManagementGrounds(Set.of(EstateManagementGroundsWales.BUILDING_WORKS,
                                                 EstateManagementGroundsWales.RESERVE_SUCCESSORS))
            .otherGrounds(Set.of(PrivateLandlordAssuredGround.OTHER))
            .otherGroundsDetails("Another reason")
            .walesGroundReasons(List.of(
                walesReason(EstateManagementGroundsWales.BUILDING_WORKS, "Building works planned"),
                walesReason(EstateManagementGroundsWales.RESERVE_SUCCESSORS, "A reserve successor"),
                walesReason(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199, "Break clause used")))
            .build());
        return claim;
    }

    /**
     * Served by first class post on the given date.
     */
    public static CitizenClaimServiceDetails postedOn(LocalDate date) {
        return CitizenClaimServiceDetails.builder()
            .methods(Set.of(CitizenClaimNoticeMethod.FIRST_CLASS_POST))
            .postedDate(date)
            .build();
    }

    /**
     * The complete claim on a regulated tenancy in England: Ground 1 with rent owed, Ground 13 and Others, with a
     * reason for each listed ground.
     */
    public static CitizenPossessionClaim completeRegulatedClaim() {
        CitizenPossessionClaim claim = completeClaim();
        claim.getTenancyLicenceDetails()
            .setPrivateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.REGULATED_TENANCY);
        claim.getTenancyLicenceDetails().setDetailsOfOtherTypeOfTenancyLicence(null);
        claim.setGrounds(CitizenClaimGrounds.builder()
            .regulatedGrounds(Set.of(PrivateLandlordRegulatedGround.REGULATED_GROUND_1,
                                     PrivateLandlordRegulatedGround.REGULATED_GROUND_13))
            .hasRentArrearsGrounds(VerticalYesNo.YES)
            .otherGrounds(Set.of(PrivateLandlordAssuredGround.OTHER))
            .otherGroundsDetails("Another reason")
            .regulatedGroundReasons(List.of(
                regulatedReason(PrivateLandlordRegulatedGround.REGULATED_GROUND_1, "Rent unpaid since March"),
                regulatedReason(PrivateLandlordRegulatedGround.REGULATED_GROUND_13, "Let as a holiday home")))
            .build());
        return claim;
    }

    /**
     * The complete claim on an "Other" tenancy in England: rent arrears, antisocial behaviour and absolute
     * grounds, with a reason for each but rent arrears.
     */
    public static CitizenPossessionClaim completeOtherTenancyClaim() {
        CitizenPossessionClaim claim = completeClaim();
        claim.getTenancyLicenceDetails()
            .setPrivateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.OTHER);
        claim.getTenancyLicenceDetails().setDetailsOfOtherTypeOfTenancyLicence("Company let");
        claim.setGrounds(otherTenancyGrounds());
        return claim;
    }

    /**
     * The complete claim for a property in Wales on an "Other" occupation contract, with the same grounds as
     * {@link #completeOtherTenancyClaim()}.
     */
    public static CitizenPossessionClaim completeWalesOtherContractClaim() {
        CitizenPossessionClaim claim = completeWalesClaim();
        claim.getOccupationLicenceDetailsWales().setOccupationLicenceTypeWales(OccupationLicenceTypeWales.OTHER);
        claim.getOccupationLicenceDetailsWales().setOtherLicenceTypeDetails("Licence to occupy");
        claim.setGrounds(otherTenancyGrounds());
        return claim;
    }

    /**
     * The complete claim for a property in Wales on a secure contract, with every ground a secure contract offers:
     * the four section 157 and 160 grounds, all nine estate management grounds and the four mandatory grounds, with a
     * reason for each ground asked for one.
     */
    public static CitizenPossessionClaim completeWalesSecureContractClaim() {
        CitizenPossessionClaim claim = completeWalesClaim();
        claim.getOccupationLicenceDetailsWales()
            .setOccupationLicenceTypeWales(OccupationLicenceTypeWales.SECURE_CONTRACT);
        final Set<MandatoryGroundWales> mandatory = Set.of(MandatoryGroundWales.FAILURE_TO_GIVE_UP_POSSESSION_S170,
                                                           MandatoryGroundWales.LANDLORD_NOTICE_FT_END_S186,
                                                           MandatoryGroundWales.FAIL_TO_GIVE_UP_BREAK_NOTICE_S191,
                                                           MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199);
        List<ListValue<CitizenClaimWalesGroundReason>> reasons = new ArrayList<>();
        reasons.add(walesReason(DiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157, "Noise every night"));
        reasons.add(walesReason(DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157, "Kept a dog"));
        Arrays.stream(EstateManagementGroundsWales.values())
            .forEach(ground -> reasons.add(walesReason(ground, "Reason for " + ground.name())));
        mandatory.forEach(ground -> reasons.add(walesReason(ground, "Reason for " + ground.name())));
        claim.setGrounds(CitizenClaimGrounds.builder()
            .hasRentArrearsGrounds(VerticalYesNo.YES)
            .walesDiscretionaryGrounds(EnumSet.allOf(DiscretionaryGroundWales.class))
            .walesEstateManagementGrounds(EnumSet.allOf(EstateManagementGroundsWales.class))
            .walesMandatoryGrounds(mandatory)
            .walesGroundReasons(reasons)
            .build());
        return claim;
    }

    private static CitizenClaimGrounds otherTenancyGrounds() {
        return CitizenClaimGrounds.builder()
            .otherTenancyGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS,
                                        IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL,
                                        IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS))
            .otherTenancyGroundReasons(List.of(
                otherTenancyReason(IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS, "Serious offence"),
                otherTenancyReason(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL, "Noise every night")))
            .build();
    }

    public static ListValue<CitizenClaimOtherTenancyGroundReason> otherTenancyReason(
        IntroductoryDemotedOrOtherGrounds ground, String reason) {
        return ListValue.<CitizenClaimOtherTenancyGroundReason>builder()
            .value(CitizenClaimOtherTenancyGroundReason.builder().ground(ground).reason(reason).build())
            .build();
    }

    public static ListValue<CitizenClaimRegulatedGroundReason> regulatedReason(PrivateLandlordRegulatedGround ground,
                                                                               String reason) {
        return ListValue.<CitizenClaimRegulatedGroundReason>builder()
            .value(CitizenClaimRegulatedGroundReason.builder().ground(ground).reason(reason).build())
            .build();
    }

    private static ListValue<Document> document(String filename) {
        return ListValue.<Document>builder()
            .value(Document.builder()
                       .url("http://dm-store/documents/" + filename)
                       .binaryUrl("http://dm-store/documents/" + filename + "/binary")
                       .filename(filename)
                       .build())
            .build();
    }

    private static ListValue<CitizenClaimWalesGroundReason> walesReason(Enum<?> ground, String reason) {
        return ListValue.<CitizenClaimWalesGroundReason>builder()
            .value(CitizenClaimWalesGroundReason.builder().ground(ground.name()).reason(reason).build())
            .build();
    }

}
