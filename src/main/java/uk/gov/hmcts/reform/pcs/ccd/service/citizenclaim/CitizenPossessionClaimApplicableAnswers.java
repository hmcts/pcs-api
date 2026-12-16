package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import java.util.List;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractGroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsReasonsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import java.util.LinkedHashSet;
import java.util.function.Function;
import java.util.function.Consumer;
import java.util.Objects;
import java.util.Optional;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WelshCompliance;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DocumentServiceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentStatement;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentIntervalUnit;
import java.math.BigDecimal;
import uk.gov.hmcts.reform.pcs.ccd.service.DailyRentCalculator;
import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordNoticeMethods;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPaymentPattern;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;

import java.util.ArrayList;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The citizen's yes/no and choice answers decide which of their other answers apply. Validation and
 * the final-submit mapping both work on the claim this returns, so answers on a branch the citizen
 * turned away from (or left behind by changing an answer) are neither checked nor written.
 */
@Component
public class CitizenPossessionClaimApplicableAnswers {

    private final ObjectMapper draftCaseDataObjectMapper;

    public CitizenPossessionClaimApplicableAnswers(
        @Qualifier("draftCaseDataObjectMapper") ObjectMapper draftCaseDataObjectMapper) {
        this.draftCaseDataObjectMapper = draftCaseDataObjectMapper;
    }

    /**
     * A deep copy of the claim holding only the answers that apply. The original is not changed.
     */
    public CitizenPossessionClaim of(CitizenPossessionClaim claim) {
        CitizenPossessionClaim applicable = draftCaseDataObjectMapper.convertValue(claim, CitizenPossessionClaim.class);
        applicable.setConfirmedSections(null);

        reduceClaimant(applicable.getClaimant());
        reduceAdditionalClaimants(applicable);
        reduceDefendants(applicable);
        reduceTenancyLicence(applicable);
        reduceWalesAnswers(applicable);
        reduceGrounds(applicable);
        if (!applicable.hasRentArrearsGround()) {
            applicable.setRentDetails(null);
            applicable.setRentArrears(null);
            applicable.setArrearsJudgmentWanted(null);
            applicable.setRentStatement(null);
        }
        reduceRentArrears(applicable);
        reduceNotice(applicable);
        reduceArrearsAtNoticeDate(applicable);
        reduceCircumstances(applicable);
        reduceOtherInformation(applicable);
        reduceStatementOfTruth(applicable.getStatementOfTruth());
        reduceHelpWithFees(applicable.getHelpWithFees());

        return applicable;
    }

    private static void reduceAdditionalClaimants(CitizenPossessionClaim claim) {
        if (claim.getHasAdditionalClaimants() != VerticalYesNo.YES) {
            claim.setAdditionalClaimants(null);
            return;
        }
        if (claim.getAdditionalClaimants() == null) {
            return;
        }
        claim.getAdditionalClaimants().forEach(item -> reduceClaimant(item != null ? item.getValue() : null));
    }

    private static void reduceClaimant(ClientClaimantDetails claimant) {
        if (claimant != null) {
            reduceClaimantDetails(claimant, claimant.getClientClaimantType() != null);
        }
    }

    private static void reduceClaimant(AdditionalClaimantDetails claimant) {
        if (claimant != null) {
            reduceClaimantDetails(claimant, claimant.getClaimantType() != null);
        }
    }

    private static void reduceClaimantDetails(ClaimantContactDetails claimant, boolean typeAnswered) {
        if (claimant.isOrganisation()) {
            claimant.setFirstName(null);
            claimant.setLastName(null);
        } else if (typeAnswered) {
            claimant.setOrganisationName(null);
        }
        if (claimant.getContactByPhone() != VerticalYesNo.YES) {
            claimant.setPhoneNumber(null);
        }
        if (claimant.getContactByText() != VerticalYesNo.YES) {
            claimant.setTextMessageNumber(null);
        }
    }

