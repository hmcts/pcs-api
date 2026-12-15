package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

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
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import java.util.LinkedHashSet;
import java.util.function.Function;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WelshCompliance;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DocumentServiceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentStatement;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthAgreementClaimant;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPaymentPattern;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWhoIsClaiming;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Final-submit checks for a citizen claim. Errors are stable codes the frontend routes on.
 */
@Component
public class CitizenPossessionClaimValidator {

    public static final String CLAIMANT_TYPE_NOT_ELIGIBLE = "CLAIMANT_TYPE_NOT_ELIGIBLE";
    public static final String CLAIM_AGAINST_TRESPASSERS_NOT_ELIGIBLE = "CLAIM_AGAINST_TRESPASSERS_NOT_ELIGIBLE";
    public static final String WHO_IS_CLAIMING_NOT_ELIGIBLE = "WHO_IS_CLAIMING_NOT_ELIGIBLE";
    public static final String RENT_ARREARS_GROUND_NOT_ALLOWED = "RENT_ARREARS_GROUND_NOT_ALLOWED";

    public static final String BLOCKED_PREFIX = "BLOCKED:";
    public static final String MUST_APPLY_FOR_HELP_WITH_FEES = "MUST_APPLY_FOR_HELP_WITH_FEES";

    private static final int NAME_MAX = 60;
    private static final int RENT_SMART_WALES_NUMBER_MAX = 40;
    private static final String LANDLORD_REGISTRATION_PREFIX = "RN";
    private static final String AGENT_LICENCE_PREFIX = "LR";
    private static final int SHORT_TEXT_MAX = 250;
    private static final int EMAIL_MAX = 254;
    private static final int REASON_MAX = 500;
    // The Wales notice type's CCD field allows 10 characters
    private static final int WALES_NOTICE_TYPE_MAX = 10;
    private static final int CIRCUMSTANCES_MAX = 950;
    private static final int OTHER_REASONS_MAX = 6400;
    private static final int ADDRESS_LINE_MAX = 100;
    private static final int POSTCODE_MAX = 14;
    // For example HWF-A1B-23C; the hyphens are optional
    private static final Pattern HWF_REFERENCE =
        Pattern.compile("^HWF-?[A-Z0-9]{3}-?[A-Z0-9]{3}$", Pattern.CASE_INSENSITIVE);

    public List<String> validateEligibility(CitizenClaimEligibility eligibility) {
        List<String> errors = new ArrayList<>();
        if (eligibility == null || eligibility.getClaimantType() != ClaimantType.PRIVATE_LANDLORD) {
            errors.add(CLAIMANT_TYPE_NOT_ELIGIBLE);
        }
        if (eligibility == null || eligibility.getIsTrespass() != VerticalYesNo.NO) {
            errors.add(CLAIM_AGAINST_TRESPASSERS_NOT_ELIGIBLE);
        }
        if (eligibility == null || eligibility.getWhoIsClaiming() != CitizenClaimWhoIsClaiming.MYSELF) {
            errors.add(WHO_IS_CLAIMING_NOT_ELIGIBLE);
        }
        return errors;
    }

    /**
     * Checks a claim already reduced to the answers that apply (see
     * {@link CitizenPossessionClaimApplicableAnswers}), so nothing on a branch the citizen did not
     * take is required or length-checked.
     */
    public List<String> validateForSubmit(CitizenPossessionClaim claim) {
        List<String> errors = new ArrayList<>(validateEligibility(claim.getEligibility()));

        validateClaimant(claim.getClaimant(), errors);
        validateAdditionalClaimants(claim, errors);
        validateDefendants(claim, errors);
        validateTenancy(claim, errors);
        validateGrounds(claim, errors);
        validateNotice(claim, errors);
        validateRentArrears(claim, errors);
        validateCircumstances(claim, errors);
        validateHelpWithFees(claim.getHelpWithFees(), errors);
        validateOtherInformation(claim, errors);
        validateStatementOfTruth(claim.getStatementOfTruth(), errors);
        // A Wales claim that cannot go ahead: the frontend stops the claimant first, this stops a submit that slips by
        claim.walesBlocks().forEach(block -> errors.add(BLOCKED_PREFIX + block));

        return errors;
    }

    private static void validateClaimant(ClientClaimantDetails claimant, List<String> errors) {
        if (claimant == null) {
            errors.add(required("claimant"));
            return;
        }
        if (claimant.getClientClaimantType() == null) {
            errors.add(required("claimant.clientClaimantType"));
        } else {
            validateClaimantName("claimant", claimant, errors);
        }
        validateClaimantAddress("claimant", claimant, errors);
        // The claim-issued email goes to emailAddress: the account email when contactByEmail is YES, which the
        // frontend copies in, or the one the claimant typed when it is NO
        requireText(errors, "claimant.emailAddress", claimant.getEmailAddress(), EMAIL_MAX);
        if (claimant.getContactByPhone() == VerticalYesNo.YES) {
            requireText(errors, "claimant.phoneNumber", claimant.getPhoneNumber(), NAME_MAX);
        } else {
            maxLength(errors, "claimant.phoneNumber", claimant.getPhoneNumber(), NAME_MAX);
        }
        maxLength(errors, "claimant.textMessageNumber", claimant.getTextMessageNumber(), NAME_MAX);
        // With calls=YES a missing number is already reported as the phone number
        if (claimant.getContactByText() == VerticalYesNo.YES
            && claimant.getContactByPhone() != VerticalYesNo.YES
            && claimant.effectiveTextNumber() == null) {
            errors.add(required("claimant.textMessageNumber"));
        }
    }

