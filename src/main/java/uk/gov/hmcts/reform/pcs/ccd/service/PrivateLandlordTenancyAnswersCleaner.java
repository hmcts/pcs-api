package uk.gov.hmcts.reform.pcs.ccd.service;

import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredNoArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.NoRentArrearsGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.RentArrearsGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.RentSectionRoutingService;

import java.util.Optional;
import java.util.Set;

/**
 * Drops the answers a legal representative gave for a private landlord's tenancy that the current answers no longer
 * ask for, so the saved claim holds only what applies.
 *
 * <p>A clear made in a page's mid-event reaches the draft only as a value the page writes. A null, or an empty
 * unwrapped object, writes no field, and the answers of a page that the new answer hides are left out of those the
 * task list compares, so the draft would keep them. Grounds are therefore cleared to empty sets. A text or yes or no
 * answer has no empty value, so one left behind is dropped on submit, when the claim is built from these objects.
 */
@Component
public class PrivateLandlordTenancyAnswersCleaner {

    /**
     * After the tenancy page: the social landlord type question is not asked, and details of another type only
     * apply to the Other type. Answers on later pages are not available here, so they are cleared on submit.
     */
    public void clearAnswersNotAskedFor(PCSCase caseData) {
        TenancyLicenceDetails tenancy = caseData.getTenancyLicenceDetails();
        tenancy.setTypeOfTenancyLicence(null);
        if (tenancy.combinedLicenceType() != CombinedLicenceType.OTHER) {
            tenancy.setDetailsOfOtherTypeOfTenancyLicence(null);
        }
    }

    /**
     * On submit, when every page's answers are present: keep only the grounds of the tenancy type chosen and the
     * route taken, a rent arrears ground on the no-arrears list taking the rent arrears route, and drop the rent
     * answers when the rent section does not apply to the grounds left.
     */
    public void clearStaleAnswers(PCSCase caseData, RentSectionRoutingService rentSectionRoutingService) {
        TenancyLicenceDetails tenancy = caseData.getTenancyLicenceDetails();
        CombinedLicenceType type = tenancy != null ? tenancy.combinedLicenceType() : null;
        if (type == null) {
            return;
        }

        if (type != CombinedLicenceType.ASSURED_TENANCY && hasAssuredAnswers(caseData)) {
            clearAssuredAnswers(caseData);
        }
        if (type != CombinedLicenceType.REGULATED_TENANCY && hasRegulatedAnswers(caseData)) {
            clearRegulatedAnswers(caseData);
        }
        if (type != CombinedLicenceType.EXCLUDED_TENANCY && type != CombinedLicenceType.OTHER
            && hasShortListAnswers(caseData)) {
            clearShortListAnswers(caseData);
        }
        if (type == CombinedLicenceType.ASSURED_TENANCY && caseData.getClaimDueToRentArrears() != null) {
            PrivateLandlordRentArrearsRoute.applyTo(caseData);
            clearAssuredRouteNotTaken(caseData);
        }
        if (type == CombinedLicenceType.REGULATED_TENANCY && !grounds(caseData).hasRegulatedGround1()) {
            grounds(caseData).setRegulatedOwedRent(null);
        }
        if (type != CombinedLicenceType.ASSURED_TENANCY) {
            caseData.setClaimDueToRentArrears(YesOrNo.from(claimsRentArrears(caseData, type)));
        }

        if (rentSectionRoutingService.shouldShowRentSection(caseData) != YesOrNo.YES) {
            caseData.setRentDetails(new RentDetails());
            caseData.setRentArrears(new RentArrearsSection());
            caseData.setShowRentSectionPage(null);
        }
    }

    /**
     * After "Do your grounds for possession include rent arrears?" on an assured tenancy: keep only the grounds of
     * the route chosen.
     */
    public void clearAssuredRouteNotTaken(PCSCase caseData) {
        PrivateLandlordGroundsForPossession grounds = grounds(caseData);
        if (caseData.getClaimDueToRentArrears() == YesOrNo.YES) {
            grounds.setNoArrearsMandatoryGrounds(Set.of());
            grounds.setNoArrearsDiscretionaryGrounds(Set.of());
            grounds.setNoArrearsOtherGround(Set.of());
            grounds.setNoArrearsOtherGroundDescription(null);
        } else {
            caseData.setAssuredRentArrearsPossessionGrounds(
                AssuredRentArrearsPossessionGrounds.builder().rentArrearsGrounds(Set.of()).build());
            caseData.setHasOtherAdditionalGrounds(null);
            grounds.setAdditionalMandatoryGrounds(Set.of());
            grounds.setAdditionalDiscretionaryGrounds(Set.of());
            grounds.setAdditionalOtherGround(Set.of());
            grounds.setAdditionalOtherGroundDescription(null);
        }
    }