    private static void reduceDefendants(CitizenPossessionClaim claim) {
        if (claim.getDefendants() == null) {
            return;
        }
        if (claim.getAdditionalDefendants() != VerticalYesNo.YES && claim.getDefendants().size() > 1) {
            claim.setDefendants(new ArrayList<>(claim.getDefendants().subList(0, 1)));
        }
        claim.getDefendants().forEach(item -> {
            DefendantDetails defendant = item != null ? item.getValue() : null;
            if (defendant == null) {
                return;
            }
            if (defendant.getNameKnown() != VerticalYesNo.YES) {
                defendant.setFirstName(null);
                defendant.setLastName(null);
            }
            if (defendant.getAddressKnown() != VerticalYesNo.YES) {
                defendant.setAddressSameAsPossession(null);
                defendant.setCorrespondenceAddress(null);
            } else if (defendant.getAddressSameAsPossession() == VerticalYesNo.YES) {
                defendant.setCorrespondenceAddress(null);
            }
        });
    }

    private static void reduceTenancyLicence(CitizenPossessionClaim claim) {
        if (claim.isWales()) {
            claim.setTenancyLicenceDetails(null);
            OccupationLicenceDetailsWales contract = claim.getOccupationLicenceDetailsWales();
            if (contract == null) {
                return;
            }
            if (contract.getOccupationLicenceTypeWales() != OccupationLicenceTypeWales.OTHER) {
                contract.setOtherLicenceTypeDetails(null);
            }
            if (contract.getHasCopyOfLicence() == VerticalYesNo.NO) {
                contract.setLicenceDocuments(null);
            } else {
                contract.setReasonsForNoLicenceDocuments(null);
            }
            return;
        }
        claim.setOccupationLicenceDetailsWales(null);
        TenancyLicenceDetails tenancy = claim.getTenancyLicenceDetails();
        if (tenancy == null) {
            return;
        }
        if (tenancy.getPrivateLandlordTypeOfTenancyLicence() != PrivateLandlordTenancyLicenceType.OTHER) {
            tenancy.setDetailsOfOtherTypeOfTenancyLicence(null);
        }
        if (tenancy.getHasCopyOfTenancyLicence() == VerticalYesNo.NO) {
            tenancy.setTenancyLicenceDocuments(null);
        } else {
            tenancy.setReasonsForNoTenancyLicenceDocuments(null);
        }
    }

    private static void reduceWalesAnswers(CitizenPossessionClaim claim) {
        if (!claim.isWales()) {
            claim.setRequiredDocumentsWales(null);
            claim.setWelshCompliance(null);
            return;
        }
        if (claim.getRequiredDocumentsWales() != null) {
            reduceRequiredDocuments(claim.getRequiredDocumentsWales());
        }
        if (claim.getWelshCompliance() != null) {
            reduceWalesLandlordAnswers(claim.getWelshCompliance());
        }
    }