    private static void validateClaimantName(String path, ClaimantContactDetails claimant, List<String> errors) {
        if (!claimant.isOrganisation()) {
            requireText(errors, path + ".firstName", claimant.getFirstName(), NAME_MAX);
            requireText(errors, path + ".lastName", claimant.getLastName(), NAME_MAX);
            if (fitsIn(claimant.getFirstName(), NAME_MAX) && fitsIn(claimant.getLastName(), NAME_MAX)) {
                // The claimant is named "First Last" in the party's 60-character org_name column
                maxLength(errors, path + ".name", claimant.getFirstName() + " " + claimant.getLastName(), NAME_MAX);
            }
        } else {
            requireText(errors, path + ".organisationName", claimant.getOrganisationName(), NAME_MAX);
        }
    }

    private static void validateClaimantAddress(String path, ClaimantContactDetails claimant, List<String> errors) {
        errors.addAll(requireAddress(path + ".address", claimant.getAddress()));
        errors.addAll(validateAddressLengths(path + ".address", claimant.getAddress()));
    }

    private static void validateAdditionalClaimants(CitizenPossessionClaim claim, List<String> errors) {
        if (claim.getHasAdditionalClaimants() != VerticalYesNo.YES) {
            return;
        }
        if (CollectionUtils.isEmpty(claim.getAdditionalClaimants())) {
            errors.add(required("additionalClaimants"));
            return;
        }
        List<AdditionalClaimantDetails> claimants = claim.getAdditionalClaimants().stream()
            .map(listValue -> listValue == null ? null : listValue.getValue())
            .toList();
        for (int i = 0; i < claimants.size(); i++) {
            String path = "additionalClaimants[" + i + "]";
            AdditionalClaimantDetails claimant = claimants.get(i);
            if (claimant == null) {
                errors.add(required(path));
                continue;
            }
            validateAdditionalClaimant(path, claimant, errors);
        }
    }

    private static void validateAdditionalClaimant(String path, AdditionalClaimantDetails claimant,
                                                   List<String> errors) {
        if (claimant.getClaimantType() == null) {
            errors.add(required(path + ".claimantType"));
        } else {
            validateClaimantName(path, claimant, errors);
        }
        validateClaimantAddress(path, claimant, errors);
        maxLength(errors, path + ".emailAddress", claimant.getEmailAddress(), EMAIL_MAX);
        if (claimant.getContactByPhone() == null) {
            errors.add(required(path + ".contactByPhone"));
        } else if (claimant.getContactByPhone() == VerticalYesNo.YES) {
            requireText(errors, path + ".phoneNumber", claimant.getPhoneNumber(), NAME_MAX);
        }
        if (claimant.getContactByText() == null) {
            errors.add(required(path + ".contactByText"));
        } else if (claimant.getContactByText() == VerticalYesNo.YES) {
            if (StringUtils.isBlank(claimant.getTextMessageNumber())
                && claimant.getContactByPhone() != VerticalYesNo.YES) {
                errors.add(required(path + ".textMessageNumber"));
            }
            maxLength(errors, path + ".textMessageNumber", claimant.getTextMessageNumber(), NAME_MAX);
        }
    }

    private static void validateDefendants(CitizenPossessionClaim claim, List<String> errors) {
        if (CollectionUtils.isEmpty(claim.getDefendants())) {
            errors.add(required("defendants"));
            return;
        }
        List<DefendantDetails> defendants = claim.getDefendants().stream()
            .map(listValue -> listValue == null ? null : listValue.getValue())
            .toList();
        for (int i = 0; i < defendants.size(); i++) {
            String path = "defendants[" + i + "]";
            DefendantDetails defendant = defendants.get(i);
            if (defendant == null) {
                errors.add(required(path));
                continue;
            }
            if (defendant.getNameKnown() == null) {
                errors.add(required(path + ".nameKnown"));
            } else if (defendant.getNameKnown() == VerticalYesNo.YES) {
                requireText(errors, path + ".firstName", defendant.getFirstName(), NAME_MAX);
                requireText(errors, path + ".lastName", defendant.getLastName(), NAME_MAX);
            }
            if (defendant.getAddressKnown() == null) {
                errors.add(required(path + ".addressKnown"));
            } else if (defendant.getAddressKnown() == VerticalYesNo.YES) {
                if (defendant.getAddressSameAsPossession() == null) {
                    errors.add(required(path + ".addressSameAsPossession"));
                } else if (defendant.getAddressSameAsPossession() == VerticalYesNo.NO) {
                    errors.addAll(requireAddress(path + ".correspondenceAddress",
                                                 defendant.getCorrespondenceAddress()));
                    errors.addAll(validateAddressLengths(path + ".correspondenceAddress",
                                                         defendant.getCorrespondenceAddress()));
                }
            }
        }
    }

    private static void validateTenancy(CitizenPossessionClaim claim, List<String> errors) {
        if (claim.isWales()) {
            validateOccupationContract(claim.getOccupationLicenceDetailsWales(),
                                       Optional.ofNullable(claim.getRequiredDocumentsWales())
                                           .orElseGet(WalesDocuments::new),
                                       Optional.ofNullable(claim.getWelshCompliance()).orElseGet(WelshCompliance::new),
                                       errors);
            return;
        }
        TenancyLicenceDetails tenancy = claim.getTenancyLicenceDetails();
        if (tenancy == null || tenancy.getPrivateLandlordTypeOfTenancyLicence() == null) {
            errors.add(required("tenancy_PrivateLandlordTypeOfTenancyLicence"));
            return;
        }
        if (tenancy.getPrivateLandlordTypeOfTenancyLicence() == PrivateLandlordTenancyLicenceType.OTHER) {
            requireText(errors, "tenancy_DetailsOfOtherTypeOfTenancyLicence",
                        tenancy.getDetailsOfOtherTypeOfTenancyLicence(), REASON_MAX);
        }
        maxLength(errors, "tenancy_ReasonsForNoTenancyLicenceDocuments",
                  tenancy.getReasonsForNoTenancyLicenceDocuments(), REASON_MAX);
    }

