package uk.gov.hmcts.reform.pcs.ccd.event;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListSection;
import uk.gov.hmcts.reform.pcs.ccd.common.TaskListSectionDeclaration;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.page.makeaclaim.StatementOfTruth;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.AdditionalClaimantsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.AdditionalReasonsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.AlternativesToPossessionOptions;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.AssuredNoArrearsGroundsForPossessionPage;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.CheckingNotice;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClaimMadeForPage;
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
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.ClaimSummaryPage;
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

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.PageConfigurerHelper.verifyAndCount;

@ExtendWith(MockitoExtension.class)
class ResumePossessionClaimConfigurerTest {

    @InjectMocks
    private ResumePossessionClaimConfigurer underTest;

    @Mock
    private ResumeClaim resumeClaim;
    @Mock
    private ClaimRoutingFlags claimRoutingFlags;
    @Mock
    private ClaimMadeForPage claimMadeForPage;
    @Mock
    private ClientClaimantDetailsPage clientClaimantDetailsPage;
    @Mock
    private SelectClaimantType selectClaimantType;
    @Mock
    private NoticeDetails noticeDetails;
    @Mock
    private UploadAdditionalDocumentsDetails uploadAdditionalDocumentsDetails;
    @Mock
    private TenancyLicenceDetailsPage tenancyLicenceDetails;
    @Mock
    private ContactPreferences contactPreferences;
    @Mock
    private DefendantsDetails defendantsDetails;
    @Mock
    private NoRentArrearsGroundsForPossessionReason noRentArrearsGroundsForPossessionReason;
    @Mock
    private AdditionalReasonsForPossession additionalReasonsForPossession;
    @Mock
    private SecureOrFlexibleGroundsForPossession secureOrFlexibleGroundsForPossession;
    @Mock
    private SecureOrFlexibleGroundsForPossessionReasons secureOrFlexibleGroundsForPossessionReasons;
    @Mock
    private MediationAndSettlement mediationAndSettlement;
    @Mock
    private ClaimantCircumstancesPage claimantCircumstancesPage;
    @Mock
    private IntroductoryDemotedOtherGroundsReasons introductoryDemotedOtherGroundsReasons;
    @Mock
    private IntroductoryDemotedOrOtherGroundsForPossession introductoryDemotedOrOtherGroundsForPossession;
    @Mock
    private RentArrearsGroundsForPossessionReasons rentArrearsGroundsForPossessionReasons;
    @Mock
    private SuspensionToBuyDemotionOfTenancyOrderReasons suspensionToBuyDemotionOfTenancyOrderReasons;
    @Mock
    private DefendantCircumstancesPage defendantCircumstancesPage;
    @Mock
    private SuspensionOfRightToBuyOrderReason suspensionOfRightToBuyOrderReason;
    @Mock
    private StatementOfExpressTerms statementOfExpressTerms;
    @Mock
    private DemotionOfTenancyOrderReason demotionOfTenancyOrderReason;
    @Mock
    private ClaimantInformationPage claimantInformationPage;
    @Mock
    private ExemptLandlord exemptLandlord;
    @Mock
    private ProhibitedConductWales prohibitedConductWalesPage;
    @Mock
    private OccupationLicenceDetailsWalesPage occupationLicenceDetailsWalesPage;
    @Mock
    private GroundsForPossessionWalesPage groundsForPossessionWales;
    @Mock
    private SecureContractGroundsForPossessionWalesPage secureContractGroundsForPossessionWales;
    @Mock
    private ReasonsForPossessionWales reasonsForPossessionWales;
    @Mock
    private RentArrearsGroundsForPossessionPage rentArrearsGroundsForPossessionPage;
    @Mock
    private RentArrearsGroundForPossessionAdditionalGrounds rentArrearsGroundForPossessionAdditionalGrounds;
    @Mock
    private AssuredNoArrearsGroundsForPossessionPage noRentArrearsGroundsForPossessionOptions;
    @Mock
    private CheckingNotice checkingNotice;
    @Mock
    private WalesCheckingNotice walesCheckingNotice;
    @Mock
    private ASBQuestionsWales asbQuestionsWales;
    @Mock
    private UnderlesseeOrMortgageeDetailsPage underlesseeOrMortgageeDetailsPage;
    @Mock
    private RentDetailsPage rentDetailsPage;
    @Mock
    private RentArrears rentArrears;
    @Mock
    private PreActionProtocol preActionProtocol;
    @Mock
    private WantToUploadDocuments wantToUploadDocuments;
    @Mock
    private UploadRequiredDocumentsWales uploadRequiredDocumentsWales;
    @Mock
    private DocumentsYouveUploadedChecklistPage documentsYouveUploadedChecklistPage;
    @Mock
    private AdditionalClaimantsPage additionalClaimantsPage;
    @Mock
    private GroundsForPossession groundsForPossession;
    @Mock
    private PrivateLandlordAssuredAdditionalGroundsPage privateLandlordAssuredAdditionalGroundsPage;
    @Mock
    private PrivateLandlordAssuredNoArrearsGroundsPage privateLandlordAssuredNoArrearsGroundsPage;
    @Mock
    private PrivateLandlordAssuredGroundsReasonsPage privateLandlordAssuredGroundsReasonsPage;
    @Mock
    private PrivateLandlordRegulatedGroundsPage privateLandlordRegulatedGroundsPage;
    @Mock
    private PrivateLandlordRegulatedOwedRentPage privateLandlordRegulatedOwedRentPage;
    @Mock
    private PrivateLandlordRegulatedGroundsReasonsPage privateLandlordRegulatedGroundsReasonsPage;
    @Mock
    private PrivateLandlordOtherContractGroundsWalesPage privateLandlordOtherContractGroundsWalesPage;
    @Mock
    private PrivateLandlordOtherContractReasonsWalesPage privateLandlordOtherContractReasonsWalesPage;

