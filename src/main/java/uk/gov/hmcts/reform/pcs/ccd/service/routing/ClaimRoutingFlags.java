package uk.gov.hmcts.reform.pcs.ccd.service.routing;

import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsOrBreachOfTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalOtherGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredNoArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundOption;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleDiscretionaryGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexiblePossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractDiscretionaryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractGroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractMandatoryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.wales.WalesRentSectionRoutingService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType.COMMUNITY_LANDLORD;
import static uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType.PROVIDER_OF_SOCIAL_HOUSING;
import static uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleDiscretionaryGrounds.RENT_ARREARS_OR_BREACH_OF_TENANCY;

/**
 * The flags the make a claim pages' callbacks work out from the user's answers, and which other pages' show
 * conditions read. Each rule is written once, here, and the callbacks that set a flag as the user moves through the
 * claim use the same rule as {@link #applyTo}, which works the flags out again from the answers alone. A flag a
 * callback set earlier can therefore not go stale when an answer it came from is changed later.
 */
@Component
public class ClaimRoutingFlags {

    /**
     * Which of the two follow-up pages of a Wales claim's grounds are asked.
     *
     * @param asbQuestions whether the antisocial behaviour questions are asked
     * @param reasons whether the reasons for the grounds are asked
     */
    public record WalesGroundsRouting(YesOrNo asbQuestions, YesOrNo reasons) {

        /** A claim with only rent arrears, or only a private landlord's "Others", is asked about neither. */
        static WalesGroundsRouting of(boolean asb, boolean otherOptions) {
            if (otherOptions) {
                return new WalesGroundsRouting(YesOrNo.NO, YesOrNo.YES);
            }
            if (asb) {
                return new WalesGroundsRouting(YesOrNo.YES, YesOrNo.NO);
            }
            return new WalesGroundsRouting(YesOrNo.NO, YesOrNo.NO);
        }
    }

    private final RentSectionRoutingService rentSectionRoutingService;
    private final WalesRentSectionRoutingService walesRentSectionRoutingService;

    public ClaimRoutingFlags(RentSectionRoutingService rentSectionRoutingService,
                             WalesRentSectionRoutingService walesRentSectionRoutingService) {
        this.rentSectionRoutingService = rentSectionRoutingService;
        this.walesRentSectionRoutingService = walesRentSectionRoutingService;
    }

    /**
     * Whether the claim has rent arrears to prove, by the rule of the country's rent section routing, which the
     * grounds pages' callbacks also use. No tenancy type yet means no.
     */
    public YesOrNo showRentSectionPage(PCSCase caseData) {
        if (caseData.getLegislativeCountry() == LegislativeCountry.WALES) {
            return walesRentSectionRoutingService.shouldShowRentSection(caseData);
        }
        if (caseData.getTenancyLicenceDetails() == null
            || caseData.getTenancyLicenceDetails().combinedLicenceType() == null) {
            return YesOrNo.NO;
        }
        return rentSectionRoutingService.shouldShowRentSection(caseData);
    }

    public boolean claimsRentArrears(PCSCase caseData) {
        return showRentSectionPage(caseData) == YesOrNo.YES;
    }

    /**
     * Sets every flag that can be worked out from the answers in {@code caseData}. A flag whose answers are absent
     * is left as it is.
     */
    public void applyTo(PCSCase caseData) {
        applyClaimantTypeFlags(caseData);
        applyClaimTypeFlags(caseData);
        applyEnglandGroundsFlags(caseData);
        applyPrivateLandlordGroundsFlags(caseData);
        applyWalesFlags(caseData);
        caseData.setShowRentSectionPage(showRentSectionPage(caseData));
    }

    private static void applyClaimantTypeFlags(PCSCase caseData) {
        ClaimantType claimantType = ClaimantType.fromSelection(caseData.getClaimantType());
        if (claimantType == null || caseData.getFeatureFlags() == null) {
            return;
        }
        applyClaimantTypeFlags(caseData, claimantType, FeatureFlags.isLrPrivateLandlordMakeAClaimEnabled(caseData));
    }

