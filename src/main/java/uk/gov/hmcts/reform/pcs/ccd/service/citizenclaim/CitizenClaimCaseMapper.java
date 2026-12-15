package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.DynamicList;
import uk.gov.hmcts.ccd.sdk.type.DynamicListElement;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalDocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimDefendant;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNotice;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNoticeMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNoticeType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimOtherInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentArrears;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentIntervalUnit;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPaymentPattern;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimSubmission;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalOtherGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthAgreementClaimant;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsReasonsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractGroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractMandatoryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.service.DailyRentCalculator;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordNoticeMethods;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Translates a citizen's private landlord claim into the case data a legal representative's claim holds, so the
 * services that turn that data into claim rows serve both journeys. Only the parts those services read are set.
 */
@Component
public class CitizenClaimCaseMapper {

    /**
     * The case data a legal representative's claim holds, for the case creation both journeys share. The claimant
     * and the claimants alongside them are read from the claim itself, as Manage Case has no fields for a
     * claimant who signs in.
     */
    public PCSCase toClaimCase(CitizenPossessionClaim claim, boolean wales) {
        PCSCase.PCSCaseBuilder builder = PCSCase.builder()
            .legislativeCountry(wales ? LegislativeCountry.WALES : LegislativeCountry.ENGLAND)
            // The legal-rep services take their private landlord paths from this answer
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .claimantType(DynamicStringList.builder()
                              .value(DynamicStringListElement.builder()
                                         .code(ClaimantType.PRIVATE_LANDLORD.name())
                                         .label(ClaimantType.PRIVATE_LANDLORD.getLabel())
                                         .build())
                              .build())
            // The eligibility questions turn away a claim against trespassers
            .claimAgainstTrespassers(VerticalYesNo.NO)
            .citizenPossessionClaim(claim);

        mapTenancy(builder, claim.getTenancy(), wales);
        mapRent(builder, claim.getRentArrears());
        mapRentArrears(builder, claim.getRentArrears());
        mapNotice(builder, claim.getNotice(), wales);
        mapGrounds(builder, claim, wales);
        mapStatementOfTruth(builder, claim.getSubmission());
        mapDocuments(builder, claim, wales);
        mapDefendants(builder, claim.getDefendants());
        mapCircumstances(builder, claim.getCircumstances());
        mapOtherInformation(builder, claim.getOtherInformation());
        return builder.build();
    }

    private static void mapDefendants(PCSCase.PCSCaseBuilder builder, List<ListValue<CitizenClaimDefendant>> items) {
        List<DefendantDetails> defendants = items == null ? List.of() : items.stream()
            .filter(Objects::nonNull)
            .map(ListValue::getValue)
            .filter(Objects::nonNull)
            .map(CitizenClaimCaseMapper::toDefendantDetails)
            .toList();
        if (defendants.isEmpty()) {
            return;
        }
        List<DefendantDetails> additional = defendants.subList(1, defendants.size());
        builder.defendant1(defendants.getFirst())
            .addAnotherDefendant(VerticalYesNo.from(!additional.isEmpty()))
            .additionalDefendants(additional.stream()
                                      .map(details -> ListValue.<DefendantDetails>builder()
                                          .id(UUID.randomUUID().toString())
                                          .value(details)
                                          .build())
                                      .toList());
    }

    private static DefendantDetails toDefendantDetails(CitizenClaimDefendant defendant) {
        return DefendantDetails.builder()
            .nameKnown(defendant.getNameKnown())
            .firstName(defendant.getFirstName())
            .lastName(defendant.getLastName())
            .addressKnown(defendant.getAddressKnown())
            .addressSameAsPossession(defendant.getAddressSameAsProperty())
            .correspondenceAddress(defendant.getAddress())
            .build();
    }

    private static void mapCircumstances(PCSCase.PCSCaseBuilder builder, CitizenClaimCircumstances circumstances) {
        if (circumstances == null) {
            return;
        }
        builder
            .claimantCircumstances(ClaimantCircumstances.builder()
                .claimantCircumstancesSelect(providedIfText(circumstances.getClaimantCircumstances()))
                .claimantCircumstancesDetails(blankToNull(circumstances.getClaimantCircumstances()))
                .build())
            .defendantCircumstances(DefendantCircumstances.builder()
                .hasDefendantCircumstancesInfo(providedIfText(circumstances.getDefendantCircumstances()))
                .defendantCircumstancesInfo(blankToNull(circumstances.getDefendantCircumstances()))
                .build());
    }