    @Test
    void shouldDeclareTheSectionsTheNextStepsTabIsDrawnFrom() {
        // Given
        PageBuilder pageBuilder = mock(PageBuilder.class);
        when(pageBuilder.add(any())).thenReturn(pageBuilder);
        when(pageBuilder.section(any())).thenReturn(pageBuilder);

        // When
        underTest.configurePages(pageBuilder);

        // Then
        ArgumentCaptor<TaskListSectionDeclaration> sections = ArgumentCaptor.forClass(TaskListSectionDeclaration.class);
        Mockito.verify(pageBuilder, Mockito.atLeastOnce()).section(sections.capture());
        assertThat(sections.getAllValues())
            .extracting(TaskListSectionDeclaration::id, TaskListSectionDeclaration::title,
                        declaration -> built(declaration).getGroup())
            .containsExactly(
                tuple("about-you", "About you and your contact preferences", "1. Your claim"),
                tuple("defendants", "About the defendants", "1. Your claim"),
                tuple("tenancy-and-grounds", "About the tenancy and your grounds for possession", "1. Your claim"),
                tuple("notice", "About the notice you served", "1. Your claim"),
                tuple("rent-arrears", "Proof of rent arrears", "1. Your claim"),
                tuple("circumstances", "Circumstances", "1. Your claim"),
                tuple("upload-documents", "Upload documents", "2. Provide evidence"),
                tuple("check-and-submit", "Check your answers and submit", "3. Review and submit"));
    }

    @Test
    void shouldMakeTheRentArrearsSectionApplyWhenTheRoutingFlagsSayTheClaimIsForRentArrears() {
        // Given
        PageBuilder pageBuilder = mock(PageBuilder.class);
        when(pageBuilder.add(any())).thenReturn(pageBuilder);
        when(pageBuilder.section(any())).thenReturn(pageBuilder);
        PCSCase caseData = PCSCase.builder().build();
        when(claimRoutingFlags.claimsRentArrears(caseData)).thenReturn(true);

        // When
        underTest.configurePages(pageBuilder);

        // Then
        ArgumentCaptor<TaskListSectionDeclaration> sections = ArgumentCaptor.forClass(TaskListSectionDeclaration.class);
        Mockito.verify(pageBuilder, Mockito.atLeastOnce()).section(sections.capture());
        TaskListSection<PCSCase> rentArrears = sections.getAllValues().stream()
            .filter(declaration -> declaration.id().equals("rent-arrears"))
            .map(ResumePossessionClaimConfigurerTest::built).findFirst().orElseThrow();
        assertThat(rentArrears.appliesTo(caseData)).isTrue();
    }

