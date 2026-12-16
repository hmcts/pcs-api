package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractGroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsReasonsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractMandatoryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WelshCompliance;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DocumentServiceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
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
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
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

        WelshCompliance tenancy = new WelshCompliance();
        claim.setWelshCompliance(tenancy);
        claim.setRequiredDocumentsWales(new WalesDocuments());
        claim.getRequiredDocumentsWales().setHasEnergyPerformanceCertificate(VerticalYesNo.YES);
        claim.getRequiredDocumentsWales().setEnergyPerformance(List.of(document("epc.pdf")));
        claim.getRequiredDocumentsWales().setHasGasSafetyReport(VerticalYesNo.NO);
        claim.getRequiredDocumentsWales().setNoGasReportReason("The property has no gas supply");
        claim.getRequiredDocumentsWales().setHasElectricalInstallationConditionReport(VerticalYesNo.YES);
        claim.getRequiredDocumentsWales().setElectricalInstallation(List.of(document("eicr.pdf")));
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

        withoutGrounds(claim);
        claim.setGroundsForPossessionWales(GroundsForPossessionWales.builder()
            .privateLandlordDiscretionaryGrounds(EnumSet.of(
                PrivateLandlordDiscretionaryGroundWales.RENT_ARREARS_S157,
                PrivateLandlordDiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160,
                PrivateLandlordDiscretionaryGroundWales.OTHERS))
            .privateLandlordOtherGroundsDetails("Another reason")
            .mandatoryGrounds(EnumSet.of(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199))
            .estateManagementGrounds(EnumSet.of(EstateManagementGroundsWales.BUILDING_WORKS,
                                                EstateManagementGroundsWales.RESERVE_SUCCESSORS))
            .build());
        claim.setGroundsReasonsWales(GroundsReasonsWales.builder()
            .buildingWorksReason("Building works planned")
            .reserveSuccessorsReason("A reserve successor")
            .landlordBreakClauseS199Reason("Break clause used")
            .build());
        return claim;
    }

    /**
     * Served by first class post on the given date.
     */
    public static DocumentServiceDetails postedOn(LocalDate date) {
        return DocumentServiceDetails.builder()
            .methods(Set.of(NoticeServiceMethod.FIRST_CLASS_POST))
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
        withoutGrounds(claim);
        claim.setGroundsForPossession(PrivateLandlordGroundsForPossession.builder()
            .regulatedDiscretionaryGrounds(EnumSet.of(PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_1,
                                                      PrivateLandlordRegulatedDiscretionaryGround.OTHERS))
            .regulatedMandatoryGrounds(EnumSet.of(PrivateLandlordRegulatedMandatoryGround.REGULATED_GROUND_13))
            .regulatedOtherGroundDescription("Another reason")
            .regulatedOwedRent(VerticalYesNo.YES)
            .build());
        PrivateLandlordRegulatedGroundReasons reasons = new PrivateLandlordRegulatedGroundReasons();
        reasons.setReasonFor(PrivateLandlordRegulatedGround.REGULATED_GROUND_1, "Rent unpaid since March");
        reasons.setReasonFor(PrivateLandlordRegulatedGround.REGULATED_GROUND_13, "Let as a holiday home");
        claim.setRegulatedGroundReasons(reasons);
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
        withOtherTenancyGrounds(claim);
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
        withOtherTenancyGrounds(claim);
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
        withoutGrounds(claim);
        claim.setSecureContractGroundsForPossessionWales(SecureContractGroundsForPossessionWales.builder()
            .privateLandlordDiscretionaryGrounds(EnumSet.of(
                PrivateLandlordDiscretionaryGroundWales.RENT_ARREARS_S157,
                PrivateLandlordDiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157,
                PrivateLandlordDiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157,
                PrivateLandlordDiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160))
            .estateManagementGrounds(EnumSet.allOf(EstateManagementGroundsWales.class))
            .mandatoryGrounds(EnumSet.allOf(SecureContractMandatoryGroundsWales.class))
            .build());
        GroundsReasonsWales reasons = new GroundsReasonsWales();
        reasons.setSecureAntisocialBehaviourSection157Reason("Noise every night");
        reasons.setSecureOtherBreachOfContractReason("Kept a dog");
        reasons.setSecureBuildingWorksReason("Reason for BUILDING_WORKS");
        reasons.setSecureRedevelopmentSchemesReason("Reason for REDEVELOPMENT_SCHEMES");
        reasons.setSecureCharitiesReason("Reason for CHARITIES");
        reasons.setSecureDisabledSuitableDwellingReason("Reason for DISABLED_SUITABLE_DWELLING");
        reasons.setSecureHousingAssociationsAndTrustsReason("Reason for HOUSING_ASSOCIATIONS_AND_TRUSTS");
        reasons.setSecureSpecialNeedsDwellingsReason("Reason for SPECIAL_NEEDS_DWELLINGS");
        reasons.setSecureReserveSuccessorsReason("Reason for RESERVE_SUCCESSORS");
        reasons.setSecureJointContractHoldersReason("Reason for JOINT_CONTRACT_HOLDERS");
        reasons.setSecureOtherEstateManagementReasonsReason("Reason for OTHER_ESTATE_MANAGEMENT_REASONS");
        reasons.setSecureFailureToGiveUpPossessionSection170Reason("Reason for FAILURE_TO_GIVE_UP_POSSESSION_S170");
        reasons.setSecureLandlordNoticeSection186Reason("Reason for LANDLORD_NOTICE_S186");
        reasons.setSecureFailureToGiveUpPossessionSection191Reason("Reason for FAILURE_TO_GIVE_UP_POSSESSION_S191");
        reasons.setSecureLandlordNoticeSection199Reason("Reason for LANDLORD_NOTICE_S199");
        claim.setGroundsReasonsWales(reasons);
        return claim;
    }

    /**
     * Clears every grounds answer, so a fixture can set the grounds its tenancy or contract asks.
     */
    public static void withoutGrounds(CitizenPossessionClaim claim) {
        claim.setClaimDueToRentArrears(null);
        claim.setAssuredRentArrearsPossessionGrounds(null);
        claim.setHasOtherAdditionalGrounds(null);
        claim.setGroundsForPossession(null);
        claim.setAssuredGroundReasons(null);
        claim.setRegulatedGroundReasons(null);
        claim.setIntroductoryDemotedOrOtherGroundsForPossession(null);
        claim.setIntroductoryDemotedOtherGroundReason(null);
        claim.setGroundsForPossessionWales(null);
        claim.setSecureContractGroundsForPossessionWales(null);
        claim.setGroundsReasonsWales(null);
    }

    private static void withOtherTenancyGrounds(CitizenPossessionClaim claim) {
        withoutGrounds(claim);
        claim.setIntroductoryDemotedOrOtherGroundsForPossession(IntroductoryDemotedOtherGroundsForPossession.builder()
            .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES)
            .introductoryDemotedOrOtherGrounds(EnumSet.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS,
                                                          IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL,
                                                          IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS))
            .build());
        IntroductoryDemotedOtherGroundReason reasons = new IntroductoryDemotedOtherGroundReason();
        reasons.setAbsoluteGrounds("Serious offence");
        reasons.setAntiSocialBehaviourGround("Noise every night");
        claim.setIntroductoryDemotedOtherGroundReason(reasons);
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
}