    private static void validateOccupationContract(OccupationLicenceDetailsWales contract, WalesDocuments documents,
                                                   WelshCompliance compliance, List<String> errors) {
        if (contract == null || contract.getOccupationLicenceTypeWales() == null) {
            errors.add(required("occupationLicenceDetailsWales.occupationLicenceTypeWales"));
            return;
        }
        if (contract.getOccupationLicenceTypeWales() == OccupationLicenceTypeWales.OTHER) {
            requireText(errors, "occupationLicenceDetailsWales.otherLicenceTypeDetails",
                        contract.getOtherLicenceTypeDetails(), REASON_MAX);
        }
        maxLength(errors, "occupationLicenceDetailsWales.reasonsForNoLicenceDocuments",
                  contract.getReasonsForNoLicenceDocuments(), REASON_MAX);
        validateRequiredDocument(errors, "walesDocs_HasEnergyPerformanceCertificate",
                                 documents.getHasEnergyPerformanceCertificate(),
                                 "walesDocs_NoEpcReason",
                                 documents.getNoEpcReason());
        validateRequiredDocument(errors, "walesDocs_HasGasSafetyReport", documents.getHasGasSafetyReport(),
                                 "walesDocs_NoGasReportReason", documents.getNoGasReportReason());
        validateRequiredDocument(errors, "walesDocs_HasElectricalInstallationConditionReport",
                                 documents.getHasElectricalInstallationConditionReport(),
                                 "walesDocs_NoEicrReason",
                                 documents.getNoEicrReason());
        validateServedDocument(errors, "welshCompliance.energyPerformance",
                               "welshCompliance.noEnergyPerformanceServedReason",
                               compliance.getEnergyPerformanceServed(), compliance.getNoEnergyPerformanceServedReason(),
                               compliance.getEnergyPerformanceService());
        validateServedDocument(errors, "welshCompliance.gasSafetyReport",
                               "welshCompliance.noGasSafetyReportServedReason", compliance.getGasSafetyReportServed(),
                               compliance.getNoGasSafetyReportServedReason(), compliance.getGasSafetyReportService());
        validateServedDocument(errors, "welshCompliance.electricalInstallation",
                               "welshCompliance.noElectricalInstallationServedReason",
                               compliance.getElectricalInstallationServed(),
                               compliance.getNoElectricalInstallationServedReason(),
                               compliance.getElectricalInstallationService());
        validateWrittenTerms(compliance, errors);
        validateRentSmartWales(compliance, errors);
        validateDepositAndHmo(compliance, errors);
    }

    private static void validateServedDocument(List<String> errors, String path, String reasonPath,
                                               VerticalYesNo served, String reason, DocumentServiceDetails service) {
        if (served == null) {
            errors.add(required(path + "Served"));
        } else if (served == VerticalYesNo.NO) {
            requireText(errors, reasonPath, reason, REASON_MAX);
        } else {
            validateService(errors, path + "Service", service);
        }
    }

    private static void validateWrittenTerms(WelshCompliance compliance, List<String> errors) {
        if (compliance.getWrittenTermsServed() == null) {
            errors.add(required("welshCompliance.writtenTermsServed"));
            return;
        }
        if (compliance.getWrittenTermsServed() != VerticalYesNo.YES) {
            return;
        }
        validateService(errors, "welshCompliance.writtenTermsService", compliance.getWrittenTermsService());
        if (compliance.getWrittenTermsAvailable() == null) {
            errors.add(required("welshCompliance.writtenTermsAvailable"));
        } else if (compliance.getWrittenTermsAvailable() == VerticalYesNo.NO) {
            requireText(errors, "welshCompliance.noWrittenTermsReason",
                        compliance.getNoWrittenTermsReason(), REASON_MAX);
        }
    }

    private static void validateRentSmartWales(WelshCompliance compliance, List<String> errors) {
        if (compliance.getRentSmartWalesLicensed() == null) {
            errors.add(required("welshCompliance.rentSmartWalesLicensed"));
        } else if (compliance.getRentSmartWalesLicensed() == VerticalYesNo.YES) {
            requireText(errors, "welshCompliance.landlordRegistrationNumber",
                        compliance.getLandlordRegistrationNumber(),
                        RENT_SMART_WALES_NUMBER_MAX);
            requirePrefix(errors, "welshCompliance.landlordRegistrationNumber",
                          compliance.getLandlordRegistrationNumber(),
                          LANDLORD_REGISTRATION_PREFIX);
        } else if (compliance.getLicensedAgentAppointed() == null) {
            errors.add(required("welshCompliance.licensedAgentAppointed"));
        } else if (compliance.getLicensedAgentAppointed() == VerticalYesNo.YES) {
            requireText(errors, "welshCompliance.licensedAgentName", compliance.getLicensedAgentName(), NAME_MAX);
            requireText(errors, "welshCompliance.licensedAgentRegistrationNumber",
                        compliance.getLicensedAgentRegistrationNumber(), RENT_SMART_WALES_NUMBER_MAX);
            requirePrefix(errors, "welshCompliance.licensedAgentRegistrationNumber",
                          compliance.getLicensedAgentRegistrationNumber(), AGENT_LICENCE_PREFIX);
        }
    }

