package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.PropertyAccessorFactory;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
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
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNotice;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNoticeMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNoticeType;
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
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasonsFields;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasonsFields;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthAgreementClaimant;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.service.DailyRentCalculator;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordNoticeMethods;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Translates a citizen's private landlord claim into the case data a legal representative's claim holds, so the
 * services that turn that data into claim rows serve both journeys. Only the parts those services read are set.
 */
@Component
public class CitizenClaimCaseMapper {

    /**
     * The case data the legal-rep claim services read for the tenancy, rent, rent arrears, notice, grounds and
     * statement of truth of the claim. The grounds are those of an assured, regulated or "Other" tenancy or
     * contract; other claims' grounds are not mapped.
     */
    public PCSCase toClaimCase(CitizenPossessionClaim claim, boolean wales) {
        PCSCase.PCSCaseBuilder builder = PCSCase.builder()
            .legislativeCountry(wales ? LegislativeCountry.WALES : LegislativeCountry.ENGLAND)
            .claimantTypePrivateLandlord(YesOrNo.YES);

        mapTenancy(builder, claim.getTenancy(), wales);
        mapRent(builder, claim.getRentArrears());
        mapRentArrears(builder, claim.getRentArrears());
        mapNotice(builder, claim.getNotice(), wales);
        mapGrounds(builder, claim, wales);
        mapStatementOfTruth(builder, claim.getSubmission());
        return builder.build();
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

    private static void mapTenancy(PCSCase.PCSCaseBuilder builder, CitizenClaimTenancy tenancy, boolean wales) {
        if (wales) {
            builder.occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
                .occupationLicenceTypeWales(tenancy.getOccupationContractType())
                .otherLicenceTypeDetails(tenancy.getOtherOccupationContractDetails())
                .licenceStartDate(tenancy.getTenancyStartDate())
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
            builder.rentArrears(new RentArrearsSection());
            return;
        }
        boolean recoveryAttempted = StringUtils.isNotBlank(rentArrears.getRecoverySteps());
        builder
            .rentArrears(RentArrearsSection.builder()
                .total(rentArrears.getCurrentArrears())
                .recoveryAttempted(VerticalYesNo.from(recoveryAttempted))
                .recoveryAttemptDetails(rentArrears.getRecoverySteps())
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
        } else if (!wales && claim.isRegulatedTenancy()) {
            mapRegulatedGrounds(builder, grounds);
        } else if (!wales && !claim.isExcludedTenancy()) {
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
        BeanWrapper reasonFields = PropertyAccessorFactory.forBeanPropertyAccess(reasons);
        grounds.regulatedReasonsByGround().forEach((ground, reason) -> {
            if (PrivateLandlordRegulatedGroundReasonsFields.REASON_FIELDS.containsKey(ground)) {
                reasonFields.setPropertyValue(reasonProperty(ground.name(), "REGULATED_GROUND_"), reason);
            }
        });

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
        BeanWrapper reasonFields = PropertyAccessorFactory.forBeanPropertyAccess(reasons);
        grounds.reasonsByGround().forEach((ground, reason) -> {
            if (PrivateLandlordAssuredGroundReasonsFields.REASON_FIELDS.containsKey(ground)) {
                reasonFields.setPropertyValue(assuredReasonProperty(ground), reason);
            }
        });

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

    private static String assuredReasonProperty(PrivateLandlordAssuredGround ground) {
        return ground == PrivateLandlordAssuredGround.OTHER
            ? "otherGrounds" : reasonProperty(ground.name(), "GROUND_");
    }

    /**
     * The reason field of a ground, named like the ground without its underscore: GROUND_2ZA is ground2ZA.
     */
    private static String reasonProperty(String groundName, String prefix) {
        return "ground" + groundName.substring(prefix.length());
    }

    private static <E extends Enum<E>, G> Set<E> optionsOf(Class<E> options, Set<G> chosen,
                                                           Function<E, G> groundOf) {
        return Arrays.stream(options.getEnumConstants())
            .filter(option -> groundOf.apply(option) != null && chosen.contains(groundOf.apply(option)))
            .collect(Collectors.toCollection(() -> EnumSet.noneOf(options)));
    }

    private static String blankToNull(String text) {
        return StringUtils.isBlank(text) ? null : text;
    }


}
