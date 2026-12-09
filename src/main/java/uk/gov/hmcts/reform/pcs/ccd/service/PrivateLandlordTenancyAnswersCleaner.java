package uk.gov.hmcts.reform.pcs.ccd.service;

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

import java.util.Optional;

/**
 * Drops the answers a legal representative gave for a private landlord's tenancy that the current answers no longer
 * ask for, so the saved claim holds only what applies. Unwrapped answers are replaced by empty objects rather than
 * nulled, as a null unwrapped object writes no fields and Manage Case would keep the old values.
 */
@Component
public class PrivateLandlordTenancyAnswersCleaner {

    /**
     * After the tenancy page: keep only the grounds of the tenancy type chosen. When grounds of another type were
     * held, the type has changed, so the rent answers given for it go too.
     */
    public void clearAnswersNotAskedFor(PCSCase caseData) {
        TenancyLicenceDetails tenancy = caseData.getTenancyLicenceDetails();
        tenancy.setTypeOfTenancyLicence(null);
        CombinedLicenceType type = tenancy.combinedLicenceType();
        if (type != CombinedLicenceType.OTHER) {
            tenancy.setDetailsOfOtherTypeOfTenancyLicence(null);
        }

        boolean typeChanged = false;
        if (type != CombinedLicenceType.ASSURED_TENANCY && hasAssuredAnswers(caseData)) {
            clearAssuredAnswers(caseData);
            typeChanged = true;
        }
        if (type != CombinedLicenceType.REGULATED_TENANCY && hasRegulatedAnswers(caseData)) {
            clearRegulatedAnswers(caseData);
            typeChanged = true;
        }
        if (type != CombinedLicenceType.EXCLUDED_TENANCY && type != CombinedLicenceType.OTHER
            && hasShortListAnswers(caseData)) {
            clearShortListAnswers(caseData);
            typeChanged = true;
        }
        if (typeChanged) {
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
            grounds.setNoArrearsMandatoryGrounds(null);
            grounds.setNoArrearsDiscretionaryGrounds(null);
            grounds.setNoArrearsOtherGround(null);
            grounds.setNoArrearsOtherGroundDescription(null);
        } else {
            caseData.setAssuredRentArrearsPossessionGrounds(new AssuredRentArrearsPossessionGrounds());
            caseData.setHasOtherAdditionalGrounds(null);
            grounds.setAdditionalMandatoryGrounds(null);
            grounds.setAdditionalDiscretionaryGrounds(null);
            grounds.setAdditionalOtherGround(null);
            grounds.setAdditionalOtherGroundDescription(null);
        }
        grounds.setShowAssuredReasonsPage(null);
        caseData.privateLandlordClaim().setAssuredGroundReasons(new PrivateLandlordAssuredGroundReasons());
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
