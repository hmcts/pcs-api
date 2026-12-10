package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;
import static uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType.COMMUNITY_LANDLORD;
import static uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType.PROVIDER_OF_SOCIAL_HOUSING;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;
import static uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry.ENGLAND;
import static uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry.WALES;

@Component
@AllArgsConstructor
public class SelectClaimantType implements CcdPageConfiguration {

    private final DraftCaseDataService draftCaseDataService;
    private final FeatureToggleService featureToggleService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("selectClaimantType", this::midEvent)
            .pageLabel("Claimant type")
            .label("selectClaimantType-info", """
                        ---
                        A claimant is the person or organisation who is making the possession claim.
                        """)
            .readonly(PCSCase::getLegislativeCountry, NEVER_SHOW, true)
            .readonly(PCSCase::getRegionId, NEVER_SHOW, true)
            .readonly(PCSCase::getCaseManagementLocationNumber, NEVER_SHOW, true)
            .readonly(PCSCase::getClaimantTypePrivateLandlord, NEVER_SHOW, true)
            .mandatory(PCSCase::getClaimantType)
            .label("selectClaimantType-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {

        long caseReference = details.getId();
        PCSCase caseData = details.getData();

        if (caseData.getResumeClaimKeepAnswers() == YesOrNo.NO) {
            draftCaseDataService.deleteUnsubmittedCaseData(caseReference, resumePossessionClaim);
            caseData.setHasUnsubmittedCaseData(YesOrNo.NO); // To hide the ResumeClaim page if navigating backwards
        }

        String selectedValue = caseData.getClaimantType().getValueCode();

        ClaimantType claimantType = ClaimantType.valueOf(selectedValue);

        LegislativeCountry legislativeCountry = caseData.getLegislativeCountry();

        boolean privateLandlordAllowed = ClaimantType.isPrivateLandlord(claimantType)
            && featureToggleService.isEnabled(FeatureFlag.LR_PRIVATE_LANDLORD_MAKE_A_CLAIM);

        caseData.setShowClaimantTypeNotEligibleEngland(
            YesOrNo.from(isNotEligibleInEngland(legislativeCountry, claimantType, privateLandlordAllowed)));

        caseData.setShowClaimantTypeNotEligibleWales(
            YesOrNo.from(isNotEligibleInWales(legislativeCountry, claimantType, privateLandlordAllowed)));

        caseData.setClaimantTypePrivateLandlord(YesOrNo.from(privateLandlordAllowed));

        if (privateLandlordAllowed) {
            clearAnswersForHiddenPages(caseData);
            clearSocialLandlordNoticeAnswers(caseData);
        } else {
            clearPrivateLandlordNoticeAnswers(caseData);
        }

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(caseData)
            .build();
    }

    // Answers left from an earlier claimant type on pages a private landlord never sees.
    private void clearAnswersForHiddenPages(PCSCase caseData) {
        caseData.setPreActionProtocolCompleted(null);
        caseData.setPreActionProtocolIncompleteExplanation(null);
        caseData.setAlternativesToPossession(null);
        caseData.setSuspensionOfRightToBuy(null);
        caseData.setDemotionOfTenancy(null);
        caseData.setSuspensionOfRightToBuyDemotionOfTenancy(null);
        caseData.setProhibitedConductWalesClaim(null);
        caseData.setProhibitedConductWalesClaimDetails(null);
        caseData.setPeriodicContractTermsWales(null);
        clearUnderlesseeOrMortgageeAnswers(caseData);
    }

    // A private landlord is never asked about an underlessee or mortgagee; the answer is recorded as No on submit.
    private void clearUnderlesseeOrMortgageeAnswers(PCSCase caseData) {
        caseData.setHasUnderlesseeOrMortgagee(null);
        caseData.setUnderlesseeOrMortgagee1(null);
        caseData.setAddAdditionalUnderlesseeOrMortgagee(null);
        caseData.setAdditionalUnderlesseeOrMortgagee(null);
    }

    // A private landlord records notice by the multi-select method; everyone else by the single-select.
    private void clearSocialLandlordNoticeAnswers(PCSCase caseData) {
        NoticeServedDetails details = caseData.getNoticeServedDetails();
        if (details == null) {
            return;
        }
        details.setServiceMethod(null);
        details.setHandedOverDateTime(null);
        details.setEmailSentDateTime(null);
        details.setOtherElectronicDateTime(null);
        details.setOtherDateTime(null);
        details.setAbleToUploadDocument(null);
    }

    private void clearPrivateLandlordNoticeAnswers(PCSCase caseData) {
        caseData.setNoticeNotServedReason(null);
        NoticeServedDetails details = caseData.getNoticeServedDetails();
        if (details == null) {
            return;
        }
        details.setServiceMethods(null);
        details.setHandedOverDate(null);
        details.setEmailSentDate(null);
        details.setOtherElectronicDate(null);
        details.setOtherDate(null);
        details.setPrivateLandlordAbleToUploadDocument(null);
    }

    private boolean isNotEligibleInEngland(LegislativeCountry legislativeCountry, ClaimantType claimantType,
                                           boolean privateLandlordAllowed) {
        return legislativeCountry == ENGLAND && claimantType != PROVIDER_OF_SOCIAL_HOUSING && !privateLandlordAllowed;
    }

    private boolean isNotEligibleInWales(LegislativeCountry legislativeCountry, ClaimantType claimantType,
                                         boolean privateLandlordAllowed) {
        return legislativeCountry == WALES && claimantType != COMMUNITY_LANDLORD && !privateLandlordAllowed;
    }

}