    /**
     * Sets the flags that follow from the claimant type chosen.
     *
     * @param privateLandlordJourneyEnabled whether private landlords may make a claim, which the caller reads
     */
    public static void applyClaimantTypeFlags(PCSCase caseData, ClaimantType claimantType,
                                              boolean privateLandlordJourneyEnabled) {
        boolean privateLandlordAllowed = ClaimantType.isPrivateLandlord(claimantType)
            && privateLandlordJourneyEnabled;
        LegislativeCountry country = caseData.getLegislativeCountry();
        caseData.setShowClaimantTypeNotEligibleEngland(
            YesOrNo.from(isClaimantTypeNotEligibleInEngland(country, claimantType, privateLandlordAllowed)));
        caseData.setShowClaimantTypeNotEligibleWales(
            YesOrNo.from(isClaimantTypeNotEligibleInWales(country, claimantType, privateLandlordAllowed)));
        caseData.setClaimantTypePrivateLandlord(YesOrNo.from(privateLandlordAllowed));
    }

    public static boolean isClaimantTypeNotEligibleInEngland(LegislativeCountry country, ClaimantType claimantType,
                                                             boolean privateLandlordAllowed) {
        return country == LegislativeCountry.ENGLAND
            && claimantType != PROVIDER_OF_SOCIAL_HOUSING && !privateLandlordAllowed;
    }

    public static boolean isClaimantTypeNotEligibleInWales(LegislativeCountry country, ClaimantType claimantType,
                                                           boolean privateLandlordAllowed) {
        return country == LegislativeCountry.WALES && claimantType != COMMUNITY_LANDLORD && !privateLandlordAllowed;
    }

    private static void applyClaimTypeFlags(PCSCase caseData) {
        VerticalYesNo againstTrespassers = caseData.getClaimAgainstTrespassers();
        if (againstTrespassers == null) {
            return;
        }
        LegislativeCountry country = caseData.getLegislativeCountry();
        caseData.setShowClaimTypeNotEligibleEngland(
            YesOrNo.from(isClaimTypeNotEligibleIn(LegislativeCountry.ENGLAND, country, againstTrespassers)));
        caseData.setShowClaimTypeNotEligibleWales(
            YesOrNo.from(isClaimTypeNotEligibleIn(LegislativeCountry.WALES, country, againstTrespassers)));
    }

    public static boolean isClaimTypeNotEligibleIn(LegislativeCountry inCountry, LegislativeCountry country,
                                                   VerticalYesNo claimAgainstTrespassers) {
        return country == inCountry && claimAgainstTrespassers == VerticalYesNo.YES;
    }

    private static void applyEnglandGroundsFlags(PCSCase caseData) {
        SecureOrFlexiblePossessionGrounds secureOrFlexible = caseData.getSecureOrFlexiblePossessionGrounds();
        if (secureOrFlexible != null) {
            caseData.setShowReasonsForGroundsPage(
                YesOrNo.from(showsSecureOrFlexibleReasonsPage(secureOrFlexible)));
        }
        if (caseData.getRentArrearsOrBreachOfTenancy() != null) {
            caseData.setShowBreachOfTenancyTextarea(
                YesOrNo.from(showsBreachOfTenancyTextarea(caseData.getRentArrearsOrBreachOfTenancy())));
        }
        IntroductoryDemotedOtherGroundsForPossession introductory =
            caseData.getIntroductoryDemotedOrOtherGroundsForPossession();
        if (introductory != null) {
            caseData.setShowIntroductoryDemotedOtherGroundReasonPage(
                YesOrNo.from(showsIntroductoryDemotedOtherReasonsPage(introductory)));
        }
        AssuredNoArrearsPossessionGrounds noArrears = caseData.getNoRentArrearsGroundsOptions();
        if (noArrears != null) {
            noArrears.setShowGroundReasonPage(YesOrNo.from(showsAssuredNoArrearsReasonsPage(noArrears)));
        }
    }