    private static void validateDepositAndHmo(WelshCompliance compliance, List<String> errors) {
        if (compliance.getDepositReceived() == null) {
            errors.add(required("welshCompliance.depositReceived"));
        } else if (compliance.getDepositReceived() == VerticalYesNo.YES) {
            if (compliance.getDepositProtected() == null) {
                errors.add(required("welshCompliance.depositProtected"));
            } else if (compliance.getDepositProtected() == VerticalYesNo.YES) {
                requireText(errors, "welshCompliance.depositSchemeNumber",
                            compliance.getDepositSchemeNumber(), NAME_MAX);
            } else {
                requireText(errors, "welshCompliance.depositNotProtectedReason",
                            compliance.getDepositNotProtectedReason(),
                            REASON_MAX);
            }
        }
        if (compliance.getHouseInMultipleOccupation() == null) {
            errors.add(required("welshCompliance.houseInMultipleOccupation"));
        } else if (compliance.getHouseInMultipleOccupation() == VerticalYesNo.YES) {
            if (compliance.getHmoLicenceAvailable() == null) {
                errors.add(required("welshCompliance.hmoLicenceAvailable"));
            } else if (compliance.getHmoLicenceAvailable() == VerticalYesNo.NO) {
                requireText(errors, "welshCompliance.noHmoLicenceReason",
                            compliance.getNoHmoLicenceReason(), REASON_MAX);
            }
        }
    }

    /**
     * The ways a document was served, each with its date and details, as for serving notice.
     */
    private static void validateService(List<String> errors, String path, DocumentServiceDetails service) {
        Set<NoticeServiceMethod> methods = service != null ? service.getMethods() : null;
        if (methods == null || methods.isEmpty() || methods.stream().anyMatch(Objects::isNull)) {
            errors.add(required(path + ".methods"));
            return;
        }
        maxLength(errors, path + ".handedToName", service.getHandedToName(), SHORT_TEXT_MAX);
        maxLength(errors, path + ".emailedTo", service.getEmailedTo(), EMAIL_MAX);
        maxLength(errors, path + ".otherElectronicDetails", service.getOtherElectronicDetails(), SHORT_TEXT_MAX);
        maxLength(errors, path + ".otherMethodDetails", service.getOtherMethodDetails(), SHORT_TEXT_MAX);
        methods.stream().sorted().forEach(method -> {
            switch (method) {
                case FIRST_CLASS_POST -> requireDate(errors, path + ".postedDate", service.getPostedDate());
                case DELIVERED_PERMITTED_PLACE ->
                    requireDate(errors, path + ".deliveredDate", service.getDeliveredDate());
                case PERSONALLY_HANDED -> {
                    requirePresent(errors, path + ".handedToName", service.getHandedToName());
                    requireDate(errors, path + ".handedDate", service.getHandedDate());
                }
                case EMAIL -> {
                    requirePresent(errors, path + ".emailedTo", service.getEmailedTo());
                    requireDate(errors, path + ".emailedDate", service.getEmailedDate());
                }
                case OTHER_ELECTRONIC -> {
                    requirePresent(errors, path + ".otherElectronicDetails", service.getOtherElectronicDetails());
                    requireDate(errors, path + ".otherElectronicDate", service.getOtherElectronicDate());
                }
                case OTHER -> {
                    requirePresent(errors, path + ".otherMethodDetails", service.getOtherMethodDetails());
                    requireDate(errors, path + ".otherMethodDate", service.getOtherMethodDate());
                }
            }
        });
    }

    private static void validateRequiredDocument(List<String> errors, String answerPath, VerticalYesNo answer,
                                                 String reasonPath, String reason) {
        if (answer == null) {
            errors.add(required(answerPath));
        } else if (answer == VerticalYesNo.NO) {
            requireText(errors, reasonPath, reason, REASON_MAX);
        }
    }

    private static void validateGrounds(CitizenPossessionClaim claim, List<String> errors) {
        if (claim.isOtherTenancy()) {
            validateOtherTenancyGrounds(claim, errors);
        } else if (claim.isWales()) {
            validateWalesGrounds(claim, errors);
        } else if (claim.isExcludedTenancy()) {
            validateExcludedGrounds(claim, errors);
        } else if (claim.isRegulatedTenancy()) {
            validateRegulatedGrounds(claim, errors);
        } else {
            validateAssuredGrounds(claim, errors);
        }
    }