    private static TaskListSection<PCSCase> built(TaskListSectionDeclaration declaration) {
        TaskListSection.Builder<PCSCase> builder = TaskListSection.builder(declaration.id(), declaration.title());
        declaration.rules().accept(builder);
        return builder.build();
    }

    @Test
    @SuppressWarnings("squid:S5961")
    void shouldConfigurePagesInCorrectOrder() {
        // Given
        PageBuilder pageBuilder = mock(PageBuilder.class);
        when(pageBuilder.add(any())).thenReturn(pageBuilder);
        when(pageBuilder.section(any())).thenReturn(pageBuilder);

        // When
        underTest.configurePages(pageBuilder);

        // Then
        ArgumentCaptor<CcdPageConfiguration> pageCaptor = ArgumentCaptor.forClass(CcdPageConfiguration.class);
        InOrder inOrder = inOrder(pageBuilder);
        Mockito.verify(pageBuilder, Mockito.atLeastOnce()).add(pageCaptor.capture());
        AtomicInteger verificationCount = new AtomicInteger(0);

        verifySection(inOrder, pageBuilder, "About you and your contact preferences");
        verifyAndCount(inOrder, pageBuilder, resumeClaim, verificationCount);
        verifyAndCount(inOrder, pageBuilder, claimMadeForPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, LitigationFriendNotEligible.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, claimantInformationPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, selectClaimantType, verificationCount);
        verifyAndCount(inOrder, pageBuilder, ClaimantTypeNotEligibleEngland.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, ClaimantTypeNotEligibleWales.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, SelectClaimType.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, ClaimTypeNotEligibleEngland.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, ClaimTypeNotEligibleWales.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, clientClaimantDetailsPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, additionalClaimantsPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, exemptLandlord, verificationCount);
        verifyAndCount(inOrder, pageBuilder, contactPreferences, verificationCount);
        verifySection(inOrder, pageBuilder, "About the defendants");
        verifyAndCount(inOrder, pageBuilder, defendantsDetails, verificationCount);
        verifySection(inOrder, pageBuilder, "About the tenancy and your grounds for possession");
        verifyAndCount(inOrder, pageBuilder, tenancyLicenceDetails, verificationCount);
        verifyAndCount(inOrder, pageBuilder, occupationLicenceDetailsWalesPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, groundsForPossessionWales, verificationCount);
        verifyAndCount(inOrder, pageBuilder, secureContractGroundsForPossessionWales, verificationCount);
        verifyAndCount(inOrder, pageBuilder, privateLandlordOtherContractGroundsWalesPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, privateLandlordOtherContractReasonsWalesPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, reasonsForPossessionWales, verificationCount);
        verifyAndCount(inOrder, pageBuilder, asbQuestionsWales, verificationCount);
        verifyAndCount(inOrder, pageBuilder, secureOrFlexibleGroundsForPossession, verificationCount);
        verifyAndCount(inOrder, pageBuilder, RentArrearsOrBreachOfTenancyGround.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, secureOrFlexibleGroundsForPossessionReasons, verificationCount);
        verifyAndCount(inOrder, pageBuilder, introductoryDemotedOrOtherGroundsForPossession, verificationCount);
        verifyAndCount(inOrder, pageBuilder, introductoryDemotedOtherGroundsReasons, verificationCount);
        verifyAndCount(inOrder, pageBuilder, groundsForPossession, verificationCount);
        verifyAndCount(inOrder, pageBuilder, rentArrearsGroundsForPossessionPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, rentArrearsGroundForPossessionAdditionalGrounds, verificationCount);
        verifyAndCount(inOrder, pageBuilder, privateLandlordAssuredAdditionalGroundsPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, rentArrearsGroundsForPossessionReasons, verificationCount);
        verifyAndCount(inOrder, pageBuilder, noRentArrearsGroundsForPossessionOptions, verificationCount);
        verifyAndCount(inOrder, pageBuilder, privateLandlordAssuredNoArrearsGroundsPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, noRentArrearsGroundsForPossessionReason, verificationCount);
        verifyAndCount(inOrder, pageBuilder, privateLandlordAssuredGroundsReasonsPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, privateLandlordRegulatedGroundsPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, privateLandlordRegulatedOwedRentPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, privateLandlordRegulatedGroundsReasonsPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, preActionProtocol, verificationCount);
        verifyAndCount(inOrder, pageBuilder, mediationAndSettlement, verificationCount);
        verifySection(inOrder, pageBuilder, "About the notice you served");
        verifyAndCount(inOrder, pageBuilder, checkingNotice, verificationCount);
        verifyAndCount(inOrder, pageBuilder, walesCheckingNotice, verificationCount);
        verifyAndCount(inOrder, pageBuilder, noticeDetails, verificationCount);
        verifySection(inOrder, pageBuilder, "Proof of rent arrears");
        verifyAndCount(inOrder, pageBuilder, rentDetailsPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, rentArrears, verificationCount);
        verifyAndCount(inOrder, pageBuilder, MoneyJudgment.class, verificationCount);
        verifySection(inOrder, pageBuilder, "Circumstances");
        verifyAndCount(inOrder, pageBuilder, claimantCircumstancesPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, defendantCircumstancesPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, prohibitedConductWalesPage, verificationCount);
        verifyAndCount(inOrder, pageBuilder, AlternativesToPossessionOptions.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, SuspensionOfRightToBuyHousingActOptions.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, suspensionOfRightToBuyOrderReason, verificationCount);
        verifyAndCount(inOrder, pageBuilder, DemotionOfTenancyHousingActOptions.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, SuspensionToBuyDemotionOfTenancyActs.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, statementOfExpressTerms, verificationCount);
        verifyAndCount(inOrder, pageBuilder, demotionOfTenancyOrderReason, verificationCount);
        verifyAndCount(inOrder, pageBuilder, suspensionToBuyDemotionOfTenancyOrderReasons, verificationCount);
        verifyAndCount(inOrder, pageBuilder, additionalReasonsForPossession, verificationCount);
        verifyAndCount(inOrder, pageBuilder, UnderlesseeOrMortgageeEntitledToClaimRelief.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, underlesseeOrMortgageeDetailsPage, verificationCount);
        verifySection(inOrder, pageBuilder, "Upload documents");
        verifyAndCount(inOrder, pageBuilder, uploadRequiredDocumentsWales, verificationCount);
        verifyAndCount(inOrder, pageBuilder, wantToUploadDocuments, verificationCount);
        verifyAndCount(inOrder, pageBuilder, uploadAdditionalDocumentsDetails, verificationCount);
        verifyAndCount(inOrder, pageBuilder, documentsYouveUploadedChecklistPage, verificationCount);
        verifySection(inOrder, pageBuilder, "Check your answers and submit");
        verifyAndCount(inOrder, pageBuilder, ClaimSummaryPage.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, GeneralApplication.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, LanguageUsed.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, CompletingYourClaim.class, verificationCount);
        verifyAndCount(inOrder, pageBuilder, StatementOfTruth.class, verificationCount);

        int numberOfPages = pageCaptor.getAllValues().size();
        assertThat(verificationCount.get()).isEqualTo(numberOfPages);

        verifyNoMoreInteractions(pageBuilder);
    }

    private static void verifySection(InOrder inOrder, PageBuilder pageBuilder, String title) {
        inOrder.verify(pageBuilder).section(argThat(section -> title.equals(section.title())));
    }

}