    /** Any ground other than the rent arrears or breach one, an alternative accommodation ground, or Other. */
    public static boolean showsSecureOrFlexibleReasonsPage(SecureOrFlexiblePossessionGrounds grounds) {
        Set<SecureOrFlexibleDiscretionaryGrounds> discretionary = grounds.getSecureOrFlexibleDiscretionaryGrounds();
        boolean otherDiscretionary = discretionary != null
            && discretionary.stream().anyMatch(ground -> ground != RENT_ARREARS_OR_BREACH_OF_TENANCY);
        return otherDiscretionary
            || !CollectionUtils.isEmpty(grounds.getSecureOrFlexibleDiscretionaryGroundsAlt())
            || !CollectionUtils.isEmpty(grounds.getSecureOrFlexibleMandatoryGrounds())
            || !CollectionUtils.isEmpty(grounds.getSecureOrFlexibleMandatoryGroundsAlt())
            || !CollectionUtils.isEmpty(grounds.getSecureOrFlexibleOtherGround());
    }

    public static boolean showsBreachOfTenancyTextarea(Set<RentArrearsOrBreachOfTenancy> chosen) {
        return chosen.contains(RentArrearsOrBreachOfTenancy.BREACH_OF_TENANCY);
    }

    /** Any ground other than rent arrears, or no grounds because the user said there are none. */
    public static boolean showsIntroductoryDemotedOtherReasonsPage(
        IntroductoryDemotedOtherGroundsForPossession grounds) {
        boolean otherGrounds = Optional.ofNullable(grounds.getIntroductoryDemotedOrOtherGrounds())
            .stream()
            .flatMap(Collection::stream)
            .anyMatch(ground -> ground != IntroductoryDemotedOrOtherGrounds.RENT_ARREARS);
        return otherGrounds || grounds.getHasIntroductoryDemotedOtherGroundsForPossession() == VerticalYesNo.NO;
    }

    /** Any ground other than the rent arrears grounds. */
    public static boolean showsAssuredNoArrearsReasonsPage(AssuredNoArrearsPossessionGrounds grounds) {
        Set<AssuredMandatoryGround> mandatory = grounds.getMandatoryGrounds();
        Set<AssuredDiscretionaryGround> discretionary = grounds.getDiscretionaryGrounds();
        Set<AssuredAdditionalOtherGround> other = grounds.getOtherGround();
        boolean otherMandatory = mandatory != null
            && mandatory.stream().anyMatch(ground -> ground != AssuredMandatoryGround.SERIOUS_RENT_ARREARS_GROUND8);
        boolean otherDiscretionary = discretionary != null
            && discretionary.stream().anyMatch(ground -> ground != AssuredDiscretionaryGround.RENT_ARREARS_GROUND10
                && ground != AssuredDiscretionaryGround.PERSISTENT_DELAY_GROUND11);
        return otherDiscretionary || otherMandatory || !CollectionUtils.isEmpty(other);
    }

    private static void applyPrivateLandlordGroundsFlags(PCSCase caseData) {
        PrivateLandlordClaim claim = caseData.getPrivateLandlordClaim();
        PrivateLandlordGroundsForPossession grounds = claim == null ? null : claim.getGroundsForPossession();
        if (grounds == null) {
            return;
        }
        if (grounds.getRegulatedMandatoryGrounds() != null || grounds.getRegulatedDiscretionaryGrounds() != null) {
            grounds.setShowRegulatedReasonsPage(YesOrNo.from(showsRegulatedReasonsPage(grounds)));
        }
        if (caseData.getClaimDueToRentArrears() == YesOrNo.YES) {
            grounds.setShowAssuredReasonsPage(YesOrNo.YES);
        } else if (caseData.getClaimDueToRentArrears() == YesOrNo.NO) {
            grounds.setShowAssuredReasonsPage(YesOrNo.from(showsPrivateLandlordNoArrearsReasonsPage(grounds)));
        }
    }