    private static void validateAssuredGrounds(CitizenPossessionClaim claim, List<String> errors) {
        PrivateLandlordGroundsForPossession grounds = Optional.ofNullable(claim.getGroundsForPossession())
            .orElseGet(PrivateLandlordGroundsForPossession::new);
        if (claim.getClaimDueToRentArrears() == null) {
            errors.add(required("claimDueToRentArrears"));
            return;
        }
        Set<PrivateLandlordAssuredGround> chosen = new LinkedHashSet<>();
        boolean other;
        String otherPath;
        String otherDescription;
        if (claim.getClaimDueToRentArrears() == YesOrNo.YES) {
            AssuredRentArrearsPossessionGrounds rentArrearsGrounds = claim.getAssuredRentArrearsPossessionGrounds();
            if (rentArrearsGrounds == null || CollectionUtils.isEmpty(rentArrearsGrounds.getRentArrearsGrounds())
                || rentArrearsGrounds.getRentArrearsGrounds().stream().anyMatch(Objects::isNull)) {
                errors.add(required("rentArrears_RentArrearsGrounds"));
            }
            if (claim.getHasOtherAdditionalGrounds() == null) {
                errors.add(required("hasOtherAdditionalGrounds"));
                return;
            }
            if (claim.getHasOtherAdditionalGrounds() != YesOrNo.YES) {
                return;
            }
            addGrounds(chosen, grounds.getAdditionalMandatoryGrounds(),
                       PrivateLandlordAssuredAdditionalMandatoryGround::getGround);
            addGrounds(chosen, grounds.getAdditionalDiscretionaryGrounds(),
                       PrivateLandlordAssuredAdditionalDiscretionaryGround::getGround);
            other = !CollectionUtils.isEmpty(grounds.getAdditionalOtherGround());
            otherPath = "plGrounds_AdditionalOtherGroundDescription";
            otherDescription = grounds.getAdditionalOtherGroundDescription();
        } else {
            addGrounds(chosen, grounds.getNoArrearsMandatoryGrounds(),
                    PrivateLandlordAssuredMandatoryGround::getGround);
            addGrounds(chosen, grounds.getNoArrearsDiscretionaryGrounds(),
                       PrivateLandlordAssuredDiscretionaryGround::getGround);
            other = !CollectionUtils.isEmpty(grounds.getNoArrearsOtherGround());
            otherPath = "plGrounds_NoArrearsOtherGroundDescription";
            otherDescription = grounds.getNoArrearsOtherGroundDescription();
        }
        if (chosen.isEmpty() && !other) {
            errors.add(required("grounds"));
            return;
        }
        if (other) {
            requireText(errors, otherPath, otherDescription, REASON_MAX);
        }
        PrivateLandlordAssuredGroundReasons reasons = Optional.ofNullable(claim.getAssuredGroundReasons())
            .orElseGet(PrivateLandlordAssuredGroundReasons::new);
        chosen.stream()
            .filter(ground -> !ground.isRentArrears())
            .forEach(ground -> requireText(errors, "plAssuredReasons_" + reasonFieldName(ground),
                                           reasons.reasonFor(ground), REASON_MAX));
    }

    private static void validateRegulatedGrounds(CitizenPossessionClaim claim, List<String> errors) {
        PrivateLandlordGroundsForPossession grounds = Optional.ofNullable(claim.getGroundsForPossession())
            .orElseGet(PrivateLandlordGroundsForPossession::new);
        Set<PrivateLandlordRegulatedGround> chosen = new LinkedHashSet<>();
        addGrounds(chosen, grounds.getRegulatedMandatoryGrounds(), PrivateLandlordRegulatedMandatoryGround::getGround);
        addGrounds(chosen, grounds.getRegulatedDiscretionaryGrounds(),
                   PrivateLandlordRegulatedDiscretionaryGround::getGround);
        boolean other = contains(grounds.getRegulatedMandatoryGrounds(), PrivateLandlordRegulatedMandatoryGround.OTHERS)
            || contains(grounds.getRegulatedDiscretionaryGrounds(), PrivateLandlordRegulatedDiscretionaryGround.OTHERS);
        if (chosen.isEmpty() && !other) {
            errors.add(required("grounds"));
            return;
        }
        if (chosen.contains(PrivateLandlordRegulatedGround.REGULATED_GROUND_1)
            && grounds.getRegulatedOwedRent() == null) {
            errors.add(required("plGrounds_RegulatedOwedRent"));
        }
        if (other) {
            requireText(errors, "plGrounds_RegulatedOtherGroundDescription",
                    grounds.getRegulatedOtherGroundDescription(),
                        REASON_MAX);
        }
        PrivateLandlordRegulatedGroundReasons reasons = Optional.ofNullable(claim.getRegulatedGroundReasons())
            .orElseGet(PrivateLandlordRegulatedGroundReasons::new);
        chosen.forEach(ground -> requireText(errors, "plRegulatedReasons_" + reasonFieldName(ground),
                                             reasons.reasonFor(ground), REASON_MAX));
    }

    private static void validateExcludedGrounds(CitizenPossessionClaim claim, List<String> errors) {
        IntroductoryDemotedOtherGroundsForPossession grounds =
            claim.getIntroductoryDemotedOrOtherGroundsForPossession();
        IntroductoryDemotedOtherGroundReason reasons =
            Optional.ofNullable(claim.getIntroductoryDemotedOtherGroundReason())
            .orElseGet(IntroductoryDemotedOtherGroundReason::new);
        if (grounds == null || grounds.getHasIntroductoryDemotedOtherGroundsForPossession() == null) {
            errors.add(required("introGrounds_HasIntroductoryDemotedOtherGroundsForPossession"));
            return;
        }
        if (grounds.getHasIntroductoryDemotedOtherGroundsForPossession() != VerticalYesNo.YES) {
            requireText(errors, "noGrounds", reasons.getNoGrounds(), REASON_MAX);
            return;
        }
        validateIntroductoryDemotedOtherGrounds(grounds, reasons, errors);
        if (contains(grounds.getIntroductoryDemotedOrOtherGrounds(), IntroductoryDemotedOrOtherGrounds.OTHER)) {
            requireText(errors, "introGrounds_OtherGroundDescription", grounds.getOtherGroundDescription(), REASON_MAX);
        }
    }

    private static void validateOtherTenancyGrounds(CitizenPossessionClaim claim, List<String> errors) {
        IntroductoryDemotedOtherGroundsForPossession grounds = Optional.ofNullable(
            claim.getIntroductoryDemotedOrOtherGroundsForPossession())
            .orElseGet(IntroductoryDemotedOtherGroundsForPossession::new);
        IntroductoryDemotedOtherGroundReason reasons =
            Optional.ofNullable(claim.getIntroductoryDemotedOtherGroundReason())
            .orElseGet(IntroductoryDemotedOtherGroundReason::new);
        validateIntroductoryDemotedOtherGrounds(grounds, reasons, errors);
    }

