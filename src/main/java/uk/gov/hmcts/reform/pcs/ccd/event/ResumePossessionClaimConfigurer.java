package uk.gov.hmcts.reform.pcs.ccd.event;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.common.PageConfigurer;
import uk.gov.hmcts.reform.pcs.ccd.page.makeaclaim.StatementOfTruth;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.AdditionalClaimantsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.AdditionalReasonsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.AlternativesToPossessionOptions;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.AssuredNoArrearsGroundsForPossessionPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.CheckingNotice;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClaimMadeForPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClaimSummaryPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClaimTypeNotEligibleEngland;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClaimTypeNotEligibleWales;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClaimantCircumstancesPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClaimantInformationPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClaimantTypeNotEligibleEngland;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClaimantTypeNotEligibleWales;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClientClaimantDetailsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.CompletingYourClaim;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.DefendantCircumstancesPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.DefendantsDetails;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.DemotionOfTenancyHousingActOptions;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.DemotionOfTenancyOrderReason;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ExemptLandlord;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.GeneralApplication;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.GroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.IntroductoryDemotedOrOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.IntroductoryDemotedOtherGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.LitigationFriendNotEligible;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.MediationAndSettlement;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.MoneyJudgment;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.NoRentArrearsGroundsForPossessionReason;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.NoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.PreActionProtocol;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.RentArrears;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.RentArrearsGroundForPossessionAdditionalGrounds;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.RentArrearsGroundsForPossessionPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.RentArrearsGroundsForPossessionReasons;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.RentArrearsOrBreachOfTenancyGround;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.RentDetailsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ResumeClaim;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.SecureOrFlexibleGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.SecureOrFlexibleGroundsForPossessionReasons;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.SelectClaimType;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.SelectClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.StatementOfExpressTerms;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.SuspensionOfRightToBuyHousingActOptions;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.SuspensionOfRightToBuyOrderReason;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.SuspensionToBuyDemotionOfTenancyActs;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.SuspensionToBuyDemotionOfTenancyOrderReasons;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.TenancyLicenceDetailsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.UnderlesseeOrMortgageeDetailsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.UnderlesseeOrMortgageeEntitledToClaimRelief;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.UploadAdditionalDocumentsDetails;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.WalesCheckingNotice;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.WantToUploadDocuments;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordAssuredAdditionalGroundsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordAssuredGroundsReasonsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordAssuredNoArrearsGroundsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordRegulatedGroundsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordRegulatedGroundsReasonsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord.PrivateLandlordRegulatedOwedRentPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.ASBQuestionsWales;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.DocumentsYouveUploadedChecklistPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.GroundsForPossessionWalesPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.OccupationLicenceDetailsWalesPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.PrivateLandlordOtherContractGroundsWalesPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.PrivateLandlordOtherContractReasonsWalesPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.ProhibitedConductWales;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.ReasonsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.SecureContractGroundsForPossessionWalesPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales.UploadRequiredDocumentsWales;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.ClaimRoutingFlags;

import static uk.gov.hmcts.reform.pcs.ccd.event.ClaimTaskListSections.aboutTheDefendants;
import static uk.gov.hmcts.reform.pcs.ccd.event.ClaimTaskListSections.aboutTheNotice;
import static uk.gov.hmcts.reform.pcs.ccd.event.ClaimTaskListSections.aboutTheTenancy;
import static uk.gov.hmcts.reform.pcs.ccd.event.ClaimTaskListSections.aboutYou;
import static uk.gov.hmcts.reform.pcs.ccd.event.ClaimTaskListSections.checkYourAnswersAndSubmit;
import static uk.gov.hmcts.reform.pcs.ccd.event.ClaimTaskListSections.circumstances;
import static uk.gov.hmcts.reform.pcs.ccd.event.ClaimTaskListSections.proofOfRentArrears;
import static uk.gov.hmcts.reform.pcs.ccd.event.ClaimTaskListSections.uploadDocuments;

@Component
@AllArgsConstructor
public class ResumePossessionClaimConfigurer implements PageConfigurer {