    /**
     * Whether a claim on a tenancy other than an assured one is for rent arrears: on a regulated tenancy, rent owed
     * with Ground 1; on an excluded or other tenancy, the rent arrears ground. An assured tenancy asks it directly.
     */
    private static boolean claimsRentArrears(PCSCase caseData, CombinedLicenceType type) {
        if (type == CombinedLicenceType.REGULATED_TENANCY) {
            return grounds(caseData).hasRegulatedGround1()
                && grounds(caseData).getRegulatedOwedRent() == VerticalYesNo.YES;
        }
        IntroductoryDemotedOtherGroundsForPossession grounds =
            caseData.getIntroductoryDemotedOrOtherGroundsForPossession();
        return grounds != null && grounds.getIntroductoryDemotedOrOtherGrounds() != null
            && grounds.getIntroductoryDemotedOrOtherGrounds().contains(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS);
    }

    private static boolean hasAssuredAnswers(PCSCase caseData) {
        PrivateLandlordGroundsForPossession grounds = grounds(caseData);
        AssuredRentArrearsPossessionGrounds rentArrearsGrounds = caseData.getAssuredRentArrearsPossessionGrounds();
        return caseData.getClaimDueToRentArrears() != null
            || rentArrearsGrounds != null && !CollectionUtils.isEmpty(rentArrearsGrounds.getRentArrearsGrounds())
            || !CollectionUtils.isEmpty(grounds.getAdditionalMandatoryGrounds())
            || !CollectionUtils.isEmpty(grounds.getAdditionalDiscretionaryGrounds())
            || !CollectionUtils.isEmpty(grounds.getAdditionalOtherGround())
            || !CollectionUtils.isEmpty(grounds.getNoArrearsMandatoryGrounds())
            || !CollectionUtils.isEmpty(grounds.getNoArrearsDiscretionaryGrounds())
            || !CollectionUtils.isEmpty(grounds.getNoArrearsOtherGround());
    }

    private static void clearAssuredAnswers(PCSCase caseData) {
        caseData.setClaimDueToRentArrears(null);
        caseData.setHasOtherAdditionalGrounds(null);
        caseData.setAssuredRentArrearsPossessionGrounds(new AssuredRentArrearsPossessionGrounds());
        caseData.setRentArrearsGroundsReasons(new RentArrearsGroundsReasons());
        caseData.setNoRentArrearsGroundsOptions(new AssuredNoArrearsPossessionGrounds());
        caseData.setNoRentArrearsGroundsReasons(new NoRentArrearsGroundsReasons());
        PrivateLandlordGroundsForPossession grounds = grounds(caseData);
        grounds.setAdditionalMandatoryGrounds(null);
        grounds.setAdditionalDiscretionaryGrounds(null);
        grounds.setAdditionalOtherGround(null);
        grounds.setAdditionalOtherGroundDescription(null);
        grounds.setNoArrearsMandatoryGrounds(null);
        grounds.setNoArrearsDiscretionaryGrounds(null);
        grounds.setNoArrearsOtherGround(null);
        grounds.setNoArrearsOtherGroundDescription(null);
        grounds.setShowAssuredReasonsPage(null);
        caseData.privateLandlordClaim().setAssuredGroundReasons(new PrivateLandlordAssuredGroundReasons());
    }

    private static boolean hasRegulatedAnswers(PCSCase caseData) {
        PrivateLandlordGroundsForPossession grounds = grounds(caseData);
        return !CollectionUtils.isEmpty(grounds.getRegulatedMandatoryGrounds())
            || !CollectionUtils.isEmpty(grounds.getRegulatedDiscretionaryGrounds())
            || grounds.getRegulatedOwedRent() != null;
    }

    private static void clearRegulatedAnswers(PCSCase caseData) {
        PrivateLandlordGroundsForPossession grounds = grounds(caseData);
        grounds.setRegulatedMandatoryGrounds(null);
        grounds.setRegulatedDiscretionaryGrounds(null);
        grounds.setRegulatedOtherGroundDescription(null);
        grounds.setRegulatedOwedRent(null);
        grounds.setShowRegulatedReasonsPage(null);
        caseData.privateLandlordClaim().setRegulatedGroundReasons(new PrivateLandlordRegulatedGroundReasons());
    }

    private static boolean hasShortListAnswers(PCSCase caseData) {
        IntroductoryDemotedOtherGroundsForPossession grounds =
            caseData.getIntroductoryDemotedOrOtherGroundsForPossession();
        return grounds != null && (grounds.getHasIntroductoryDemotedOtherGroundsForPossession() != null
            || !CollectionUtils.isEmpty(grounds.getIntroductoryDemotedOrOtherGrounds()));
    }

    private static void clearShortListAnswers(PCSCase caseData) {
        caseData.setIntroductoryDemotedOrOtherGroundsForPossession(new IntroductoryDemotedOtherGroundsForPossession());
        caseData.setIntroductoryDemotedOtherGroundReason(new IntroductoryDemotedOtherGroundReason());
        caseData.setShowIntroductoryDemotedOtherGroundReasonPage(null);
    }

    private static PrivateLandlordGroundsForPossession grounds(PCSCase caseData) {
        PrivateLandlordGroundsForPossession grounds =
            Optional.ofNullable(caseData.privateLandlordClaim().getGroundsForPossession())
                .orElseGet(PrivateLandlordGroundsForPossession::new);
        caseData.privateLandlordClaim().setGroundsForPossession(grounds);
        return grounds;
    }

}