    private static void validateIntroductoryDemotedOtherGrounds(IntroductoryDemotedOtherGroundsForPossession grounds,
                                                                IntroductoryDemotedOtherGroundReason reasons,
                                                                List<String> errors) {
        Set<IntroductoryDemotedOrOtherGrounds> chosen = grounds.getIntroductoryDemotedOrOtherGrounds();
        if (CollectionUtils.isEmpty(chosen) || chosen.stream().anyMatch(Objects::isNull)) {
            errors.add(required("introGrounds_IntroductoryDemotedOrOtherGrounds"));
            return;
        }
        chosen.stream().sorted().forEach(ground -> {
            switch (ground) {
                case ANTI_SOCIAL -> requireText(errors, "antiSocialBehaviourGround",
                                                reasons.getAntiSocialBehaviourGround(), REASON_MAX);
                case BREACH_OF_THE_TENANCY -> requireText(errors, "breachOfTheTenancyGround",
                                                          reasons.getBreachOfTheTenancyGround(), REASON_MAX);
                case ABSOLUTE_GROUNDS -> requireText(errors, "absoluteGrounds", reasons.getAbsoluteGrounds(),
                                                     REASON_MAX);
                case OTHER -> requireText(errors, "otherGround", reasons.getOtherGround(), REASON_MAX);
                case RENT_ARREARS -> { }
            }
        });
    }

    private static void validateWalesGrounds(CitizenPossessionClaim claim, List<String> errors) {
        boolean secure = claim.isSecureContract();
        String prefix = secure ? "secureGroundsWales_" : "possessionGroundsWales_";
        Set<PrivateLandlordDiscretionaryGroundWales> discretionary;
        Set<? extends Enum<?>> mandatory;
        Set<EstateManagementGroundsWales> estate;
        String othersDetails;
        if (secure) {
            SecureContractGroundsForPossessionWales grounds = Optional.ofNullable(
                claim.getSecureContractGroundsForPossessionWales())
                .orElseGet(SecureContractGroundsForPossessionWales::new);
            discretionary = grounds.getPrivateLandlordDiscretionaryGrounds();
            mandatory = grounds.getMandatoryGrounds();
            estate = grounds.getEstateManagementGrounds();
            othersDetails = grounds.getPrivateLandlordOtherGroundsDetails();
        } else {
            GroundsForPossessionWales grounds = Optional.ofNullable(claim.getGroundsForPossessionWales())
                .orElseGet(GroundsForPossessionWales::new);
            discretionary = grounds.getPrivateLandlordDiscretionaryGrounds();
            mandatory = grounds.getMandatoryGrounds();
            estate = grounds.getEstateManagementGrounds();
            othersDetails = grounds.getPrivateLandlordOtherGroundsDetails();
        }
        if (CollectionUtils.isEmpty(discretionary) && CollectionUtils.isEmpty(mandatory)) {
            errors.add(required("grounds"));
            return;
        }
        if (contains(discretionary, PrivateLandlordDiscretionaryGroundWales.OTHERS)) {
            requireText(errors, prefix + "PrivateLandlordOtherGroundsDetails", othersDetails, REASON_MAX);
        }
        boolean section160 =
            contains(discretionary, PrivateLandlordDiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160);
        if (section160 && CollectionUtils.isEmpty(estate)) {
            errors.add(required(prefix + "EstateManagementGrounds"));
        }
        final GroundsReasonsWales reasons = Optional.ofNullable(claim.getGroundsReasonsWales())
            .orElseGet(GroundsReasonsWales::new);
        List<Enum<?>> needingReasons = new ArrayList<>();
        Optional.ofNullable(discretionary).ifPresent(needingReasons::addAll);
        if (section160 && estate != null) {
            needingReasons.addAll(estate);
        }
        Optional.ofNullable(mandatory).ifPresent(needingReasons::addAll);
        needingReasons.stream().filter(Objects::nonNull).forEach(ground -> WalesGroundReasonFields
            .forGround(ground, secure)
            .ifPresent(field -> requireText(errors, "wales" + StringUtils.capitalize(field.name()),
                                            field.getter().apply(reasons), REASON_MAX)));
    }

    private static <E, G> void addGrounds(Set<G> into, Set<E> chosen, Function<E, G> ground) {
        if (chosen != null) {
            chosen.stream().filter(Objects::nonNull).map(ground).filter(Objects::nonNull).forEach(into::add);
        }
    }

    private static <T> boolean contains(Set<T> chosen, T value) {
        return chosen != null && chosen.contains(value);
    }

    // The reason field of a ground: ground1A for Ground 1A
    private static String reasonFieldName(Enum<?> ground) {
        return "Ground" + ground.name().replaceFirst(".*GROUND_", "");
    }