    /**
     * The service of the three documents, the written terms, Rent Smart Wales, deposit and HMO answers: only for a
     * property in Wales, and each only down the branch the claimant took.
     */
    private static void reduceWalesLandlordAnswers(WelshCompliance tenancy) {
        tenancy.setEnergyPerformanceService(reduceServed(tenancy.getEnergyPerformanceServed(),
                                                         tenancy.getEnergyPerformanceService()));
        if (tenancy.getEnergyPerformanceServed() != VerticalYesNo.NO) {
            tenancy.setNoEnergyPerformanceServedReason(null);
        }
        tenancy.setGasSafetyReportService(reduceServed(tenancy.getGasSafetyReportServed(),
                                                       tenancy.getGasSafetyReportService()));
        if (tenancy.getGasSafetyReportServed() != VerticalYesNo.NO) {
            tenancy.setNoGasSafetyReportServedReason(null);
        }
        tenancy.setElectricalInstallationService(reduceServed(tenancy.getElectricalInstallationServed(),
                                                              tenancy.getElectricalInstallationService()));
        if (tenancy.getElectricalInstallationServed() != VerticalYesNo.NO) {
            tenancy.setNoElectricalInstallationServedReason(null);
        }

        tenancy.setWrittenTermsService(reduceServed(tenancy.getWrittenTermsServed(), tenancy.getWrittenTermsService()));
        if (tenancy.getWrittenTermsServed() != VerticalYesNo.YES) {
            // Not having served the written terms stops the claim, so nothing after it is asked
            tenancy.setWrittenTermsAvailable(null);
        }
        if (tenancy.getWrittenTermsAvailable() != VerticalYesNo.YES) {
            tenancy.setWrittenTermsDocuments(null);
        }
        if (tenancy.getWrittenTermsAvailable() != VerticalYesNo.NO) {
            tenancy.setNoWrittenTermsReason(null);
        }

        if (tenancy.getRentSmartWalesLicensed() != VerticalYesNo.YES) {
            tenancy.setLandlordRegistrationNumber(null);
        }
        if (tenancy.getRentSmartWalesLicensed() != VerticalYesNo.NO) {
            tenancy.setLicensedAgentAppointed(null);
        }
        if (tenancy.getLicensedAgentAppointed() != VerticalYesNo.YES) {
            tenancy.setLicensedAgentName(null);
            tenancy.setLicensedAgentRegistrationNumber(null);
        }

        if (tenancy.getDepositReceived() != VerticalYesNo.YES) {
            tenancy.setDepositProtected(null);
        }
        if (tenancy.getDepositProtected() != VerticalYesNo.YES) {
            tenancy.setDepositSchemeNumber(null);
        }
        if (tenancy.getDepositProtected() != VerticalYesNo.NO) {
            tenancy.setDepositNotProtectedReason(null);
        }

        if (tenancy.getHouseInMultipleOccupation() != VerticalYesNo.YES) {
            tenancy.setHmoLicenceAvailable(null);
        }
        if (tenancy.getHmoLicenceAvailable() != VerticalYesNo.YES) {
            tenancy.setHmoLicenceDocuments(null);
        }
        if (tenancy.getHmoLicenceAvailable() != VerticalYesNo.NO) {
            tenancy.setNoHmoLicenceReason(null);
        }
    }

    private static DocumentServiceDetails reduceServed(VerticalYesNo served, DocumentServiceDetails service) {
        if (served != VerticalYesNo.YES || service == null) {
            return null;
        }
        service.clearUnchosenMethods();
        return service;
    }

    private static void reduceRequiredDocuments(WalesDocuments documents) {
        if (documents.getHasEnergyPerformanceCertificate() == VerticalYesNo.NO) {
            documents.setEnergyPerformance(null);
        } else {
            documents.setNoEpcReason(null);
        }
        if (documents.getHasGasSafetyReport() == VerticalYesNo.NO) {
            documents.setGasSafetyReport(null);
        } else {
            documents.setNoGasReportReason(null);
        }
        if (documents.getHasElectricalInstallationConditionReport() == VerticalYesNo.NO) {
            documents.setElectricalInstallation(null);
        } else {
            documents.setNoEicrReason(null);
        }
    }

    /**
     * Keeps only the grounds fields the tenancy or contract asks, and within them only the answers down the branch
     * taken and the reasons of the grounds chosen.
     */
    private static void reduceGrounds(CitizenPossessionClaim claim) {
        boolean assured = !claim.isWales() && !claim.isOtherTenancy() && !claim.isExcludedTenancy()
            && !claim.isRegulatedTenancy();
        final boolean introductoryDemotedOther = claim.isOtherTenancy() || claim.isExcludedTenancy();
        if (!assured) {
            claim.setClaimDueToRentArrears(null);
            claim.setHasOtherAdditionalGrounds(null);
            claim.setAssuredRentArrearsPossessionGrounds(null);
            claim.setAssuredGroundReasons(null);
        }
        if (!assured && !claim.isRegulatedTenancy()) {
            claim.setGroundsForPossession(null);
        }
        if (!claim.isRegulatedTenancy()) {
            claim.setRegulatedGroundReasons(null);
        }
        if (!introductoryDemotedOther) {
            claim.setIntroductoryDemotedOrOtherGroundsForPossession(null);
            claim.setIntroductoryDemotedOtherGroundReason(null);
        }
        if (!claim.isWales() || claim.isOtherTenancy() || claim.isSecureContract()) {
            claim.setGroundsForPossessionWales(null);
        }
        if (!claim.isSecureContract() || claim.isOtherTenancy()) {
            claim.setSecureContractGroundsForPossessionWales(null);
        }
        if (!claim.isWales() || claim.isOtherTenancy()) {
            claim.setGroundsReasonsWales(null);
        }

        if (assured) {
            reduceAssuredGrounds(claim);
        } else if (claim.isRegulatedTenancy()) {
            reduceRegulatedGrounds(claim);
        } else if (introductoryDemotedOther) {
            reduceIntroductoryDemotedOtherGrounds(claim);
        } else {
            reduceWalesGrounds(claim);
        }
    }

