package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.CitizenClaimRentProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNotice;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimOtherInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNoticeMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNoticeType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentArrears;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPaymentPattern;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimSubmission;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimServiceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWhoIsClaiming;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
        validateNotice(claim.getNotice(), claim.isWales(), errors);
        validateRentArrears(claim, errors);
        validateCircumstances(claim.getCircumstances(), errors);
        validateHelpWithFees(claim.getHelpWithFees(), errors);
        validateOtherInformation(claim.getOtherInformation(), errors);
        validateSubmission(claim.getSubmission(), errors);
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
                                       Optional.ofNullable(claim.getTenancy()).orElseGet(CitizenClaimTenancy::new),
                                       errors);
            return;
        }
        TenancyLicenceDetails tenancy = claim.getTenancyLicenceDetails();
        if (tenancy == null || tenancy.getPrivateLandlordTypeOfTenancyLicence() == null) {
            errors.add(required("tenancyLicenceDetails.PrivateLandlordTypeOfTenancyLicence"));
            return;
        }
        if (tenancy.getPrivateLandlordTypeOfTenancyLicence() == PrivateLandlordTenancyLicenceType.OTHER) {
            requireText(errors, "tenancyLicenceDetails.DetailsOfOtherTypeOfTenancyLicence",
                        tenancy.getDetailsOfOtherTypeOfTenancyLicence(), REASON_MAX);
        }
        maxLength(errors, "tenancyLicenceDetails.ReasonsForNoTenancyLicenceDocuments",
                  tenancy.getReasonsForNoTenancyLicenceDocuments(), REASON_MAX);
    }

    private static void validateOccupationContract(OccupationLicenceDetailsWales contract, CitizenClaimTenancy tenancy,
                                                   List<String> errors) {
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
        validateRequiredDocument(errors, "tenancy.hasEnergyPerformanceCertificate",
                                 tenancy.getHasEnergyPerformanceCertificate(),
                                 "tenancy.noEnergyPerformanceCertificateReason",
                                 tenancy.getNoEnergyPerformanceCertificateReason());
        validateRequiredDocument(errors, "tenancy.hasGasSafetyReport", tenancy.getHasGasSafetyReport(),
                                 "tenancy.noGasSafetyReportReason", tenancy.getNoGasSafetyReportReason());
        validateRequiredDocument(errors, "tenancy.hasElectricalInstallationConditionReport",
                                 tenancy.getHasElectricalInstallationConditionReport(),
                                 "tenancy.noElectricalInstallationConditionReason",
                                 tenancy.getNoElectricalInstallationConditionReason());
        validateServedDocument(errors, "tenancy.energyPerformance", tenancy.getEnergyPerformanceServed(),
                               tenancy.getNoEnergyPerformanceServedReason(), tenancy.getEnergyPerformanceService());
        validateServedDocument(errors, "tenancy.gasSafetyReport", tenancy.getGasSafetyReportServed(),
                               tenancy.getNoGasSafetyReportServedReason(), tenancy.getGasSafetyReportService());
        validateServedDocument(errors, "tenancy.electricalInstallation", tenancy.getElectricalInstallationServed(),
                               tenancy.getNoElectricalInstallationServedReason(),
                               tenancy.getElectricalInstallationService());
        validateWrittenTerms(tenancy, errors);
        validateRentSmartWales(tenancy, errors);
        validateDepositAndHmo(tenancy, errors);
    }

    private static void validateServedDocument(List<String> errors, String path, VerticalYesNo served,
                                               String reason, CitizenClaimServiceDetails service) {
        if (served == null) {
            errors.add(required(path + "Served"));
        } else if (served == VerticalYesNo.NO) {
            requireText(errors, path + "NotServedReason", reason, REASON_MAX);
        } else {
            validateService(errors, path + "Service", service);
        }
    }

    private static void validateWrittenTerms(CitizenClaimTenancy tenancy, List<String> errors) {
        if (tenancy.getWrittenTermsServed() == null) {
            errors.add(required("tenancy.writtenTermsServed"));
            return;
        }
        if (tenancy.getWrittenTermsServed() != VerticalYesNo.YES) {
            return;
        }
        validateService(errors, "tenancy.writtenTermsService", tenancy.getWrittenTermsService());
        if (tenancy.getWrittenTermsAvailable() == null) {
            errors.add(required("tenancy.writtenTermsAvailable"));
        } else if (tenancy.getWrittenTermsAvailable() == VerticalYesNo.NO) {
            requireText(errors, "tenancy.noWrittenTermsReason", tenancy.getNoWrittenTermsReason(), REASON_MAX);
        }
    }

    private static void validateRentSmartWales(CitizenClaimTenancy tenancy, List<String> errors) {
        if (tenancy.getRentSmartWalesLicensed() == null) {
            errors.add(required("tenancy.rentSmartWalesLicensed"));
        } else if (tenancy.getRentSmartWalesLicensed() == VerticalYesNo.YES) {
            requireText(errors, "tenancy.landlordRegistrationNumber", tenancy.getLandlordRegistrationNumber(),
                        RENT_SMART_WALES_NUMBER_MAX);
            requirePrefix(errors, "tenancy.landlordRegistrationNumber", tenancy.getLandlordRegistrationNumber(),
                          LANDLORD_REGISTRATION_PREFIX);
        } else if (tenancy.getLicensedAgentAppointed() == null) {
            errors.add(required("tenancy.licensedAgentAppointed"));
        } else if (tenancy.getLicensedAgentAppointed() == VerticalYesNo.YES) {
            requireText(errors, "tenancy.licensedAgentName", tenancy.getLicensedAgentName(), NAME_MAX);
            requireText(errors, "tenancy.licensedAgentRegistrationNumber",
                        tenancy.getLicensedAgentRegistrationNumber(), RENT_SMART_WALES_NUMBER_MAX);
            requirePrefix(errors, "tenancy.licensedAgentRegistrationNumber",
                          tenancy.getLicensedAgentRegistrationNumber(), AGENT_LICENCE_PREFIX);
        }
    }

    private static void validateDepositAndHmo(CitizenClaimTenancy tenancy, List<String> errors) {
        if (tenancy.getDepositReceived() == null) {
            errors.add(required("tenancy.depositReceived"));
        } else if (tenancy.getDepositReceived() == VerticalYesNo.YES) {
            if (tenancy.getDepositProtected() == null) {
                errors.add(required("tenancy.depositProtected"));
            } else if (tenancy.getDepositProtected() == VerticalYesNo.YES) {
                requireText(errors, "tenancy.depositSchemeNumber", tenancy.getDepositSchemeNumber(), NAME_MAX);
            } else {
                requireText(errors, "tenancy.depositNotProtectedReason", tenancy.getDepositNotProtectedReason(),
                            REASON_MAX);
            }
        }
        if (tenancy.getHouseInMultipleOccupation() == null) {
            errors.add(required("tenancy.houseInMultipleOccupation"));
        } else if (tenancy.getHouseInMultipleOccupation() == VerticalYesNo.YES) {
            if (tenancy.getHmoLicenceAvailable() == null) {
                errors.add(required("tenancy.hmoLicenceAvailable"));
            } else if (tenancy.getHmoLicenceAvailable() == VerticalYesNo.NO) {
                requireText(errors, "tenancy.noHmoLicenceReason", tenancy.getNoHmoLicenceReason(), REASON_MAX);
            }
        }
    }

    /**
     * The ways a document was served, each with its date and details, as for serving notice.
     */
    private static void validateService(List<String> errors, String path, CitizenClaimServiceDetails service) {
        Set<CitizenClaimNoticeMethod> methods = service != null ? service.getMethods() : null;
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
                case PERMITTED_PLACE -> requireDate(errors, path + ".deliveredDate", service.getDeliveredDate());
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
            return;
        }
        if (claim.isWales()) {
            validateWalesGrounds(claim, errors);
            return;
        }
        CitizenClaimGrounds grounds = claim.getGrounds();
        if (claim.isExcludedTenancy()) {
            validateExcludedGrounds(claim, errors);
            return;
        }
        if (claim.isRegulatedTenancy()) {
            validateRegulatedGrounds(claim, errors);
            return;
        }
        Set<PrivateLandlordAssuredGround> allGrounds = grounds == null ? Set.of() : grounds.allGrounds();
        if (grounds == null || allGrounds.isEmpty()) {
            errors.add(required("grounds"));
            return;
        }

        Set<PrivateLandlordAssuredGround> rentArrearsGrounds = grounds.getRentArrearsGrounds();
        if (rentArrearsGrounds != null) {
            if (rentArrearsGrounds.stream().anyMatch(Objects::isNull)) {
                errors.add(required("grounds.rentArrearsGrounds"));
            }
            if (rentArrearsGrounds.stream().filter(Objects::nonNull).anyMatch(ground -> !ground.isRentArrears())) {
                errors.add(RENT_ARREARS_GROUND_NOT_ALLOWED);
            }
        }
        Set<PrivateLandlordAssuredGround> otherGrounds = grounds.getOtherGrounds();
        if (otherGrounds != null) {
            if (otherGrounds.stream().anyMatch(Objects::isNull)) {
                errors.add(required("grounds.otherGrounds"));
            }
        }

        if (allGrounds.stream().anyMatch(PrivateLandlordAssuredGround::isRentArrears)) {
            CitizenClaimRentArrears rentArrears = claim.getRentArrears();
            if (rentArrears == null || rentArrears.getCurrentArrears() == null) {
                errors.add(required("rentArrears.currentArrears"));
            }
        }

        if (allGrounds.contains(PrivateLandlordAssuredGround.OTHER)) {
            requireText(errors, "grounds.otherGroundsDetails", grounds.getOtherGroundsDetails(), REASON_MAX);
        }

        Map<PrivateLandlordAssuredGround, String> reasons = grounds.reasonsByGround();
        allGrounds.stream()
            .filter(ground -> !ground.isRentArrears() && ground != PrivateLandlordAssuredGround.OTHER)
            .forEach(ground -> requireText(errors, "grounds.groundReasons." + ground.name(), reasons.get(ground),
                                           REASON_MAX));
    }

    private static void validateExcludedGrounds(CitizenPossessionClaim claim, List<String> errors) {
        CitizenClaimGrounds grounds = claim.getGrounds();
        if (grounds == null || grounds.getHasExcludedGrounds() == null) {
            errors.add(required("grounds.hasExcludedGrounds"));
            return;
        }
        if (grounds.getHasExcludedGrounds() == VerticalYesNo.YES) {
            Set<IntroductoryDemotedOrOtherGrounds> chosen = grounds.getExcludedGrounds();
            if (chosen == null || chosen.isEmpty() || chosen.stream().anyMatch(Objects::isNull)) {
                errors.add(required("grounds.excludedGrounds"));
            } else {
                if (chosen.contains(IntroductoryDemotedOrOtherGrounds.OTHER)) {
                    requireText(errors, "grounds.excludedOtherGroundDetails", grounds.getExcludedOtherGroundDetails(),
                                REASON_MAX);
                }
                if (chosen.contains(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS)) {
                    CitizenClaimRentArrears rentArrears = claim.getRentArrears();
                    if (rentArrears == null || rentArrears.getCurrentArrears() == null) {
                        errors.add(required("rentArrears.currentArrears"));
                    }
                }
            }
        }
        requireText(errors, "grounds.excludedReason", grounds.getExcludedReason(), REASON_MAX);
    }

    private static void validateRegulatedGrounds(CitizenPossessionClaim claim, List<String> errors) {
        CitizenClaimGrounds grounds = claim.getGrounds();
        if (grounds == null) {
            errors.add(required("grounds"));
            return;
        }
        if (grounds.getRegulatedGrounds() != null && grounds.getRegulatedGrounds().stream().anyMatch(Objects::isNull)) {
            errors.add(required("grounds.regulatedGrounds"));
        }
        Set<PrivateLandlordRegulatedGround> chosen = grounds.chosenRegulatedGrounds();
        boolean other = grounds.hasOtherGround();
        if (chosen.isEmpty() && !other) {
            errors.add(required("grounds"));
            return;
        }

        if (chosen.contains(PrivateLandlordRegulatedGround.REGULATED_GROUND_1)
            && grounds.getHasRentArrearsGrounds() == null) {
            errors.add(required("grounds.hasRentArrearsGrounds"));
        }
        if (grounds.hasRegulatedRentArrearsGround()) {
            CitizenClaimRentArrears rentArrears = claim.getRentArrears();
            if (rentArrears == null || rentArrears.getCurrentArrears() == null) {
                errors.add(required("rentArrears.currentArrears"));
            }
        }
        if (other) {
            requireText(errors, "grounds.otherGroundsDetails", grounds.getOtherGroundsDetails(), REASON_MAX);
        }

        Map<PrivateLandlordRegulatedGround, String> reasons = grounds.regulatedReasonsByGround();
        chosen.forEach(ground -> requireText(errors, "grounds.regulatedGroundReasons." + ground.name(),
                                             reasons.get(ground), REASON_MAX));
    }

    private static void validateWalesGrounds(CitizenPossessionClaim claim, List<String> errors) {
        CitizenClaimGrounds grounds = claim.getGrounds();
        if (grounds == null) {
            errors.add(required("grounds"));
            return;
        }
        Set<String> chosen = grounds.walesGroundCodes();
        boolean other = grounds.getOtherGrounds() != null
            && grounds.getOtherGrounds().contains(PrivateLandlordAssuredGround.OTHER);
        if (chosen.isEmpty() && !other) {
            errors.add(required("grounds"));
            return;
        }

        if (grounds.hasWalesRentArrearsGround()) {
            CitizenClaimRentArrears rentArrears = claim.getRentArrears();
            if (rentArrears == null || rentArrears.getCurrentArrears() == null) {
                errors.add(required("rentArrears.currentArrears"));
            }
        }
        if (other) {
            requireText(errors, "grounds.otherGroundsDetails", grounds.getOtherGroundsDetails(), REASON_MAX);
        }
        if (chosen.contains(DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160.name())
            && grounds.chosenEstateManagementGrounds().isEmpty()) {
            errors.add(required("grounds.walesEstateManagementGrounds"));
        }
        if (claim.isSecureContract() && grounds.getWalesMandatoryGrounds() != null
            && grounds.getWalesMandatoryGrounds().stream()
                .anyMatch(ground -> ground == null || !CitizenClaimGrounds.isOfferedOnSecureContract(ground))) {
            errors.add(required("grounds.walesMandatoryGrounds"));
        }

        Map<String, String> reasons = grounds.walesReasonsByGround();
        grounds.walesGroundCodesNeedingReasons()
            .forEach(code -> requireText(errors, "grounds.walesGroundReasons." + code, reasons.get(code),
                                         REASON_MAX));
    }

    private static void validateOtherTenancyGrounds(CitizenPossessionClaim claim, List<String> errors) {
        CitizenClaimGrounds grounds = claim.getGrounds();
        Set<IntroductoryDemotedOrOtherGrounds> chosen =
            grounds == null ? Set.of() : grounds.chosenOtherTenancyGrounds();
        if (grounds == null || chosen.isEmpty()) {
            errors.add(required("grounds.otherTenancyGrounds"));
            return;
        }
        if (chosen.contains(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS)) {
            CitizenClaimRentArrears rentArrears = claim.getRentArrears();
            if (rentArrears == null || rentArrears.getCurrentArrears() == null) {
                errors.add(required("rentArrears.currentArrears"));
            }
        }
        Map<IntroductoryDemotedOrOtherGrounds, String> reasons = grounds.otherTenancyReasonsByGround();
        chosen.stream()
            .filter(ground -> ground != IntroductoryDemotedOrOtherGrounds.RENT_ARREARS)
            .forEach(ground -> requireText(errors, "grounds.otherTenancyGroundReasons." + ground.name(),
                                           reasons.get(ground), REASON_MAX));
    }

    private static void validateNotice(CitizenClaimNotice notice, boolean wales, List<String> errors) {
        if (notice == null || notice.getNoticeServed() == null) {
            errors.add(required("notice.noticeServed"));
            return;
        }
        if (notice.getNoticeServed() == VerticalYesNo.YES) {
            validateServedNotice(notice, wales, errors);
        } else {
            maxLength(errors, "notice.noNoticeReason", notice.getNoNoticeReason(), REASON_MAX);
        }
        maxLength(errors, "notice.noticeUnavailableReason", notice.getNoticeUnavailableReason(), REASON_MAX);
        maxLength(errors, "notice.handedToName", notice.getHandedToName(), SHORT_TEXT_MAX);
        maxLength(errors, "notice.emailedTo", notice.getEmailedTo(), EMAIL_MAX);
        maxLength(errors, "notice.otherElectronicDetails", notice.getOtherElectronicDetails(), SHORT_TEXT_MAX);
        maxLength(errors, "notice.otherMethodDetails", notice.getOtherMethodDetails(), SHORT_TEXT_MAX);
        if (notice.getNoticeType() == CitizenClaimNoticeType.OTHER) {
            requireText(errors, "notice.noticeTypeOther", notice.getNoticeTypeOther(), NAME_MAX);
        } else {
            maxLength(errors, "notice.noticeTypeOther", notice.getNoticeTypeOther(), NAME_MAX);
        }
    }

    private static void validateServedNotice(CitizenClaimNotice notice, boolean wales, List<String> errors) {
        if (wales) {
            requireText(errors, "notice.walesNoticeType", notice.getWalesNoticeType(), NAME_MAX);
        } else if (notice.getNoticeType() == null) {
            errors.add(required("notice.noticeType"));
        }
        Set<CitizenClaimNoticeMethod> methods = notice.getNoticeMethods();
        if (methods == null || methods.isEmpty() || methods.stream().anyMatch(Objects::isNull)) {
            errors.add(required("notice.noticeMethods"));
        }
        if (methods == null) {
            return;
        }
        methods.stream().filter(Objects::nonNull).sorted().forEach(method -> {
            switch (method) {
                case FIRST_CLASS_POST -> requireDate(errors, "notice.postedDate", notice.getPostedDate());
                case PERMITTED_PLACE -> requireDate(errors, "notice.deliveredDate", notice.getDeliveredDate());
                case PERSONALLY_HANDED -> {
                    requirePresent(errors, "notice.handedToName", notice.getHandedToName());
                    requireDate(errors, "notice.handedDate", notice.getHandedDate());
                }
                case EMAIL -> {
                    requirePresent(errors, "notice.emailedTo", notice.getEmailedTo());
                    requireDate(errors, "notice.emailedDate", notice.getEmailedDate());
                }
                case OTHER_ELECTRONIC -> {
                    requirePresent(errors, "notice.otherElectronicDetails", notice.getOtherElectronicDetails());
                    requireDate(errors, "notice.otherElectronicDate", notice.getOtherElectronicDate());
                }
                case OTHER -> {
                    requirePresent(errors, "notice.otherMethodDetails", notice.getOtherMethodDetails());
                    requireDate(errors, "notice.otherMethodDate", notice.getOtherMethodDate());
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
        CitizenClaimRentArrears rentArrears = claim.getRentArrears();
        if (claim.hasRentArrearsGround()) {
            requireRent(rentArrears, errors);
            if (claim.getNotice() != null
                && claim.getNotice().getNoticeServed() == VerticalYesNo.YES
                && (rentArrears == null || rentArrears.getArrearsAtNoticeDate() == null)) {
                errors.add(required("rentArrears.arrearsAtNoticeDate"));
            }
        }
        if (rentArrears == null) {
            return;
        }
        maxLength(errors, "rentArrears.otherFrequencyDetails", rentArrears.getOtherFrequencyDetails(), NAME_MAX);
        maxLength(errors, "rentArrears.recoverySteps", rentArrears.getRecoverySteps(), REASON_MAX);
    }

    private static void requireRent(CitizenClaimRentArrears rentArrears, List<String> errors) {
        if (rentArrears == null || rentArrears.getRentAmount() == null) {
            errors.add(required("rentArrears.rentAmount"));
        }
        if (rentArrears == null || rentArrears.getRentFrequency() == null) {
            errors.add(required("rentArrears.rentFrequency"));
        } else if (rentArrears.getRentFrequency() == RentPaymentFrequency.OTHER) {
            requireRentInterval(rentArrears, errors);
        } else if (rentArrears.getRentFrequency() == RentPaymentFrequency.WEEKLY
            && rentArrears.getProofType() == CitizenClaimRentProofType.TABLE
            && rentArrears.getRentDueWeekday() == null) {
            errors.add(required("rentArrears.rentDueWeekday"));
        }
    }

    private static void requireRentInterval(CitizenClaimRentArrears rentArrears, List<String> errors) {
        if (rentArrears.getRentPaymentPattern() == null) {
            errors.add(required("rentArrears.rentPaymentPattern"));
        } else if (rentArrears.getRentPaymentPattern() == CitizenClaimRentPaymentPattern.FIXED_INTERVALS) {
            boolean createsStatement = rentArrears.getProofType() == CitizenClaimRentProofType.TABLE;
            Integer count = rentArrears.getRentIntervalCount();
            // The daily rent is worked out from any count given, so one under 1 is refused whatever the proof
            if (createsStatement && count == null || count != null && count < 1) {
                errors.add(required("rentArrears.rentIntervalCount"));
            }
            if (createsStatement && rentArrears.getRentIntervalUnit() == null) {
                errors.add(required("rentArrears.rentIntervalUnit"));
            }
        }
    }

    private static void validateCircumstances(CitizenClaimCircumstances circumstances, List<String> errors) {
        if (circumstances == null) {
            return;
        }
        maxLength(errors, "circumstances.defendantCircumstances",
                  circumstances.getDefendantCircumstances(), CIRCUMSTANCES_MAX);
        maxLength(errors, "circumstances.claimantCircumstances",
                  circumstances.getClaimantCircumstances(), CIRCUMSTANCES_MAX);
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

    private static void validateOtherInformation(CitizenClaimOtherInformation otherInformation, List<String> errors) {
        if (otherInformation == null || otherInformation.getLanguageUsed() == null) {
            errors.add(required("otherInformation.languageUsed"));
            return;
        }
        maxLength(errors, "otherInformation.otherReasonsDetail",
                  otherInformation.getOtherReasonsDetail(), OTHER_REASONS_MAX);
    }

    private static void validateSubmission(CitizenClaimSubmission submission, List<String> errors) {
        if (submission == null || submission.getStatementOfTruthAgreed() != VerticalYesNo.YES) {
            errors.add(required("submission.statementOfTruthAgreed"));
            return;
        }
        requireText(errors, "submission.statementOfTruthFullName", submission.getStatementOfTruthFullName(), 100);
        maxLength(errors, "submission.statementOfTruthPosition", submission.getStatementOfTruthPosition(), 100);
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