    private static void validateNotice(CitizenPossessionClaim claim, List<String> errors) {
        boolean wales = claim.isWales();
        WalesNoticeDetails walesNotice = claim.getWalesNoticeDetails();
        YesOrNo served = wales
            ? Optional.ofNullable(walesNotice).map(WalesNoticeDetails::getNoticeServed).orElse(null)
            : claim.getNoticeServed();
        if (served == null) {
            errors.add(required(wales ? "walesNoticeServed" : "noticeServed"));
            return;
        }
        NoticeServedDetails details = claim.getNoticeServedDetails();
        if (served == YesOrNo.YES) {
            if (wales) {
                requireText(errors, "walesTypeOfNoticeServed", walesNotice.getTypeOfNoticeServed(),
                            WALES_NOTICE_TYPE_MAX);
            }
            validateServedNotice(details, wales, errors);
        } else if (wales) {
            maxLength(errors, "walesNoticeStatement", walesNotice.getNoticeStatement(), REASON_MAX);
        } else {
            maxLength(errors, "noticeNotServedReason", claim.getNoticeNotServedReason(), REASON_MAX);
        }
        if (details == null) {
            return;
        }
        maxLength(errors, "notice_UnableToUploadReason", details.getUnableToUploadReason(), REASON_MAX);
        maxLength(errors, "notice_PersonName", details.getPersonName(), SHORT_TEXT_MAX);
        maxLength(errors, "notice_EmailAddress", details.getEmailAddress(), EMAIL_MAX);
        maxLength(errors, "notice_OtherElectronicExplanation", details.getOtherElectronicExplanation(),
                  SHORT_TEXT_MAX);
        maxLength(errors, "notice_OtherExplanation", details.getOtherExplanation(), SHORT_TEXT_MAX);
        if (details.getNoticeType() == NoticeType.OTHER) {
            requireText(errors, "notice_OtherNoticeTypeDetails", details.getOtherNoticeTypeDetails(),
                        NAME_MAX);
        } else {
            maxLength(errors, "notice_OtherNoticeTypeDetails", details.getOtherNoticeTypeDetails(),
                      NAME_MAX);
        }
    }

    private static void validateServedNotice(NoticeServedDetails details, boolean wales, List<String> errors) {
        if (!wales && (details == null || details.getNoticeType() == null)) {
            errors.add(required("notice_NoticeType"));
        }
        Set<NoticeServiceMethod> methods = details == null ? null : details.getServiceMethods();
        if (methods == null || methods.isEmpty() || methods.stream().anyMatch(Objects::isNull)) {
            errors.add(required("notice_ServiceMethods"));
        }
        if (methods == null) {
            return;
        }
        methods.stream().filter(Objects::nonNull).sorted().forEach(method -> {
            switch (method) {
                case FIRST_CLASS_POST -> requireDate(errors, "notice_PostedDate", details.getPostedDate());
                case DELIVERED_PERMITTED_PLACE ->
                    requireDate(errors, "notice_DeliveredDate", details.getDeliveredDate());
                case PERSONALLY_HANDED -> {
                    requirePresent(errors, "notice_PersonName", details.getPersonName());
                    requireDate(errors, "notice_HandedOverDate", details.getHandedOverDate());
                }
                case EMAIL -> {
                    requirePresent(errors, "notice_EmailAddress", details.getEmailAddress());
                    requireDate(errors, "notice_EmailSentDate", details.getEmailSentDate());
                }
                case OTHER_ELECTRONIC -> {
                    requirePresent(errors, "notice_OtherElectronicExplanation",
                                   details.getOtherElectronicExplanation());
                    requireDate(errors, "notice_OtherElectronicDate", details.getOtherElectronicDate());
                }
                case OTHER -> {
                    requirePresent(errors, "notice_OtherExplanation", details.getOtherExplanation());
                    requireDate(errors, "notice_OtherDate", details.getOtherDate());
                }
            }
        });
    }

    // Length is checked for every notice field in validateNotice, served or not
    private static void requirePresent(List<String> errors, String path, String value) {
        if (StringUtils.isBlank(value)) {
            errors.add(required(path));
        }
    }

    private static boolean fitsIn(String value, int max) {
        return StringUtils.isNotBlank(value) && value.length() <= max;
    }

    private static void requireDate(List<String> errors, String path, LocalDate date) {
        if (date == null) {
            errors.add(required(path));
        }
    }

    private static void validateRentArrears(CitizenPossessionClaim claim, List<String> errors) {
        RentArrearsSection rentArrears = claim.getRentArrears();
        if (claim.hasRentArrearsGround()) {
            if (rentArrears == null || rentArrears.getTotal() == null) {
                errors.add(required("rentArrears_Total"));
            }
            requireRent(claim, errors);
            if (claim.noticeWasServed()
                && (rentArrears == null || rentArrears.getArrearsAtNoticeDate() == null)) {
                errors.add(required("rentArrears_ArrearsAtNoticeDate"));
            }
        }
        if (rentArrears != null) {
            maxLength(errors, "rentArrears_RecoveryAttemptDetails", rentArrears.getRecoveryAttemptDetails(),
                      REASON_MAX);
        }
    }

    private static void requireRent(CitizenPossessionClaim claim, List<String> errors) {
        RentDetails rent = claim.getRentDetails();
        CitizenClaimRentStatement statement = Optional.ofNullable(claim.getRentStatement())
            .orElseGet(CitizenClaimRentStatement::new);
        boolean createsStatement = claim.getRentArrears() != null
            && claim.getRentArrears().getProofType() == RentArrearsProofType.TABLE;
        if (rent == null || rent.getCurrentRent() == null) {
            errors.add(required("rentDetails_CurrentRent"));
        }
        if (rent == null || rent.getFrequency() == null) {
            errors.add(required("rentDetails_Frequency"));
        } else if (rent.getFrequency() == RentPaymentFrequency.OTHER) {
            requireRentInterval(statement, createsStatement, errors);
        } else if (rent.getFrequency() == RentPaymentFrequency.WEEKLY && createsStatement
            && statement.getRentDueWeekday() == null) {
            errors.add(required("rentStatement.rentDueWeekday"));
        }
    }

    private static void requireRentInterval(CitizenClaimRentStatement statement, boolean createsStatement,
                                            List<String> errors) {
        if (statement.getRentPaymentPattern() == null) {
            errors.add(required("rentStatement.rentPaymentPattern"));
        } else if (statement.getRentPaymentPattern() == CitizenClaimRentPaymentPattern.FIXED_INTERVALS) {
            Integer count = statement.getRentIntervalCount();
            // The daily rent is worked out from any count given, so one under 1 is refused whatever the proof
            if (createsStatement && count == null || count != null && count < 1) {
                errors.add(required("rentStatement.rentIntervalCount"));
            }
            if (createsStatement && statement.getRentIntervalUnit() == null) {
                errors.add(required("rentStatement.rentIntervalUnit"));
            }
        }
    }