    private static void mapOtherInformation(PCSCase.PCSCaseBuilder builder,
                                            CitizenClaimOtherInformation otherInformation) {
        if (otherInformation == null) {
            return;
        }
        List<ListValue<Document>> otherDocuments = otherInformation.getOtherDocuments();
        builder
            .additionalReasonsForPossession(AdditionalReasons.builder()
                .hasReasons(otherInformation.getHasOtherReasons())
                .reasons(otherInformation.getOtherReasonsDetail())
                .build())
            .wantToUploadDocuments(VerticalYesNo.from(otherDocuments != null && !otherDocuments.isEmpty()))
            .applicationWithClaim(otherInformation.getGeneralApplicationIntent())
            .languageUsed(otherInformation.getLanguageUsed())
            .documentsYouveUploaded(otherInformation.getUploadedDocumentChecklist());
    }

    private static VerticalYesNo providedIfText(String text) {
        return VerticalYesNo.from(StringUtils.isNotBlank(text));
    }

    /**
     * The description of the type of notice served: what a Wales claim typed in, else the type chosen.
     */
    public static String noticeTypeDescription(CitizenClaimNotice notice) {
        if (StringUtils.isNotBlank(notice.getWalesNoticeType())) {
            return notice.getWalesNoticeType();
        }
        CitizenClaimNoticeType noticeType = notice.getNoticeType();
        if (noticeType == null) {
            return null;
        }
        if (noticeType == CitizenClaimNoticeType.OTHER && StringUtils.isNotBlank(notice.getNoticeTypeOther())) {
            return notice.getNoticeTypeOther();
        }
        return noticeType.getLabel();
    }

    private static void mapDocuments(PCSCase.PCSCaseBuilder builder, CitizenPossessionClaim claim, boolean wales) {
        CitizenClaimTenancy tenancy = claim.getTenancy();
        CitizenClaimOtherInformation otherInformation = claim.getOtherInformation();

        // The written terms and the HMO licence have no document type of their own yet, so go in as other documents
        List<ListValue<Document>> otherDocuments = new ArrayList<>();
        if (tenancy != null && wales) {
            builder.requiredDocumentsWales(WalesDocuments.builder()
                .hasEnergyPerformanceCertificate(tenancy.getHasEnergyPerformanceCertificate())
                .energyPerformance(tenancy.getEnergyPerformanceDocuments())
                .noEpcReason(tenancy.getNoEnergyPerformanceCertificateReason())
                .hasGasSafetyReport(tenancy.getHasGasSafetyReport())
                .gasSafetyReport(tenancy.getGasSafetyReportDocuments())
                .noGasReportReason(tenancy.getNoGasSafetyReportReason())
                .hasElectricalInstallationConditionReport(tenancy.getHasElectricalInstallationConditionReport())
                .electricalInstallation(tenancy.getElectricalInstallationDocuments())
                .noEicrReason(tenancy.getNoElectricalInstallationConditionReason())
                .build());
            addAll(otherDocuments, tenancy.getWrittenTermsDocuments());
            addAll(otherDocuments, tenancy.getHmoLicenceDocuments());
        }
        if (otherInformation != null) {
            addAll(otherDocuments, otherInformation.getOtherDocuments());
        }
        if (!otherDocuments.isEmpty()) {
            builder.additionalDocuments(otherDocuments.stream()
                                            .filter(item -> item != null && item.getValue() != null)
                                            .map(item -> toAdditionalDocument(item.getValue()))
                                            .toList());
        }
    }

    private static void addAll(List<ListValue<Document>> into, List<ListValue<Document>> documents) {
        if (documents != null) {
            into.addAll(documents);
        }
    }

    private static ListValue<AdditionalDocument> toAdditionalDocument(Document document) {
        DynamicListElement otherType = DynamicListElement.builder()
            .code(UUID.randomUUID())
            .label(AdditionalDocumentType.OTHER.getLabel())
            .build();
        return ListValue.<AdditionalDocument>builder()
            .id(UUID.randomUUID().toString())
            .value(AdditionalDocument.builder()
                       .documentType(DynamicList.builder().value(otherType).listItems(List.of(otherType)).build())
                       .document(document)
                       .build())
            .build();
    }