    private static void reduceAssuredGrounds(CitizenPossessionClaim claim) {
        PrivateLandlordGroundsForPossession grounds = Optional.ofNullable(claim.getGroundsForPossession())
            .orElseGet(PrivateLandlordGroundsForPossession::new);
        grounds.setRegulatedMandatoryGrounds(null);
        grounds.setRegulatedDiscretionaryGrounds(null);
        grounds.setRegulatedOtherGroundDescription(null);
        grounds.setRegulatedOwedRent(null);
        Set<PrivateLandlordAssuredGround> chosen = new LinkedHashSet<>();
        if (claim.getClaimDueToRentArrears() == YesOrNo.YES) {
            grounds.setNoArrearsMandatoryGrounds(null);
            grounds.setNoArrearsDiscretionaryGrounds(null);
            grounds.setNoArrearsOtherGround(null);
            grounds.setNoArrearsOtherGroundDescription(null);
            if (claim.getHasOtherAdditionalGrounds() != YesOrNo.YES) {
                grounds.setAdditionalMandatoryGrounds(null);
                grounds.setAdditionalDiscretionaryGrounds(null);
                grounds.setAdditionalOtherGround(null);
            }
            if (CollectionUtils.isEmpty(grounds.getAdditionalOtherGround())) {
                grounds.setAdditionalOtherGroundDescription(null);
            }
            addGrounds(chosen, grounds.getAdditionalMandatoryGrounds(),
                       PrivateLandlordAssuredAdditionalMandatoryGround::getGround);
            addGrounds(chosen, grounds.getAdditionalDiscretionaryGrounds(),
                       PrivateLandlordAssuredAdditionalDiscretionaryGround::getGround);
        } else {
            claim.setAssuredRentArrearsPossessionGrounds(null);
            claim.setHasOtherAdditionalGrounds(null);
            grounds.setAdditionalMandatoryGrounds(null);
            grounds.setAdditionalDiscretionaryGrounds(null);
            grounds.setAdditionalOtherGround(null);
            grounds.setAdditionalOtherGroundDescription(null);
            if (CollectionUtils.isEmpty(grounds.getNoArrearsOtherGround())) {
                grounds.setNoArrearsOtherGroundDescription(null);
            }
            addGrounds(chosen, grounds.getNoArrearsMandatoryGrounds(),
                    PrivateLandlordAssuredMandatoryGround::getGround);
            addGrounds(chosen, grounds.getNoArrearsDiscretionaryGrounds(),
                       PrivateLandlordAssuredDiscretionaryGround::getGround);
        }
        PrivateLandlordAssuredGroundReasons given = claim.getAssuredGroundReasons();
        if (given != null) {
            PrivateLandlordAssuredGroundReasons kept = new PrivateLandlordAssuredGroundReasons();
            chosen.stream().filter(ground -> !ground.isRentArrears())
                .forEach(ground -> kept.setReasonFor(ground, given.reasonFor(ground)));
            claim.setAssuredGroundReasons(kept);
        }
    }