    private static void validateCircumstances(CitizenPossessionClaim claim, List<String> errors) {
        maxLength(errors, "defendantCircumstancesInfo", claim.getDefendantCircumstancesInfo(), CIRCUMSTANCES_MAX);
        if (claim.getClaimantCircumstances() != null) {
            maxLength(errors, "claimantCircumstances.claimantCircumstancesDetails",
                      claim.getClaimantCircumstances().getClaimantCircumstancesDetails(), CIRCUMSTANCES_MAX);
        }
    }

    private static void validateHelpWithFees(CitizenClaimHelpWithFees helpWithFees, List<String> errors) {
        if (helpWithFees == null || helpWithFees.getNeedHwf() == null) {
            errors.add(required("helpWithFees.needHwf"));
            return;
        }
        if (helpWithFees.getNeedHwf() != VerticalYesNo.YES) {
            return;
        }
        if (helpWithFees.getAppliedForHwf() == null) {
            errors.add(required("helpWithFees.appliedForHwf"));
        } else if (helpWithFees.getAppliedForHwf() == VerticalYesNo.NO) {
            errors.add(MUST_APPLY_FOR_HELP_WITH_FEES);
        } else {
            requireText(errors, "helpWithFees.hwfReference", helpWithFees.getHwfReference(),
                        CitizenClaimHelpWithFees.HWF_REFERENCE_MAX);
            requireHwfReferenceFormat(errors, helpWithFees.getHwfReference());
        }
    }

    private static void requireHwfReferenceFormat(List<String> errors, String reference) {
        if (StringUtils.isNotBlank(reference)
            && reference.length() <= CitizenClaimHelpWithFees.HWF_REFERENCE_MAX
            && !HWF_REFERENCE.matcher(StringUtils.deleteWhitespace(reference)).matches()) {
            errors.add("INVALID_FORMAT:helpWithFees.hwfReference");
        }
    }

    private static void validateOtherInformation(CitizenPossessionClaim claim, List<String> errors) {
        if (claim.getLanguageUsed() == null) {
            errors.add(required("languageUsed"));
            return;
        }
        if (claim.getAdditionalReasonsForPossession() != null) {
            maxLength(errors, "additionalReasonsForPossession.reasons",
                      claim.getAdditionalReasonsForPossession().getReasons(), OTHER_REASONS_MAX);
        }
    }

    private static void validateStatementOfTruth(StatementOfTruthDetails statementOfTruth, List<String> errors) {
        if (statementOfTruth == null || statementOfTruth.getAgreementClaimant() == null
            || !statementOfTruth.getAgreementClaimant().contains(StatementOfTruthAgreementClaimant.BELIEVE_TRUE)) {
            errors.add(required("statementOfTruth.agreementClaimant"));
            return;
        }
        requireText(errors, "statementOfTruth.fullNameParty", statementOfTruth.getFullNameParty(), 100);
        maxLength(errors, "statementOfTruth.positionParty", statementOfTruth.getPositionParty(), 100);
    }

    private static void requireText(List<String> errors, String path, String value, int max) {
        if (StringUtils.isBlank(value)) {
            errors.add(required(path));
        } else {
            maxLength(errors, path, value, max);
        }
    }

    private static void requirePrefix(List<String> errors, String path, String value, String prefix) {
        if (StringUtils.isNotBlank(value) && !StringUtils.startsWithIgnoreCase(value.trim(), prefix)) {
            errors.add("INVALID_FORMAT:" + path);
        }
    }

    private static void maxLength(List<String> errors, String path, String value, int max) {
        if (value != null && value.length() > max) {
            errors.add("TOO_LONG:" + path);
        }
    }

    /**
     * Address fields longer than the address table's columns, as TOO_LONG errors.
     */
    public static List<String> validateAddressLengths(String path, AddressUK address) {
        List<String> errors = new ArrayList<>();
        if (address == null) {
            return errors;
        }
        maxLength(errors, path + ".AddressLine1", address.getAddressLine1(), ADDRESS_LINE_MAX);
        maxLength(errors, path + ".AddressLine2", address.getAddressLine2(), ADDRESS_LINE_MAX);
        maxLength(errors, path + ".AddressLine3", address.getAddressLine3(), ADDRESS_LINE_MAX);
        maxLength(errors, path + ".PostTown", address.getPostTown(), ADDRESS_LINE_MAX);
        maxLength(errors, path + ".County", address.getCounty(), ADDRESS_LINE_MAX);
        maxLength(errors, path + ".Country", address.getCountry(), ADDRESS_LINE_MAX);
        maxLength(errors, path + ".PostCode", address.getPostCode(), POSTCODE_MAX);
        return errors;
    }

    /**
     * REQUIRED errors for a missing address, or for its first line or postcode.
     */
    public static List<String> requireAddress(String path, AddressUK address) {
        List<String> errors = new ArrayList<>();
        if (address == null) {
            errors.add(required(path));
            return errors;
        }
        if (StringUtils.isBlank(address.getAddressLine1())) {
            errors.add(required(path + ".AddressLine1"));
        }
        if (StringUtils.isBlank(address.getPostCode())) {
            errors.add(required(path + ".PostCode"));
        }
        return errors;
    }

    private static String required(String path) {
        return "REQUIRED:" + path;
    }

}