    private final ResumeClaim resumeClaim;
    private final ClaimRoutingFlags claimRoutingFlags;
    private final ClaimMadeForPage claimMadeForPage;
    private final ClientClaimantDetailsPage clientClaimantDetailsPage;
    private final AdditionalClaimantsPage additionalClaimantsPage;
    private final SelectClaimantType selectClaimantType;
    private final NoticeDetails noticeDetails;
    private final UploadAdditionalDocumentsDetails uploadAdditionalDocumentsDetails;
    private final TenancyLicenceDetailsPage tenancyLicenceDetails;
    private final ContactPreferences contactPreferences;
    private final DefendantsDetails defendantsDetails;
    private final NoRentArrearsGroundsForPossessionReason noRentArrearsGroundsForPossessionReason;
    private final AdditionalReasonsForPossession additionalReasonsForPossession;
    private final SecureOrFlexibleGroundsForPossession secureOrFlexibleGroundsForPossession;
    private final SecureOrFlexibleGroundsForPossessionReasons secureOrFlexibleGroundsForPossessionReasons;
    private final MediationAndSettlement mediationAndSettlement;
    private final ClaimantCircumstancesPage claimantCircumstancesPage;
    private final IntroductoryDemotedOtherGroundsReasons introductoryDemotedOtherGroundsReasons;
    private final IntroductoryDemotedOrOtherGroundsForPossession introductoryDemotedOrOtherGroundsForPossession;
    private final RentArrearsGroundsForPossessionReasons rentArrearsGroundsForPossessionReasons;
    private final SuspensionToBuyDemotionOfTenancyOrderReasons suspensionToBuyDemotionOfTenancyOrderReasons;
    private final DefendantCircumstancesPage defendantCircumstancesPage;
    private final SuspensionOfRightToBuyOrderReason suspensionOfRightToBuyOrderReason;
    private final StatementOfExpressTerms statementOfExpressTerms;
    private final DemotionOfTenancyOrderReason demotionOfTenancyOrderReason;
    private final ClaimantInformationPage claimantInformationPage;
    private final ExemptLandlord exemptLandlord;
    private final ProhibitedConductWales prohibitedConductWalesPage;
    private final OccupationLicenceDetailsWalesPage occupationLicenceDetailsWalesPage;
    private final GroundsForPossessionWalesPage groundsForPossessionWales;
    private final SecureContractGroundsForPossessionWalesPage secureContractGroundsForPossessionWales;
    private final ReasonsForPossessionWales reasonsForPossessionWales;
    private final RentArrearsGroundsForPossessionPage rentArrearsGroundsForPossessionPage;
    private final RentArrearsGroundForPossessionAdditionalGrounds rentArrearsGroundForPossessionAdditionalGrounds;
    private final AssuredNoArrearsGroundsForPossessionPage noRentArrearsGroundsForPossessionOptions;
    private final CheckingNotice checkingNotice;
    private final WalesCheckingNotice walesCheckingNotice;
    private final ASBQuestionsWales asbQuestionsWales;
    private final UnderlesseeOrMortgageeDetailsPage underlesseeOrMortgageeDetailsPage;
    private final RentDetailsPage rentDetailsPage;
    private final RentArrears rentArrears;
    private final UploadRequiredDocumentsWales uploadRequiredDocumentsWales;
    private final PreActionProtocol preActionProtocol;
    private final WantToUploadDocuments wantToUploadDocuments;
    private final DocumentsYouveUploadedChecklistPage documentsYouveUploadedChecklistPage;
    private final GroundsForPossession groundsForPossession;
    private final PrivateLandlordOtherContractGroundsWalesPage privateLandlordOtherContractGroundsWalesPage;
    private final PrivateLandlordOtherContractReasonsWalesPage privateLandlordOtherContractReasonsWalesPage;
    private final PrivateLandlordAssuredAdditionalGroundsPage privateLandlordAssuredAdditionalGroundsPage;
    private final PrivateLandlordAssuredNoArrearsGroundsPage privateLandlordAssuredNoArrearsGroundsPage;
    private final PrivateLandlordAssuredGroundsReasonsPage privateLandlordAssuredGroundsReasonsPage;
    private final PrivateLandlordRegulatedGroundsPage privateLandlordRegulatedGroundsPage;
    private final PrivateLandlordRegulatedOwedRentPage privateLandlordRegulatedOwedRentPage;
    private final PrivateLandlordRegulatedGroundsReasonsPage privateLandlordRegulatedGroundsReasonsPage;