    private static void reduceRegulatedGrounds(CitizenPossessionClaim claim) {
        PrivateLandlordGroundsForPossession grounds = claim.getGroundsForPossession();
        if (grounds == null) {
            return;
        }
        PrivateLandlordGroundsForPossession regulated = PrivateLandlordGroundsForPossession.builder()
            .regulatedMandatoryGrounds(grounds.getRegulatedMandatoryGrounds())
            .regulatedDiscretionaryGrounds(grounds.getRegulatedDiscretionaryGrounds())
            .regulatedOtherGroundDescription(grounds.getRegulatedOtherGroundDescription())
            .regulatedOwedRent(grounds.getRegulatedOwedRent())
            .build();
        claim.setGroundsForPossession(regulated);
        Set<PrivateLandlordRegulatedGround> chosen = new LinkedHashSet<>();
        addGrounds(chosen, regulated.getRegulatedMandatoryGrounds(),
                PrivateLandlordRegulatedMandatoryGround::getGround);
        addGrounds(chosen, regulated.getRegulatedDiscretionaryGrounds(),
                   PrivateLandlordRegulatedDiscretionaryGround::getGround);
        // Asked only with Ground 1
        if (!chosen.contains(PrivateLandlordRegulatedGround.REGULATED_GROUND_1)) {
            regulated.setRegulatedOwedRent(null);
        }
        boolean others =
            contains(regulated.getRegulatedMandatoryGrounds(), PrivateLandlordRegulatedMandatoryGround.OTHERS)
            || contains(regulated.getRegulatedDiscretionaryGrounds(),
                    PrivateLandlordRegulatedDiscretionaryGround.OTHERS);
        if (!others) {
            regulated.setRegulatedOtherGroundDescription(null);
        }
        PrivateLandlordRegulatedGroundReasons given = claim.getRegulatedGroundReasons();
        if (given != null) {
            PrivateLandlordRegulatedGroundReasons kept = new PrivateLandlordRegulatedGroundReasons();
            chosen.forEach(ground -> kept.setReasonFor(ground, given.reasonFor(ground)));
            claim.setRegulatedGroundReasons(kept);
        }
    }