    /** Any ground chosen, as each of a regulated tenancy's grounds has a reason. */
    public static boolean showsRegulatedReasonsPage(PrivateLandlordGroundsForPossession grounds) {
        return Stream.concat(
                Objects.<Set<PrivateLandlordRegulatedMandatoryGround>>requireNonNullElse(
                    grounds.getRegulatedMandatoryGrounds(), Set.of()).stream()
                    .map(PrivateLandlordRegulatedMandatoryGround::getGround),
                Objects.<Set<PrivateLandlordRegulatedDiscretionaryGround>>requireNonNullElse(
                    grounds.getRegulatedDiscretionaryGrounds(), Set.of()).stream()
                    .map(PrivateLandlordRegulatedDiscretionaryGround::getGround))
            .anyMatch(Objects::nonNull);
    }

    /** Any ground other than a rent arrears one, or another ground described by the user. */
    public static boolean showsPrivateLandlordNoArrearsReasonsPage(PrivateLandlordGroundsForPossession grounds) {
        boolean groundNeedingReason = Stream.<Collection<? extends PrivateLandlordAssuredGroundOption>>of(
                grounds.getNoArrearsMandatoryGrounds(), grounds.getNoArrearsDiscretionaryGrounds())
            .filter(Objects::nonNull)
            .flatMap(Collection::stream)
            .anyMatch(option -> !option.getGround().isRentArrears());
        return groundNeedingReason || !CollectionUtils.isEmpty(grounds.getNoArrearsOtherGround());
    }

    private void applyWalesFlags(PCSCase caseData) {
        OccupationLicenceDetailsWales details = caseData.getOccupationLicenceDetailsWales();
        OccupationLicenceTypeWales type = details == null ? null : details.getOccupationLicenceTypeWales();
        if (type == null) {
            return;
        }
        boolean otherContract = isPrivateLandlordOtherContractWales(caseData, type);
        if (caseData.isPrivateLandlordCase()) {
            caseData.privateLandlordClaim().setShowPrivateLandlordOtherContractGroundsWales(
                YesOrNo.from(otherContract));
        }
        if (otherContract) {
            applyWalesOtherContractFlags(caseData, caseData.privateLandlordClaim());
        } else if (type == OccupationLicenceTypeWales.SECURE_CONTRACT) {
            SecureContractGroundsForPossessionWales grounds = caseData.getSecureContractGroundsForPossessionWales();
            if (grounds != null) {
                applyWalesRouting(caseData, secureWalesRouting(
                    discretionaryOf(caseData, grounds),
                    Objects.requireNonNullElse(grounds.getMandatoryGrounds(), Set.of())));
            }
        } else {
            GroundsForPossessionWales grounds = caseData.getGroundsForPossessionWales();
            if (grounds != null) {
                applyWalesRouting(caseData, standardWalesRouting(
                    discretionaryOf(caseData, grounds),
                    Objects.requireNonNullElse(grounds.getMandatoryGrounds(), Set.of())));
            }
        }
    }

    /** A private landlord's claim on a contract that is neither a standard nor a secure one. */
    public static boolean isPrivateLandlordOtherContractWales(PCSCase caseData, OccupationLicenceTypeWales type) {
        return caseData.isPrivateLandlordCase() && type == OccupationLicenceTypeWales.OTHER;
    }

    private static void applyWalesOtherContractFlags(PCSCase caseData, PrivateLandlordClaim claim) {
        Set<IntroductoryDemotedOrOtherGrounds> grounds = claim.getPrivateLandlordOtherContractGroundsWales();
        if (grounds != null && !grounds.isEmpty()) {
            claim.setShowPrivateLandlordOtherContractReasonsWales(YesOrNo.from(
                showsOtherContractReasonsPageWales(grounds)));
        }
        caseData.setShowReasonsForGroundsPageWales(YesOrNo.NO);
        caseData.setShowASBQuestionsPageWales(YesOrNo.NO);
    }