    @Override
    public void configurePages(PageBuilder pageBuilder) {
        pageBuilder
            .section(aboutYou())
            .add(resumeClaim)
            .add(claimMadeForPage)
            .add(new LitigationFriendNotEligible())
            .add(claimantInformationPage)
            .add(selectClaimantType)
            .add(new ClaimantTypeNotEligibleEngland())
            .add(new ClaimantTypeNotEligibleWales())
            .add(new SelectClaimType())
            .add(new ClaimTypeNotEligibleEngland())
            .add(new ClaimTypeNotEligibleWales())
            .add(clientClaimantDetailsPage)
            .add(additionalClaimantsPage)
            .add(exemptLandlord)
            .add(contactPreferences)
            .section(aboutTheDefendants())
            .add(defendantsDetails)
            .section(aboutTheTenancy())
            .add(tenancyLicenceDetails)
            .add(occupationLicenceDetailsWalesPage)
            .add(groundsForPossessionWales)
            .add(secureContractGroundsForPossessionWales)
            .add(privateLandlordOtherContractGroundsWalesPage)
            .add(privateLandlordOtherContractReasonsWalesPage)
            .add(reasonsForPossessionWales)
            .add(asbQuestionsWales)
            .add(secureOrFlexibleGroundsForPossession)
            .add(new RentArrearsOrBreachOfTenancyGround())
            .add(secureOrFlexibleGroundsForPossessionReasons)
            .add(introductoryDemotedOrOtherGroundsForPossession)
            .add(introductoryDemotedOtherGroundsReasons)
            .add(groundsForPossession)
            .add(rentArrearsGroundsForPossessionPage)
            .add(rentArrearsGroundForPossessionAdditionalGrounds)
            .add(privateLandlordAssuredAdditionalGroundsPage)
            .add(rentArrearsGroundsForPossessionReasons)
            .add(noRentArrearsGroundsForPossessionOptions)
            .add(privateLandlordAssuredNoArrearsGroundsPage)
            .add(noRentArrearsGroundsForPossessionReason)
            .add(privateLandlordAssuredGroundsReasonsPage)
            .add(privateLandlordRegulatedGroundsPage)
            .add(privateLandlordRegulatedOwedRentPage)
            .add(privateLandlordRegulatedGroundsReasonsPage)
            .add(preActionProtocol)
            .add(mediationAndSettlement)
            .section(aboutTheNotice())
            .add(checkingNotice)
            .add(walesCheckingNotice)
            .add(noticeDetails)
            .section(proofOfRentArrears(claimRoutingFlags::claimsRentArrears))
            .add(rentDetailsPage)
            .add(rentArrears)
            .add(new MoneyJudgment())
            .section(circumstances())
            .add(claimantCircumstancesPage)
            .add(defendantCircumstancesPage)
            .add(prohibitedConductWalesPage)
            .add(new AlternativesToPossessionOptions())
            .add(new SuspensionOfRightToBuyHousingActOptions())
            .add(suspensionOfRightToBuyOrderReason)
            .add(new DemotionOfTenancyHousingActOptions())
            .add(new SuspensionToBuyDemotionOfTenancyActs())
            .add(statementOfExpressTerms)
            .add(demotionOfTenancyOrderReason)
            .add(suspensionToBuyDemotionOfTenancyOrderReasons)
            .add(additionalReasonsForPossession)
            .add(new UnderlesseeOrMortgageeEntitledToClaimRelief())
            .add(underlesseeOrMortgageeDetailsPage)
            .section(uploadDocuments())
            .add(uploadRequiredDocumentsWales)
            //TO DO will be routed later on correctly using tech debt ticket
            .add(wantToUploadDocuments)
            .add(uploadAdditionalDocumentsDetails)
            .add(documentsYouveUploadedChecklistPage)
            .section(checkYourAnswersAndSubmit())
            .add(new ClaimSummaryPage())
            .add(new GeneralApplication())
            .add(new LanguageUsed())
            .add(new CompletingYourClaim())
            .add(new StatementOfTruth());
    }

}
