package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordNoticeMethods;
import uk.gov.hmcts.reform.pcs.ccd.domain.CitizenClaimRentProofType;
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
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentArrears;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPaymentPattern;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimServiceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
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
        reduceTenancy(applicable.getTenancy(), applicable.isWales());
        reduceGrounds(applicable);
        if (!applicable.hasRentArrearsGround()) {
            applicable.setRentArrears(null);
        }
        reduceRentArrears(applicable.getRentArrears());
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

    private static void reduceTenancy(CitizenClaimTenancy tenancy, boolean wales) {
        if (tenancy == null) {
            return;
        }
        if (wales) {
            reduceRequiredDocuments(tenancy);
            reduceWalesLandlordAnswers(tenancy);
        } else {
            clearWalesLandlordAnswers(tenancy);
            tenancy.setHasEnergyPerformanceCertificate(null);
            tenancy.setEnergyPerformanceDocuments(null);
            tenancy.setNoEnergyPerformanceCertificateReason(null);
            tenancy.setHasGasSafetyReport(null);
            tenancy.setGasSafetyReportDocuments(null);
            tenancy.setNoGasSafetyReportReason(null);
            tenancy.setHasElectricalInstallationConditionReport(null);
            tenancy.setElectricalInstallationDocuments(null);
            tenancy.setNoElectricalInstallationConditionReason(null);
        }
    }

    /**
     * The service of the three documents, the written terms, Rent Smart Wales, deposit and HMO answers: only for a
     * property in Wales, and each only down the branch the claimant took.
     */
    private static void reduceWalesLandlordAnswers(CitizenClaimTenancy tenancy) {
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

    private static CitizenClaimServiceDetails reduceServed(VerticalYesNo served, CitizenClaimServiceDetails service) {
        if (served != VerticalYesNo.YES || service == null) {
            return null;
        }
        service.clearUnchosenMethods();
        return service;
    }

    private static void clearWalesLandlordAnswers(CitizenClaimTenancy tenancy) {
        tenancy.setEnergyPerformanceServed(null);
        tenancy.setNoEnergyPerformanceServedReason(null);
        tenancy.setEnergyPerformanceService(null);
        tenancy.setGasSafetyReportServed(null);
        tenancy.setNoGasSafetyReportServedReason(null);
        tenancy.setGasSafetyReportService(null);
        tenancy.setElectricalInstallationServed(null);
        tenancy.setNoElectricalInstallationServedReason(null);
        tenancy.setElectricalInstallationService(null);
        tenancy.setWrittenTermsServed(null);
        tenancy.setWrittenTermsService(null);
        tenancy.setWrittenTermsAvailable(null);
        tenancy.setNoWrittenTermsReason(null);
        tenancy.setWrittenTermsDocuments(null);
        tenancy.setRentSmartWalesLicensed(null);
        tenancy.setLandlordRegistrationNumber(null);
        tenancy.setLicensedAgentAppointed(null);
        tenancy.setLicensedAgentName(null);
        tenancy.setLicensedAgentRegistrationNumber(null);
        tenancy.setDepositReceived(null);
        tenancy.setDepositProtected(null);
        tenancy.setDepositSchemeNumber(null);
        tenancy.setDepositNotProtectedReason(null);
        tenancy.setHouseInMultipleOccupation(null);
        tenancy.setHmoLicenceAvailable(null);
        tenancy.setNoHmoLicenceReason(null);
        tenancy.setHmoLicenceDocuments(null);
    }

    private static void reduceRequiredDocuments(CitizenClaimTenancy tenancy) {
        if (tenancy.getHasEnergyPerformanceCertificate() == VerticalYesNo.NO) {
            tenancy.setEnergyPerformanceDocuments(null);
        } else {
            tenancy.setNoEnergyPerformanceCertificateReason(null);
        }
        if (tenancy.getHasGasSafetyReport() == VerticalYesNo.NO) {
            tenancy.setGasSafetyReportDocuments(null);
        } else {
            tenancy.setNoGasSafetyReportReason(null);
        }
        if (tenancy.getHasElectricalInstallationConditionReport() == VerticalYesNo.NO) {
            tenancy.setElectricalInstallationDocuments(null);
        } else {
            tenancy.setNoElectricalInstallationConditionReason(null);
        }
    }

    private static void reduceGrounds(CitizenPossessionClaim claim) {
        CitizenClaimGrounds grounds = claim.getGrounds();
        if (grounds == null) {
            return;
        }
        if (!claim.isRegulatedTenancy()) {
            grounds.setRegulatedGrounds(null);
            grounds.setRegulatedGroundReasons(null);
        }
        if (claim.isOtherTenancy()) {
            reduceOtherTenancyGrounds(grounds);
            return;
        }
        grounds.setOtherTenancyGrounds(null);
        grounds.setOtherTenancyGroundReasons(null);
        if (claim.isWales()) {
            clearExcludedGrounds(grounds);
            reduceWalesGrounds(grounds, claim.isSecureContract());
            return;
        }
        clearWalesGrounds(grounds);
        if (claim.isRegulatedTenancy()) {
            clearExcludedGrounds(grounds);
            reduceRegulatedGrounds(grounds);
            return;
        }
        if (claim.isExcludedTenancy()) {
            reduceExcludedGrounds(grounds);
            return;
        }
        clearExcludedGrounds(grounds);
        if (grounds.getHasRentArrearsGrounds() == VerticalYesNo.NO) {
            grounds.setRentArrearsGrounds(null);
        }
        if (grounds.getHasOtherGrounds() == VerticalYesNo.NO) {
            grounds.setOtherGrounds(null);
        }
        Set<PrivateLandlordAssuredGround> selected = grounds.allGrounds();
        if (!selected.contains(PrivateLandlordAssuredGround.OTHER)) {
            grounds.setOtherGroundsDetails(null);
        }
        if (grounds.getGroundReasons() != null) {
            // Only grounds other than rent arrears and OTHER are asked for a reason
            grounds.setGroundReasons(grounds.getGroundReasons().stream()
                                         .filter(item -> item != null && item.getValue() != null)
                                         .filter(item -> isAskedForAReason(item.getValue().getGround(), selected))
                                         .toList());
        }
    }

    private static void reduceExcludedGrounds(CitizenClaimGrounds grounds) {
        grounds.setHasRentArrearsGrounds(null);
        grounds.setRentArrearsGrounds(null);
        grounds.setHasOtherGrounds(null);
        grounds.setOtherGrounds(null);
        grounds.setOtherGroundsDetails(null);
        grounds.setGroundReasons(null);
        if (grounds.getHasExcludedGrounds() != VerticalYesNo.YES) {
            grounds.setExcludedGrounds(null);
        }
        if (grounds.getExcludedGrounds() == null
            || !grounds.getExcludedGrounds().contains(IntroductoryDemotedOrOtherGrounds.OTHER)) {
            grounds.setExcludedOtherGroundDetails(null);
        }
    }

    private static void reduceRegulatedGrounds(CitizenClaimGrounds grounds) {
        grounds.setRentArrearsGrounds(null);
        grounds.setHasOtherGrounds(null);
        grounds.setGroundReasons(null);
        boolean hasOther = grounds.hasOtherGround();
        grounds.setOtherGrounds(hasOther ? EnumSet.of(PrivateLandlordAssuredGround.OTHER) : null);
        if (!hasOther) {
            grounds.setOtherGroundsDetails(null);
        }
        Set<PrivateLandlordRegulatedGround> chosen = grounds.chosenRegulatedGrounds();
        grounds.setRegulatedGrounds(chosen.isEmpty() ? null : EnumSet.copyOf(chosen));
        // Whether rent is owed is asked only with Ground 1
        if (!chosen.contains(PrivateLandlordRegulatedGround.REGULATED_GROUND_1)) {
            grounds.setHasRentArrearsGrounds(null);
        }
        if (grounds.getRegulatedGroundReasons() != null) {
            grounds.setRegulatedGroundReasons(grounds.getRegulatedGroundReasons().stream()
                                                  .filter(item -> item != null && item.getValue() != null)
                                                  .filter(item -> chosen.contains(item.getValue().getGround()))
                                                  .toList());
        }
    }

    private static void clearExcludedGrounds(CitizenClaimGrounds grounds) {
        grounds.setHasExcludedGrounds(null);
        grounds.setExcludedGrounds(null);
        grounds.setExcludedOtherGroundDetails(null);
        grounds.setExcludedReason(null);
    }

    private static void clearWalesGrounds(CitizenClaimGrounds grounds) {
        grounds.setWalesDiscretionaryGrounds(null);
        grounds.setWalesMandatoryGrounds(null);
        grounds.setWalesEstateManagementGrounds(null);
        grounds.setWalesGroundReasons(null);
    }

    private static void clearAssuredGrounds(CitizenClaimGrounds grounds) {
        grounds.setHasRentArrearsGrounds(null);
        grounds.setRentArrearsGrounds(null);
        grounds.setHasOtherGrounds(null);
        grounds.setOtherGrounds(null);
        grounds.setOtherGroundsDetails(null);
        grounds.setGroundReasons(null);
    }

    private static void reduceOtherTenancyGrounds(CitizenClaimGrounds grounds) {
        clearAssuredGrounds(grounds);
        clearExcludedGrounds(grounds);
        clearWalesGrounds(grounds);
        Set<IntroductoryDemotedOrOtherGrounds> chosen = grounds.chosenOtherTenancyGrounds();
        grounds.setOtherTenancyGrounds(chosen.isEmpty() ? null : EnumSet.copyOf(chosen));
        if (grounds.getOtherTenancyGroundReasons() != null) {
            // Rent arrears is not asked for a reason
            grounds.setOtherTenancyGroundReasons(grounds.getOtherTenancyGroundReasons().stream()
                .filter(item -> item != null && item.getValue() != null)
                .filter(item -> chosen.contains(item.getValue().getGround()))
                .filter(item -> item.getValue().getGround() != IntroductoryDemotedOrOtherGrounds.RENT_ARREARS)
                .toList());
        }
    }

    private static void reduceWalesGrounds(CitizenClaimGrounds grounds, boolean secureContract) {
        grounds.setHasOtherGrounds(null);
        grounds.setRentArrearsGrounds(null);
        grounds.setGroundReasons(null);
        Set<PrivateLandlordAssuredGround> other = grounds.getOtherGrounds();
        boolean hasOther = other != null && other.contains(PrivateLandlordAssuredGround.OTHER);
        grounds.setOtherGrounds(hasOther ? EnumSet.of(PrivateLandlordAssuredGround.OTHER) : null);
        if (!hasOther) {
            grounds.setOtherGroundsDetails(null);
        }
        if (secureContract && grounds.getWalesMandatoryGrounds() != null) {
            grounds.setWalesMandatoryGrounds(grounds.getWalesMandatoryGrounds().stream()
                .filter(ground -> ground != null && CitizenClaimGrounds.isOfferedOnSecureContract(ground))
                .collect(Collectors.toCollection(HashSet::new)));
        }
        Set<DiscretionaryGroundWales> discretionary = grounds.getWalesDiscretionaryGrounds();
        if (discretionary == null || !discretionary.contains(DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160)) {
            grounds.setWalesEstateManagementGrounds(null);
        }
        if (grounds.getWalesGroundReasons() != null) {
            Set<String> asked = grounds.walesGroundCodesNeedingReasons();
            grounds.setWalesGroundReasons(grounds.getWalesGroundReasons().stream()
                                              .filter(item -> item != null && item.getValue() != null)
                                              .filter(item -> asked.contains(item.getValue().getGround()))
                                              .toList());
        }
    }

    private static boolean isAskedForAReason(PrivateLandlordAssuredGround ground,
                                             Set<PrivateLandlordAssuredGround> selected) {
        return ground != null
            && selected.contains(ground)
            && !ground.isRentArrears()
            && ground != PrivateLandlordAssuredGround.OTHER;
    }

    private static void reduceRentArrears(CitizenClaimRentArrears rentArrears) {
        if (rentArrears == null) {
            return;
        }
        if (rentArrears.getRentFrequency() != RentPaymentFrequency.OTHER) {
            rentArrears.setOtherFrequencyDetails(null);
            rentArrears.setRentPaymentPattern(null);
        }
        if (rentArrears.getRentPaymentPattern() != CitizenClaimRentPaymentPattern.FIXED_INTERVALS) {
            rentArrears.setRentIntervalCount(null);
            rentArrears.setRentIntervalUnit(null);
        }
        CitizenClaimRentProofType proofType = rentArrears.getProofType();
        // Asked only to lay out a created rent statement in months
        if (rentArrears.getRentFrequency() != RentPaymentFrequency.MONTHLY
            || proofType != CitizenClaimRentProofType.TABLE) {
            rentArrears.setRentDueDay(null);
        }
        if (rentArrears.getRentFrequency() != RentPaymentFrequency.WEEKLY
            || proofType != CitizenClaimRentProofType.TABLE) {
            rentArrears.setRentDueWeekday(null);
        }
        if (proofType != CitizenClaimRentProofType.UPLOAD_STATEMENT) {
            rentArrears.setRentStatementDocuments(null);
        }
        if (proofType != CitizenClaimRentProofType.TABLE) {
            rentArrears.setRentHistoryTable(null);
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
        DefendantCircumstances defendant = claim.getDefendantCircumstances();
        if (defendant == null && claim.getDefendantCircumstancesAnswered() == VerticalYesNo.YES) {
            defendant = DefendantCircumstances.builder().build();
            claim.setDefendantCircumstances(defendant);
        }
        if (defendant != null) {
            defendant.setDefendantCircumstancesInfo(blankToNull(defendant.getDefendantCircumstancesInfo()));
            defendant.setHasDefendantCircumstancesInfo(
                VerticalYesNo.from(defendant.getDefendantCircumstancesInfo() != null));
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