    private static void reduceIntroductoryDemotedOtherGrounds(CitizenPossessionClaim claim) {
        IntroductoryDemotedOtherGroundsForPossession grounds =
            claim.getIntroductoryDemotedOrOtherGroundsForPossession();
        IntroductoryDemotedOtherGroundReason given =
            Optional.ofNullable(claim.getIntroductoryDemotedOtherGroundReason())
            .orElseGet(IntroductoryDemotedOtherGroundReason::new);
        if (grounds == null) {
            return;
        }
        // An "Other" tenancy or contract asks for its grounds straight away
        if (claim.isOtherTenancy()) {
            grounds.setHasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES);
        }
        IntroductoryDemotedOtherGroundReason kept = new IntroductoryDemotedOtherGroundReason();
        if (grounds.getHasIntroductoryDemotedOtherGroundsForPossession() != VerticalYesNo.YES) {
            grounds.setIntroductoryDemotedOrOtherGrounds(null);
            grounds.setOtherGroundDescription(null);
            kept.setNoGrounds(given.getNoGrounds());
            claim.setIntroductoryDemotedOtherGroundReason(kept);
            return;
        }
        Set<IntroductoryDemotedOrOtherGrounds> chosen =
            Optional.ofNullable(grounds.getIntroductoryDemotedOrOtherGrounds())
            .orElse(Set.of());
        if (!chosen.contains(IntroductoryDemotedOrOtherGrounds.OTHER) || claim.isOtherTenancy()) {
            grounds.setOtherGroundDescription(null);
        }
        if (chosen.contains(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL)) {
            kept.setAntiSocialBehaviourGround(given.getAntiSocialBehaviourGround());
        }
        if (chosen.contains(IntroductoryDemotedOrOtherGrounds.BREACH_OF_THE_TENANCY)) {
            kept.setBreachOfTheTenancyGround(given.getBreachOfTheTenancyGround());
        }
        if (chosen.contains(IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS)) {
            kept.setAbsoluteGrounds(given.getAbsoluteGrounds());
        }
        if (chosen.contains(IntroductoryDemotedOrOtherGrounds.OTHER)) {
            kept.setOtherGround(given.getOtherGround());
        }
        claim.setIntroductoryDemotedOtherGroundReason(kept);
    }

    private static void reduceWalesGrounds(CitizenPossessionClaim claim) {
        boolean secure = claim.isSecureContract();
        List<Enum<?>> chosen = new ArrayList<>();
        if (secure) {
            SecureContractGroundsForPossessionWales grounds = claim.getSecureContractGroundsForPossessionWales();
            if (grounds == null) {
                return;
            }
            grounds.setDiscretionaryGrounds(null);
            grounds.setPrivateLandlordDiscretionaryGrounds(withoutNulls(grounds
                .getPrivateLandlordDiscretionaryGrounds()));
            grounds.setMandatoryGrounds(withoutNulls(grounds.getMandatoryGrounds()));
            grounds.setEstateManagementGrounds(withoutNulls(grounds.getEstateManagementGrounds()));
            reduceWalesOthersAndEstate(grounds.getPrivateLandlordDiscretionaryGrounds(),
                    grounds::setPrivateLandlordOtherGroundsDetails,
                                       grounds::setEstateManagementGrounds);
            Optional.ofNullable(grounds.getPrivateLandlordDiscretionaryGrounds()).ifPresent(chosen::addAll);
            Optional.ofNullable(grounds.getEstateManagementGrounds()).ifPresent(chosen::addAll);
            Optional.ofNullable(grounds.getMandatoryGrounds()).ifPresent(chosen::addAll);
        } else {
            GroundsForPossessionWales grounds = claim.getGroundsForPossessionWales();
            if (grounds == null) {
                return;
            }
            grounds.setDiscretionaryGrounds(null);
            grounds.setPrivateLandlordDiscretionaryGrounds(withoutNulls(grounds
                .getPrivateLandlordDiscretionaryGrounds()));
            grounds.setMandatoryGrounds(withoutNulls(grounds.getMandatoryGrounds()));
            grounds.setEstateManagementGrounds(withoutNulls(grounds.getEstateManagementGrounds()));
            reduceWalesOthersAndEstate(grounds.getPrivateLandlordDiscretionaryGrounds(),
                    grounds::setPrivateLandlordOtherGroundsDetails,
                                       grounds::setEstateManagementGrounds);
            Optional.ofNullable(grounds.getPrivateLandlordDiscretionaryGrounds()).ifPresent(chosen::addAll);
            Optional.ofNullable(grounds.getEstateManagementGrounds()).ifPresent(chosen::addAll);
            Optional.ofNullable(grounds.getMandatoryGrounds()).ifPresent(chosen::addAll);
        }
        GroundsReasonsWales given = claim.getGroundsReasonsWales();
        if (given != null) {
            GroundsReasonsWales kept = new GroundsReasonsWales();
            chosen.stream().filter(Objects::nonNull).forEach(ground -> WalesGroundReasonFields.forGround(ground, secure)
                .ifPresent(field -> field.setter().accept(kept, field.getter().apply(given))));
            claim.setGroundsReasonsWales(kept);
        }
    }

    private static void reduceWalesOthersAndEstate(Set<PrivateLandlordDiscretionaryGroundWales> discretionary,
                                                   Consumer<String> othersDetails,
                                                   Consumer<Set<EstateManagementGroundsWales>> estateGrounds) {
        if (!contains(discretionary, PrivateLandlordDiscretionaryGroundWales.OTHERS)) {
            othersDetails.accept(null);
        }
        if (!contains(discretionary, PrivateLandlordDiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160)) {
            estateGrounds.accept(null);
        }
    }

    private static <E, G> void addGrounds(Set<G> into, Set<E> chosen, Function<E, G> ground) {
        if (chosen != null) {
            chosen.stream().filter(Objects::nonNull).map(ground).filter(Objects::nonNull).forEach(into::add);
        }
    }

    private static <T> Set<T> withoutNulls(Set<T> chosen) {
        return chosen == null ? null : chosen.stream().filter(Objects::nonNull)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static <T> boolean contains(Set<T> chosen, T value) {
        return chosen != null && chosen.contains(value);
    }

    private static void reduceRentArrears(CitizenPossessionClaim claim) {
        RentDetails rent = claim.getRentDetails();
        RentArrearsSection rentArrears = claim.getRentArrears();
        CitizenClaimRentStatement statement = claim.getRentStatement();
        RentPaymentFrequency frequency = rent != null ? rent.getFrequency() : null;
        RentArrearsProofType proofType = rentArrears != null ? rentArrears.getProofType() : null;
        if (statement != null) {
            if (frequency != RentPaymentFrequency.OTHER) {
                statement.setRentPaymentPattern(null);
            }
            if (statement.getRentPaymentPattern() != CitizenClaimRentPaymentPattern.FIXED_INTERVALS) {
                statement.setRentIntervalCount(null);
                statement.setRentIntervalUnit(null);
            }
            // Asked only to lay out a created rent statement in months or weeks
            if (frequency != RentPaymentFrequency.MONTHLY || proofType != RentArrearsProofType.TABLE) {
                statement.setRentDueDay(null);
            }
            if (frequency != RentPaymentFrequency.WEEKLY || proofType != RentArrearsProofType.TABLE) {
                statement.setRentDueWeekday(null);
            }
            if (proofType != RentArrearsProofType.TABLE) {
                statement.setRentHistoryTable(null);
            }
        }
        if (rentArrears != null) {
            if (proofType != RentArrearsProofType.UPLOAD_STATEMENT) {
                rentArrears.setStatementDocuments(null);
            }
            rentArrears.setRecoveryAttemptDetails(blankToNull(rentArrears.getRecoveryAttemptDetails()));
            rentArrears.setRecoveryAttempted(VerticalYesNo.from(rentArrears.getRecoveryAttemptDetails() != null));
        }
        if (rent != null) {
            deriveDailyRent(rent, statement);
        }
    }

    /**
     * The daily rent and, for an Other frequency, its description, worked out as the legal representative's rent
     * page does: from the frequency, or from the payment pattern the citizen chose.
     */
    private static void deriveDailyRent(RentDetails rent, CitizenClaimRentStatement statement) {
        final BigDecimal rentAmount = rent.getCurrentRent();
        final RentPaymentFrequency frequency = rent.getFrequency();
        rent.setOtherFrequency(null);
        rent.setDailyCharge(null);
        rent.setCalculatedDailyCharge(null);
        rent.setPerDayCorrect(null);
        rent.setAmendedDailyCharge(null);
        rent.setFormattedCalculatedDailyCharge(null);
        if (frequency == RentPaymentFrequency.OTHER) {
            CitizenClaimRentPaymentPattern pattern = statement != null ? statement.getRentPaymentPattern() : null;
            if (pattern == null) {
                return;
            }
            Integer count = statement.getRentIntervalCount();
            CitizenClaimRentIntervalUnit unit = statement.getRentIntervalUnit();
            if (pattern != CitizenClaimRentPaymentPattern.FIXED_INTERVALS || count == null || count < 1
                || unit == null) {
                rent.setOtherFrequency(pattern.getTenancyLabel());
                return;
            }
            rent.setOtherFrequency(count == 1 ? "Every " + unit.getSingular() : "Every " + count + " " + unit.plural());
            if (rentAmount != null) {
                rent.setDailyCharge(DailyRentCalculator.calculate(rentAmount, count, unit));
            }
        } else if (frequency != null && rentAmount != null) {
            rent.setCalculatedDailyCharge(DailyRentCalculator.calculate(rentAmount, frequency));
        }
    }

    private static void reduceNotice(CitizenPossessionClaim claim) {
        boolean wales = claim.isWales();
        WalesNoticeDetails walesNotice = claim.getWalesNoticeDetails();
        if (wales) {
            claim.setNoticeServed(null);
            claim.setNoticeNotServedReason(null);
        } else {
            claim.setWalesNoticeDetails(null);
        }
        if (!claim.noticeWasServed()) {
            claim.setNoticeServedDetails(null);
            if (walesNotice != null && wales) {
                walesNotice.setTypeOfNoticeServed(null);
            }
            return;
        }
        if (wales) {
            walesNotice.setNoticeStatement(null);
        } else {
            claim.setNoticeNotServedReason(null);
        }
        NoticeServedDetails details = claim.getNoticeServedDetails();
        if (details == null) {
            return;
        }
        // Wales types the notice served in; England chooses it
        if (wales) {
            details.setNoticeType(null);
        }
        if (details.getNoticeType() != NoticeType.OTHER) {
            details.setOtherNoticeTypeDetails(null);
        }
        PrivateLandlordNoticeMethods.clearUntickedMethods(details);
        if (details.getPrivateLandlordAbleToUploadDocument() == VerticalYesNo.NO) {
            details.setDocuments(null);
        } else {
            details.setUnableToUploadReason(null);
        }
    }

    private static void reduceArrearsAtNoticeDate(CitizenPossessionClaim claim) {
        if (claim.getRentArrears() != null && !claim.noticeWasServed()) {
            claim.getRentArrears().setArrearsAtNoticeDate(null);
        }
    }

    private static void reduceHelpWithFees(CitizenClaimHelpWithFees helpWithFees) {
        if (helpWithFees == null) {
            return;
        }
        if (helpWithFees.getNeedHwf() != VerticalYesNo.YES) {
            helpWithFees.setAppliedForHwf(null);
        }
        if (helpWithFees.getAppliedForHwf() != VerticalYesNo.YES) {
            helpWithFees.setHwfReference(null);
        }
    }

    private static void reduceCircumstances(CitizenPossessionClaim claim) {
        ClaimantCircumstances claimant = claim.getClaimantCircumstances();
        if (claimant == null && claim.getClaimantCircumstancesAnswered() == VerticalYesNo.YES) {
            claimant = ClaimantCircumstances.builder().build();
            claim.setClaimantCircumstances(claimant);
        }
        if (claimant != null) {
            claimant.setClaimantCircumstancesDetails(blankToNull(claimant.getClaimantCircumstancesDetails()));
            claimant.setClaimantCircumstancesSelect(
                VerticalYesNo.from(claimant.getClaimantCircumstancesDetails() != null));
        }
        if (claim.getDefendantCircumstancesInfo() != null
            || claim.getDefendantCircumstancesAnswered() == VerticalYesNo.YES) {
            claim.setDefendantCircumstancesInfo(blankToNull(claim.getDefendantCircumstancesInfo()));
            claim.setHasDefendantCircumstancesInfo(VerticalYesNo.from(claim.getDefendantCircumstancesInfo() != null));
        }
    }

    private static void reduceOtherInformation(CitizenPossessionClaim claim) {
        AdditionalReasons reasons = claim.getAdditionalReasonsForPossession();
        if (reasons != null && reasons.getHasReasons() != VerticalYesNo.YES) {
            reasons.setReasons(null);
        }
        if (!claim.isWales()) {
            claim.setDocumentsYouveUploaded(null);
        }
    }

    // A citizen signs the statement of truth as the claimant
    private static void reduceStatementOfTruth(StatementOfTruthDetails statementOfTruth) {
        if (statementOfTruth == null) {
            return;
        }
        statementOfTruth.setCompletedBy(StatementOfTruthCompletedBy.CLAIMANT);
        statementOfTruth.setPositionParty(blankToNull(statementOfTruth.getPositionParty()));
        statementOfTruth.setAgreementClaimantLegalRep(null);
        statementOfTruth.setAgreementDefendantLegalRep(null);
        statementOfTruth.setFullNameLegalRep(null);
        statementOfTruth.setFirmNameLegalRep(null);
        statementOfTruth.setPositionLegalRep(null);
    }

    private static String blankToNull(String text) {
        return StringUtils.isBlank(text) ? null : text;
    }

}