    private static void mapTenancy(PCSCase.PCSCaseBuilder builder, CitizenClaimTenancy tenancy, boolean wales) {
        if (wales) {
            builder.occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
                .occupationLicenceTypeWales(tenancy.getOccupationContractType())
                .otherLicenceTypeDetails(tenancy.getOtherOccupationContractDetails())
                .licenceStartDate(tenancy.getTenancyStartDate())
                .licenceDocuments(tenancy.getTenancyAgreementDocuments())
                .build());
            return;
        }
        builder.tenancyLicenceDetails(TenancyLicenceDetails.builder()
            .privateLandlordTypeOfTenancyLicence(
                PrivateLandlordTenancyLicenceType.from(tenancy.getTenancyType().getCombinedLicenceType()))
            .detailsOfOtherTypeOfTenancyLicence(tenancy.getOtherTenancyTypeDetails())
            .tenancyLicenceDate(tenancy.getTenancyStartDate())
            .hasCopyOfTenancyLicence(tenancy.getTenancyAgreementAvailable())
            .reasonsForNoTenancyLicenceDocuments(tenancy.getNoTenancyAgreementReason())
            .tenancyLicenceDocuments(tenancy.getTenancyAgreementDocuments())
            .build());
    }

    private static void mapRent(PCSCase.PCSCaseBuilder builder, CitizenClaimRentArrears rentArrears) {
        if (rentArrears == null) {
            return;
        }
        BigDecimal rentAmount = rentArrears.getRentAmount();
        RentPaymentFrequency frequency = rentArrears.getRentFrequency();
        RentDetails.RentDetailsBuilder rent = RentDetails.builder()
            .currentRent(rentAmount)
            .frequency(frequency);

        if (frequency == RentPaymentFrequency.OTHER) {
            mapOtherFrequencyRent(rent, rentArrears);
        } else if (frequency != null && rentAmount != null) {
            rent.calculatedDailyCharge(DailyRentCalculator.calculate(rentAmount, frequency));
        }
        builder.rentDetails(rent.build());
    }

    private static void mapOtherFrequencyRent(RentDetails.RentDetailsBuilder rent,
                                              CitizenClaimRentArrears rentArrears) {
        CitizenClaimRentPaymentPattern pattern = rentArrears.getRentPaymentPattern();
        if (pattern == null) {
            return;
        }
        Integer count = rentArrears.getRentIntervalCount();
        CitizenClaimRentIntervalUnit unit = rentArrears.getRentIntervalUnit();
        if (pattern != CitizenClaimRentPaymentPattern.FIXED_INTERVALS || count == null || unit == null) {
            rent.otherFrequency(pattern.getTenancyLabel());
            return;
        }
        rent.otherFrequency(count == 1 ? "Every " + unit.getSingular() : "Every " + count + " " + unit.plural());
        if (rentArrears.getRentAmount() != null) {
            rent.dailyCharge(DailyRentCalculator.calculate(rentArrears.getRentAmount(), count, unit));
        }
    }

    private static void mapRentArrears(PCSCase.PCSCaseBuilder builder, CitizenClaimRentArrears rentArrears) {
        if (rentArrears == null) {
            return;
        }
        boolean recoveryAttempted = StringUtils.isNotBlank(rentArrears.getRecoverySteps());
        builder
            .rentArrears(RentArrearsSection.builder()
                .total(rentArrears.getCurrentArrears())
                .recoveryAttempted(VerticalYesNo.from(recoveryAttempted))
                .recoveryAttemptDetails(rentArrears.getRecoverySteps())
                .statementDocuments(rentArrears.getRentStatementDocuments())
                .build())
            .arrearsJudgmentWanted(rentArrears.getMoneyJudgmentWanted());
    }

    private static void mapNotice(PCSCase.PCSCaseBuilder builder, CitizenClaimNotice notice, boolean wales) {
        if (notice == null || notice.getNoticeServed() == null) {
            return;
        }
        boolean served = notice.getNoticeServed() == VerticalYesNo.YES;
        YesOrNo noticeServed = YesOrNo.from(served);
        String noNoticeReason = served ? null : blankToNull(notice.getNoNoticeReason());

        if (wales) {
            builder.walesNoticeDetails(WalesNoticeDetails.builder()
                .noticeServed(noticeServed)
                .typeOfNoticeServed(served ? noticeTypeDescription(notice) : null)
                .noticeStatement(noNoticeReason)
                .build());
        } else {
            builder.noticeServed(noticeServed).noticeNotServedReason(noNoticeReason);
        }

        if (served) {
            builder.noticeServedDetails(noticeServedDetails(notice));
        }
    }

    private static NoticeServedDetails noticeServedDetails(CitizenClaimNotice notice) {
        Set<CitizenClaimNoticeMethod> methods = notice.getNoticeMethods() != null
            ? notice.getNoticeMethods() : Set.of();
        NoticeServedDetails details = NoticeServedDetails.builder()
            .privateLandlordAbleToUploadDocument(notice.getNoticeAvailable())
            .unableToUploadReason(notice.getNoticeUnavailableReason())
            .documents(notice.getNoticeDocuments())
            .serviceMethods(methods.stream()
                                .filter(Objects::nonNull)
                                .map(CitizenClaimNoticeMethod::getNoticeServiceMethod)
                                .collect(Collectors.toCollection(() -> EnumSet.noneOf(NoticeServiceMethod.class))))
            .build();

        methods.stream().filter(Objects::nonNull).forEach(method -> PrivateLandlordNoticeMethods.setFor(
            details, method.getNoticeServiceMethod(), methodDate(notice, method), methodDetails(notice, method)));
        return details;
    }

    private static LocalDate methodDate(CitizenClaimNotice notice, CitizenClaimNoticeMethod method) {
        return switch (method) {
            case FIRST_CLASS_POST -> notice.getPostedDate();
            case PERMITTED_PLACE -> notice.getDeliveredDate();
            case PERSONALLY_HANDED -> notice.getHandedDate();
            case EMAIL -> notice.getEmailedDate();
            case OTHER_ELECTRONIC -> notice.getOtherElectronicDate();
            case OTHER -> notice.getOtherMethodDate();
        };
    }

    private static String methodDetails(CitizenClaimNotice notice, CitizenClaimNoticeMethod method) {
        return blankToNull(switch (method) {
            case FIRST_CLASS_POST, PERMITTED_PLACE -> null;
            case PERSONALLY_HANDED -> notice.getHandedToName();
            case EMAIL -> notice.getEmailedTo();
            case OTHER_ELECTRONIC -> notice.getOtherElectronicDetails();
            case OTHER -> notice.getOtherMethodDetails();
        });
    }

    private static void mapGrounds(PCSCase.PCSCaseBuilder builder, CitizenPossessionClaim claim, boolean wales) {
        CitizenClaimGrounds grounds = claim.getGrounds();
        if (grounds == null) {
            return;
        }
        if (claim.isOtherTenancy()) {
            mapOtherTenancyGrounds(builder, grounds, wales);
        } else if (wales) {
            mapWalesGrounds(builder, grounds, claim.isSecureContract());
        } else if (claim.isExcludedTenancy()) {
            mapExcludedGrounds(builder, grounds);
        } else if (claim.isRegulatedTenancy()) {
            mapRegulatedGrounds(builder, grounds);
        } else {
            mapAssuredGrounds(builder, grounds);
        }
    }

    private static void mapOtherTenancyGrounds(PCSCase.PCSCaseBuilder builder, CitizenClaimGrounds grounds,
                                               boolean wales) {
        Set<IntroductoryDemotedOrOtherGrounds> chosen = grounds.chosenOtherTenancyGrounds();
        IntroductoryDemotedOtherGroundReason reasons = new IntroductoryDemotedOtherGroundReason();
        grounds.otherTenancyReasonsByGround().forEach((ground, reason) -> {
            switch (ground) {
                case ABSOLUTE_GROUNDS -> reasons.setAbsoluteGrounds(reason);
                case ANTI_SOCIAL -> reasons.setAntiSocialBehaviourGround(reason);
                case BREACH_OF_THE_TENANCY -> reasons.setBreachOfTheTenancyGround(reason);
                case OTHER -> reasons.setOtherGround(reason);
                case RENT_ARREARS -> { }
            }
        });

        if (wales) {
            builder.privateLandlordClaim(PrivateLandlordClaim.builder()
                .privateLandlordOtherContractGroundsWales(chosen)
                .privateLandlordOtherContractReasonsWales(reasons)
                .build());
        } else {
            builder
                .introductoryDemotedOrOtherGroundsForPossession(IntroductoryDemotedOtherGroundsForPossession.builder()
                    .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES)
                    .introductoryDemotedOrOtherGrounds(chosen)
                    .build())
                .introductoryDemotedOtherGroundReason(reasons);
        }
    }

    /**
     * The grounds of an excluded tenancy, as a legal-rep claim on an introductory, demoted or other tenancy holds
     * them. The claimant gives one reason, so it is kept once, on the ground the claim form reads it from: the
     * absolute or other ground (which answer "why is the claimant claiming possession"), else the first antisocial
     * or breach ground.
     */
    private static void mapExcludedGrounds(PCSCase.PCSCaseBuilder builder, CitizenClaimGrounds grounds) {
        String reason = blankToNull(grounds.getExcludedReason());
        IntroductoryDemotedOtherGroundReason reasons = new IntroductoryDemotedOtherGroundReason();
        if (grounds.getHasExcludedGrounds() != VerticalYesNo.YES) {
            reasons.setNoGrounds(reason);
            builder
                .introductoryDemotedOrOtherGroundsForPossession(IntroductoryDemotedOtherGroundsForPossession.builder()
                    .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.NO)
                    .build())
                .introductoryDemotedOtherGroundReason(reasons);
            return;
        }
        Set<IntroductoryDemotedOrOtherGrounds> chosen = grounds.getExcludedGrounds() == null
            ? EnumSet.noneOf(IntroductoryDemotedOrOtherGrounds.class)
            : grounds.getExcludedGrounds().stream().filter(Objects::nonNull)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(IntroductoryDemotedOrOtherGrounds.class)));
        Stream.of(IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS, IntroductoryDemotedOrOtherGrounds.OTHER,
                  IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL,
                  IntroductoryDemotedOrOtherGrounds.BREACH_OF_THE_TENANCY)
            .filter(chosen::contains)
            .findFirst()
            .ifPresent(ground -> setReason(reasons, ground, reason));
        builder
            .introductoryDemotedOrOtherGroundsForPossession(IntroductoryDemotedOtherGroundsForPossession.builder()
                .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES)
                .introductoryDemotedOrOtherGrounds(chosen)
                .otherGroundDescription(chosen.contains(IntroductoryDemotedOrOtherGrounds.OTHER)
                                            ? blankToNull(grounds.getExcludedOtherGroundDetails()) : null)
                .build())
            .introductoryDemotedOtherGroundReason(reasons);
    }

    private static void setReason(IntroductoryDemotedOtherGroundReason reasons,
                                  IntroductoryDemotedOrOtherGrounds ground, String reason) {
        switch (ground) {
            case ABSOLUTE_GROUNDS -> reasons.setAbsoluteGrounds(reason);
            case ANTI_SOCIAL -> reasons.setAntiSocialBehaviourGround(reason);
            case BREACH_OF_THE_TENANCY -> reasons.setBreachOfTheTenancyGround(reason);
            case OTHER -> reasons.setOtherGround(reason);
            case RENT_ARREARS -> { }
        }
    }

    /**
     * The grounds of a Wales standard or secure contract, as a legal-rep private landlord claim holds them. The
     * citizen journey names a secure contract's grounds by their standard contract codes.
     */
    private static void mapWalesGrounds(PCSCase.PCSCaseBuilder builder, CitizenClaimGrounds grounds,
                                        boolean secureContract) {
        Set<DiscretionaryGroundWales> discretionary = nonNulls(grounds.getWalesDiscretionaryGrounds(),
                                                               DiscretionaryGroundWales.class);
        Set<MandatoryGroundWales> mandatory = nonNulls(grounds.getWalesMandatoryGrounds(), MandatoryGroundWales.class);
        Set<EstateManagementGroundsWales> estateGrounds =
            discretionary.contains(DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160)
                ? grounds.chosenEstateManagementGrounds() : Set.of();
        Set<PrivateLandlordDiscretionaryGroundWales> privateLandlordDiscretionary = discretionary.stream()
            .map(ground -> PrivateLandlordDiscretionaryGroundWales.valueOf(ground.name()))
            .collect(Collectors.toCollection(() -> EnumSet.noneOf(PrivateLandlordDiscretionaryGroundWales.class)));
        if (grounds.hasOtherGround()) {
            privateLandlordDiscretionary.add(PrivateLandlordDiscretionaryGroundWales.OTHERS);
        }
        String othersDetails = blankToNull(grounds.getOtherGroundsDetails());
        Map<String, String> reasonsByGround = grounds.walesReasonsByGround();
        GroundsReasonsWales reasons = new GroundsReasonsWales();

        if (secureContract) {
            builder.secureContractGroundsForPossessionWales(SecureContractGroundsForPossessionWales.builder()
                .privateLandlordDiscretionaryGrounds(privateLandlordDiscretionary)
                .privateLandlordOtherGroundsDetails(othersDetails)
                .mandatoryGrounds(mandatory.stream()
                                      .map(CitizenClaimGrounds::toSecureContractGround)
                                      .collect(Collectors.toCollection(
                                          () -> EnumSet.noneOf(SecureContractMandatoryGroundsWales.class))))
                .estateManagementGrounds(estateGrounds)
                .build());
            mandatory.forEach(ground -> setSecureMandatoryReason(reasons, ground, reasonsByGround.get(ground.name())));
            if (discretionary.contains(DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157)) {
                reasons.setSecureOtherBreachOfContractReason(
                    reasonsByGround.get(DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157.name()));
            }
            estateGrounds.forEach(ground -> setSecureEstateReason(reasons, ground, reasonsByGround.get(ground.name())));
        } else {
            builder.groundsForPossessionWales(GroundsForPossessionWales.builder()
                .privateLandlordDiscretionaryGrounds(privateLandlordDiscretionary)
                .privateLandlordOtherGroundsDetails(othersDetails)
                .mandatoryGrounds(mandatory)
                .estateManagementGrounds(estateGrounds)
                .build());
            mandatory.forEach(ground ->
                setStandardMandatoryReason(reasons, ground, reasonsByGround.get(ground.name())));
            if (discretionary.contains(DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157)) {
                reasons.setOtherBreachSection157Reason(
                    reasonsByGround.get(DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157.name()));
            }
            estateGrounds.forEach(ground ->
                setStandardEstateReason(reasons, ground, reasonsByGround.get(ground.name())));
        }
        builder.groundsReasonsWales(reasons);
    }

    private static <E extends Enum<E>> Set<E> nonNulls(Set<E> chosen, Class<E> type) {
        return chosen == null ? EnumSet.noneOf(type) : chosen.stream().filter(Objects::nonNull)
            .collect(Collectors.toCollection(() -> EnumSet.noneOf(type)));
    }

    private static void setStandardMandatoryReason(GroundsReasonsWales reasons, MandatoryGroundWales ground,
                                                   String reason) {
        switch (ground) {
            case FAILURE_TO_GIVE_UP_POSSESSION_S170 -> reasons.setFailToGiveUpS170Reason(reason);
            case LANDLORD_NOTICE_PERIODIC_S178 -> reasons.setLandlordNoticePeriodicS178Reason(reason);
            case SERIOUS_ARREARS_PERIODIC_S181 -> reasons.setSeriousArrearsPeriodicS181Reason(reason);
            case LANDLORD_NOTICE_FT_END_S186 -> reasons.setLandlordNoticeFtEndS186Reason(reason);
            case SERIOUS_ARREARS_FIXED_TERM_S187 -> reasons.setSeriousArrearsFixedTermS187Reason(reason);
            case FAIL_TO_GIVE_UP_BREAK_NOTICE_S191 -> reasons.setFailToGiveUpBreakNoticeS191Reason(reason);
            case LANDLORD_BREAK_CLAUSE_S199 -> reasons.setLandlordBreakClauseS199Reason(reason);
            case CONVERTED_FIXED_TERM_SCH12_25B2 -> reasons.setConvertedFixedTermSch1225B2Reason(reason);
        }
    }

    private static void setSecureMandatoryReason(GroundsReasonsWales reasons, MandatoryGroundWales ground,
                                                 String reason) {
        switch (CitizenClaimGrounds.toSecureContractGround(ground)) {
            case FAILURE_TO_GIVE_UP_POSSESSION_S170 ->
                reasons.setSecureFailureToGiveUpPossessionSection170Reason(reason);
            case LANDLORD_NOTICE_S186 -> reasons.setSecureLandlordNoticeSection186Reason(reason);
            case FAILURE_TO_GIVE_UP_POSSESSION_S191 ->
                reasons.setSecureFailureToGiveUpPossessionSection191Reason(reason);
            case LANDLORD_NOTICE_S199 -> reasons.setSecureLandlordNoticeSection199Reason(reason);
        }
    }

    private static void setStandardEstateReason(GroundsReasonsWales reasons, EstateManagementGroundsWales ground,
                                                String reason) {
        switch (ground) {
            case BUILDING_WORKS -> reasons.setBuildingWorksReason(reason);
            case REDEVELOPMENT_SCHEMES -> reasons.setRedevelopmentSchemesReason(reason);
            case CHARITIES -> reasons.setCharitiesReason(reason);
            case DISABLED_SUITABLE_DWELLING -> reasons.setDisabledSuitableDwellingReason(reason);
            case HOUSING_ASSOCIATIONS_AND_TRUSTS -> reasons.setHousingAssociationsAndTrustsReason(reason);
            case SPECIAL_NEEDS_DWELLINGS -> reasons.setSpecialNeedsDwellingsReason(reason);
            case RESERVE_SUCCESSORS -> reasons.setReserveSuccessorsReason(reason);
            case JOINT_CONTRACT_HOLDERS -> reasons.setJointContractHoldersReason(reason);
            case OTHER_ESTATE_MANAGEMENT_REASONS -> reasons.setOtherEstateManagementReasonsReason(reason);
        }
    }

    private static void setSecureEstateReason(GroundsReasonsWales reasons, EstateManagementGroundsWales ground,
                                              String reason) {
        switch (ground) {
            case BUILDING_WORKS -> reasons.setSecureBuildingWorksReason(reason);
            case REDEVELOPMENT_SCHEMES -> reasons.setSecureRedevelopmentSchemesReason(reason);
            case CHARITIES -> reasons.setSecureCharitiesReason(reason);
            case DISABLED_SUITABLE_DWELLING -> reasons.setSecureDisabledSuitableDwellingReason(reason);
            case HOUSING_ASSOCIATIONS_AND_TRUSTS -> reasons.setSecureHousingAssociationsAndTrustsReason(reason);
            case SPECIAL_NEEDS_DWELLINGS -> reasons.setSecureSpecialNeedsDwellingsReason(reason);
            case RESERVE_SUCCESSORS -> reasons.setSecureReserveSuccessorsReason(reason);
            case JOINT_CONTRACT_HOLDERS -> reasons.setSecureJointContractHoldersReason(reason);
            case OTHER_ESTATE_MANAGEMENT_REASONS -> reasons.setSecureOtherEstateManagementReasonsReason(reason);
        }
    }

    private static void mapRegulatedGrounds(PCSCase.PCSCaseBuilder builder, CitizenClaimGrounds grounds) {
        Set<PrivateLandlordRegulatedGround> chosen = grounds.chosenRegulatedGrounds();

        Set<PrivateLandlordRegulatedMandatoryGround> mandatory =
            optionsOf(PrivateLandlordRegulatedMandatoryGround.class, chosen,
                      PrivateLandlordRegulatedMandatoryGround::getGround);
        Set<PrivateLandlordRegulatedDiscretionaryGround> discretionary =
            optionsOf(PrivateLandlordRegulatedDiscretionaryGround.class, chosen,
                      PrivateLandlordRegulatedDiscretionaryGround::getGround);
        if (grounds.hasOtherGround()) {
            discretionary.add(PrivateLandlordRegulatedDiscretionaryGround.OTHERS);
        }

        PrivateLandlordRegulatedGroundReasons reasons = new PrivateLandlordRegulatedGroundReasons();
        grounds.regulatedReasonsByGround().forEach(reasons::setReasonFor);

        builder.privateLandlordClaim(PrivateLandlordClaim.builder()
            .groundsForPossession(PrivateLandlordGroundsForPossession.builder()
                .regulatedMandatoryGrounds(mandatory)
                .regulatedDiscretionaryGrounds(discretionary)
                .regulatedOtherGroundDescription(blankToNull(grounds.getOtherGroundsDetails()))
                .regulatedOwedRent(grounds.getHasRentArrearsGrounds())
                .build())
            .regulatedGroundReasons(reasons)
            .build());
    }

    private static void mapAssuredGrounds(PCSCase.PCSCaseBuilder builder, CitizenClaimGrounds grounds) {
        Set<PrivateLandlordAssuredGround> chosen = grounds.allGrounds();
        boolean rentArrears = chosen.stream().anyMatch(PrivateLandlordAssuredGround::isRentArrears);
        Set<PrivateLandlordAssuredGround> other = chosen.stream()
            .filter(Predicate.not(PrivateLandlordAssuredGround::isRentArrears))
            .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<AssuredAdditionalOtherGround> otherGround = other.contains(PrivateLandlordAssuredGround.OTHER)
            ? EnumSet.of(AssuredAdditionalOtherGround.OTHER) : EnumSet.noneOf(AssuredAdditionalOtherGround.class);
        String otherGroundDescription = blankToNull(grounds.getOtherGroundsDetails());

        PrivateLandlordGroundsForPossession.PrivateLandlordGroundsForPossessionBuilder possessionGrounds =
            PrivateLandlordGroundsForPossession.builder();
        if (rentArrears) {
            builder
                .claimDueToRentArrears(YesOrNo.YES)
                .hasOtherAdditionalGrounds(YesOrNo.from(!other.isEmpty()))
                .assuredRentArrearsPossessionGrounds(AssuredRentArrearsPossessionGrounds.builder()
                    .rentArrearsGrounds(chosen.stream()
                                            .filter(PrivateLandlordAssuredGround::isRentArrears)
                                            .map(CitizenClaimCaseMapper::toRentArrearsGround)
                                            .collect(Collectors.toCollection(
                                                () -> EnumSet.noneOf(AssuredRentArrearsGround.class))))
                    .build());
            possessionGrounds
                .additionalMandatoryGrounds(
                    optionsOf(PrivateLandlordAssuredAdditionalMandatoryGround.class, other,
                              PrivateLandlordAssuredAdditionalMandatoryGround::getGround))
                .additionalDiscretionaryGrounds(
                    optionsOf(PrivateLandlordAssuredAdditionalDiscretionaryGround.class, other,
                              PrivateLandlordAssuredAdditionalDiscretionaryGround::getGround))
                .additionalOtherGround(otherGround)
                .additionalOtherGroundDescription(otherGroundDescription);
        } else {
            builder.claimDueToRentArrears(YesOrNo.NO);
            possessionGrounds
                .noArrearsMandatoryGrounds(
                    optionsOf(PrivateLandlordAssuredMandatoryGround.class, other,
                              PrivateLandlordAssuredMandatoryGround::getGround))
                .noArrearsDiscretionaryGrounds(
                    optionsOf(PrivateLandlordAssuredDiscretionaryGround.class, other,
                              PrivateLandlordAssuredDiscretionaryGround::getGround))
                .noArrearsOtherGround(otherGround)
                .noArrearsOtherGroundDescription(otherGroundDescription);
        }

        PrivateLandlordAssuredGroundReasons reasons = new PrivateLandlordAssuredGroundReasons();
        grounds.reasonsByGround().forEach(reasons::setReasonFor);

        builder.privateLandlordClaim(PrivateLandlordClaim.builder()
            .groundsForPossession(possessionGrounds.build())
            .assuredGroundReasons(reasons)
            .build());
    }

    private static void mapStatementOfTruth(PCSCase.PCSCaseBuilder builder, CitizenClaimSubmission submission) {
        builder.statementOfTruth(StatementOfTruthDetails.builder()
            .completedBy(StatementOfTruthCompletedBy.CLAIMANT)
            .agreementClaimant(List.of(StatementOfTruthAgreementClaimant.BELIEVE_TRUE))
            .fullNameParty(submission.getStatementOfTruthFullName())
            .positionParty(blankToNull(submission.getStatementOfTruthPosition()))
            .build());
    }

    private static AssuredRentArrearsGround toRentArrearsGround(PrivateLandlordAssuredGround ground) {
        return switch (ground) {
            case GROUND_8 -> AssuredRentArrearsGround.SERIOUS_RENT_ARREARS_GROUND8;
            case GROUND_10 -> AssuredRentArrearsGround.RENT_ARREARS_GROUND10;
            case GROUND_11 -> AssuredRentArrearsGround.PERSISTENT_DELAY_GROUND11;
            default -> throw new IllegalArgumentException(ground + " is not a rent arrears ground");
        };
    }

    private static <E extends Enum<E>, G> Set<E> optionsOf(Class<E> options, Set<G> chosen,
                                                           Function<E, G> groundOf) {
        return Arrays.stream(options.getEnumConstants())
            .filter(option -> groundOf.apply(option) != null && chosen.contains(groundOf.apply(option)))
            .collect(Collectors.toCollection(() -> EnumSet.noneOf(options)));
    }

    public static String blankToNull(String text) {
        return StringUtils.isBlank(text) ? null : text;
    }

}