    /** Any ground other than rent arrears. */
    public static boolean showsOtherContractReasonsPageWales(Set<IntroductoryDemotedOrOtherGrounds> grounds) {
        return grounds.stream().anyMatch(ground -> ground != IntroductoryDemotedOrOtherGrounds.RENT_ARREARS);
    }

    /**
     * The antisocial behaviour questions are asked after the reasons page when it is, as the reasons page asks about
     * that ground too.
     */
    private static void applyWalesRouting(PCSCase caseData, WalesGroundsRouting routing) {
        caseData.setShowReasonsForGroundsPageWales(routing.reasons());
        caseData.setShowASBQuestionsPageWales(routing.reasons() == YesOrNo.YES
            ? YesOrNo.from(hasAntisocialBehaviourGroundWales(caseData))
            : routing.asbQuestions());
    }

    public static WalesGroundsRouting standardWalesRouting(Set<DiscretionaryGroundWales> discretionary,
                                                           Set<MandatoryGroundWales> mandatory) {
        boolean asb = discretionary.contains(DiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157);
        boolean otherBreach = discretionary.contains(DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157);
        boolean estateManagement = discretionary.contains(DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160);
        boolean mandatoryWithoutArrears = mandatory.stream()
            .anyMatch(ground -> ground != MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181
                && ground != MandatoryGroundWales.SERIOUS_ARREARS_FIXED_TERM_S187);
        return WalesGroundsRouting.of(asb, otherBreach || estateManagement || mandatoryWithoutArrears);
    }

    public static WalesGroundsRouting secureWalesRouting(Set<SecureContractDiscretionaryGroundsWales> discretionary,
                                                         Set<SecureContractMandatoryGroundsWales> mandatory) {
        boolean asb = discretionary.contains(SecureContractDiscretionaryGroundsWales.ANTISOCIAL_BEHAVIOUR_S157);
        boolean otherBreach =
            discretionary.contains(SecureContractDiscretionaryGroundsWales.OTHER_BREACH_OF_CONTRACT_S157);
        boolean estateManagement =
            discretionary.contains(SecureContractDiscretionaryGroundsWales.ESTATE_MANAGEMENT_GROUNDS_S160);
        return WalesGroundsRouting.of(asb, otherBreach || estateManagement || !mandatory.isEmpty());
    }

    /** Whether the antisocial behaviour ground is chosen, in the grounds of the chosen contract type. */
    public static boolean hasAntisocialBehaviourGroundWales(PCSCase caseData) {
        OccupationLicenceDetailsWales details = caseData.getOccupationLicenceDetailsWales();
        OccupationLicenceTypeWales type = details == null ? null : details.getOccupationLicenceTypeWales();
        if (type == OccupationLicenceTypeWales.SECURE_CONTRACT) {
            SecureContractGroundsForPossessionWales secure = caseData.getSecureContractGroundsForPossessionWales();
            return secure != null && discretionaryOf(caseData, secure)
                .contains(SecureContractDiscretionaryGroundsWales.ANTISOCIAL_BEHAVIOUR_S157);
        }
        GroundsForPossessionWales standard = caseData.getGroundsForPossessionWales();
        return standard != null
            && discretionaryOf(caseData, standard).contains(DiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157);
    }

    /** The private landlord's list is only read while the claim is a private landlord one. */
    private static Set<DiscretionaryGroundWales> discretionaryOf(PCSCase caseData,
                                                                 GroundsForPossessionWales grounds) {
        return caseData.isPrivateLandlordCase() ? grounds.chosenDiscretionaryGrounds()
            : Objects.requireNonNullElse(grounds.getDiscretionaryGrounds(), Set.of());
    }

    private static Set<SecureContractDiscretionaryGroundsWales> discretionaryOf(
        PCSCase caseData, SecureContractGroundsForPossessionWales grounds) {
        return caseData.isPrivateLandlordCase() ? grounds.chosenDiscretionaryGrounds()
            : Objects.requireNonNullElse(grounds.getDiscretionaryGrounds(), Set.of());
    }
}
