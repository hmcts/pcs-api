package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.CaseLink;
import uk.gov.hmcts.ccd.sdk.type.FlagDetail;
import uk.gov.hmcts.ccd.sdk.type.FlagVisibility;
import uk.gov.hmcts.ccd.sdk.type.Flags;
import uk.gov.hmcts.ccd.sdk.type.LinkReason;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.PartySupport;
import uk.gov.hmcts.reform.pcs.ccd.domain.UnderlesseeMortgageeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.CaseFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.CaseLinkEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.CaseLinkReasonEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.FlagRefDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.TenancyLicenceEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseHardDeleteRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.citizenclaim.CitizenClaimSubmissionRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.ClaimPartyContactDetailsRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.ClaimPartyOrganisationRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.RentSectionRoutingService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.exception.CaseNotFoundException;
import uk.gov.hmcts.reform.pcs.location.model.CourtVenue;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;
import uk.gov.hmcts.reform.pcs.notify.repository.NotificationRepository;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.PostCodeCourtService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.DefendantSupportEligibilityResolver;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry.ENGLAND;

@ExtendWith(MockitoExtension.class)
class PcsCaseServiceTest {

    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private PcsCaseRepository pcsCaseRepository;
    @Mock
    private PcsCaseHardDeleteRepository pcsCaseHardDeleteRepository;
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private ClaimPartyOrganisationRepository claimPartyOrganisationRepository;
    @Mock
    private ClaimPartyContactDetailsRepository claimPartyContactDetailsRepository;
    @Mock
    private CitizenClaimSubmissionRepository citizenClaimSubmissionRepository;
    @Mock
    private ClaimService claimService;
    @Mock
    private PartyService partyService;
    @Mock
    private DocumentService documentService;
    @Mock
    private DocumentImportService documentImportService;
    @Mock
    private TenancyLicenceService tenancyLicenceService;
    @Mock
    private AddressMapper addressMapper;
    @Mock
    private CaseLinkService caseLinkService;
    @Mock
    private CaseFlagService caseFlagService;
    @Mock
    private PostCodeCourtService postCodeCourtService;
    @Mock
    private LocationReferenceService locationReferenceService;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private DefendantSupportEligibilityResolver defendantSupportEligibilityResolver;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private PrivateLandlordTenancyAnswersCleaner privateLandlordTenancyAnswersCleaner;
    @Mock
    private RentSectionRoutingService rentSectionRoutingService;

    @Captor
    private ArgumentCaptor<PcsCaseEntity> pcsCaseEntityCaptor;

    private PcsCaseService underTest;

    @BeforeEach
    void setUp() {
        underTest = new PcsCaseService(
            pcsCaseRepository,
            pcsCaseHardDeleteRepository,
            notificationRepository,
            claimPartyOrganisationRepository,
            claimPartyContactDetailsRepository,
            citizenClaimSubmissionRepository,
            claimService,
            partyService,
            documentService,
            documentImportService,
            tenancyLicenceService,
            addressMapper,
            caseLinkService,
            caseFlagService,
            postCodeCourtService,
            locationReferenceService,
            securityContextService,
            defendantSupportEligibilityResolver,
            featureToggleService,
            privateLandlordTenancyAnswersCleaner,
            rentSectionRoutingService
        );
    }

    @Test
    void shouldCreateCaseWithAddressAndLegislativeCountry() {
        // Given
        AddressUK propertyAddress = mock(AddressUK.class);
        AddressEntity propertyAddressEntity = mock(AddressEntity.class);
        LegislativeCountry legislativeCountry = mock(LegislativeCountry.class);

        when(addressMapper.toAddressEntityAndNormalise(propertyAddress)).thenReturn(propertyAddressEntity);

        // When
        underTest.createCase(CASE_REFERENCE, propertyAddress, legislativeCountry);

        // Then
        verify(pcsCaseRepository).save(pcsCaseEntityCaptor.capture());
        PcsCaseEntity savedEntity = pcsCaseEntityCaptor.getValue();
        assertThat(savedEntity.getCaseReference()).isEqualTo(CASE_REFERENCE);
        assertThat(savedEntity.getPropertyAddress()).isEqualTo(propertyAddressEntity);
        assertThat(savedEntity.getLegislativeCountry()).isEqualTo(legislativeCountry);
    }

    @Test
    void shouldLoadCaseFromRepository() {
        // Given
        PcsCaseEntity expectedPcsCaseEntity = stubFindCase();

        // When
        PcsCaseEntity actualPcsCaseEntity = underTest.loadCase(CASE_REFERENCE);

        // Then
        verify(pcsCaseRepository).findByCaseReference(CASE_REFERENCE);
        assertThat(actualPcsCaseEntity).isSameAs(expectedPcsCaseEntity);
    }

    @Test
    void shouldThrowExceptionLoadingUnknownCaseReference() {
        // Given
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.empty());

        // When
        Throwable throwable = catchThrowable(() -> underTest.loadCase(CASE_REFERENCE));

        // Then
        assertThat(throwable)
            .isInstanceOf(CaseNotFoundException.class)
            .hasMessage("No case found with reference %s", CASE_REFERENCE);
    }

    @Test
    void shouldAllocateCaseManagementLocationFromPropertyPostcode() {
        // Given
        String postcode = "SW1A 1AA";
        int epimsId = 123456;
        AddressUK addressUK = AddressUK.builder().postCode(postcode).build();
        PCSCase pcsCase = PCSCase.builder().propertyAddress(addressUK)
            .legislativeCountry(ENGLAND).build();
        when(postCodeCourtService.getCourtManagementLocation(postcode, ENGLAND)).thenReturn(epimsId);

        // When
        underTest.allocateCaseManagementLocation(pcsCase);

        // Then
        assertThat(pcsCase.getCaseManagementLocationNumber()).isEqualTo(epimsId);
        verify(postCodeCourtService).getCourtManagementLocation(postcode, ENGLAND);
    }

    @Test
    void shouldReplaceExistingCaseManagementLocationWhenNewLocationIsAllocated() {
        // Given
        String postcode = "SW1A 1AA";
        int newEpimsId = 654321;
        AddressUK addressUK = AddressUK.builder().postCode(postcode).build();
        PCSCase pcsCase = PCSCase.builder().propertyAddress(addressUK).legislativeCountry(ENGLAND).build();
        when(postCodeCourtService.getCourtManagementLocation(postcode, ENGLAND)).thenReturn(newEpimsId);

        // When
        underTest.allocateCaseManagementLocation(pcsCase);

        // Then
        assertThat(pcsCase.getCaseManagementLocationNumber()).isEqualTo(newEpimsId);
        verify(postCodeCourtService).getCourtManagementLocation(postcode, ENGLAND);
    }

    @Test
    void shouldDelegateToClaimServiceToCreateMainClaim() {
        // Given
        PcsCaseEntity pcsCaseEntity = stubFindCase();
        ClaimEntity mainClaimEntity = stubClaimCreation();

        PCSCase caseData = PCSCase.builder()
            .regionId(123)
            .caseManagementLocationNumber(456)
            .build();

        // When
        underTest.createMainClaimOnCase(CASE_REFERENCE, caseData);

        // Then
        verify(claimService).createMainClaimEntity(caseData);
        verify(pcsCaseEntity).addClaim(mainClaimEntity);
    }

    @Test
    void shouldClearStaleAnswersOfALegalRepPrivateLandlordClaimBeforeCreatingTheClaim() {
        stubFindCase();
        stubClaimCreation();
        PCSCase caseData = PCSCase.builder().claimantTypePrivateLandlord(YesOrNo.YES).build();

        underTest.createMainClaimOnCase(CASE_REFERENCE, caseData);

        InOrder inOrder = inOrder(privateLandlordTenancyAnswersCleaner, claimService);
        inOrder.verify(privateLandlordTenancyAnswersCleaner).clearStaleAnswers(caseData, rentSectionRoutingService);
        inOrder.verify(claimService).createMainClaimEntity(caseData);
    }

    @Test
    void shouldRecordNoUnderlesseeOrMortgageeForALegalRepPrivateLandlordClaim() {
        stubFindCase();
        stubClaimCreation();
        PCSCase caseData = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .hasUnderlesseeOrMortgagee(VerticalYesNo.YES)
            .underlesseeOrMortgagee1(UnderlesseeMortgageeDetails.builder().name("Bank").build())
            .addAdditionalUnderlesseeOrMortgagee(VerticalYesNo.YES)
            .additionalUnderlesseeOrMortgagee(List.of())
            .build();

        underTest.createMainClaimOnCase(CASE_REFERENCE, caseData);

        ArgumentCaptor<PCSCase> claimData = ArgumentCaptor.forClass(PCSCase.class);
        verify(claimService).createMainClaimEntity(claimData.capture());
        assertThat(claimData.getValue().getHasUnderlesseeOrMortgagee()).isEqualTo(VerticalYesNo.NO);
        assertThat(claimData.getValue().getUnderlesseeOrMortgagee1()).isNull();
        assertThat(claimData.getValue().getAddAdditionalUnderlesseeOrMortgagee()).isNull();
        assertThat(claimData.getValue().getAdditionalUnderlesseeOrMortgagee()).isNull();
    }

    @Test
    void shouldKeepTheUnderlesseeOrMortgageeAnswersOfAClaimThatIsNotALegalRepPrivateLandlordClaim() {
        stubFindCase();
        stubClaimCreation();
        UnderlesseeMortgageeDetails bank = UnderlesseeMortgageeDetails.builder().name("Bank").build();
        PCSCase caseData = PCSCase.builder()
            .hasUnderlesseeOrMortgagee(VerticalYesNo.YES)
            .underlesseeOrMortgagee1(bank)
            .build();

        underTest.createMainClaimOnCase(CASE_REFERENCE, caseData);

        assertThat(caseData.getHasUnderlesseeOrMortgagee()).isEqualTo(VerticalYesNo.YES);
        assertThat(caseData.getUnderlesseeOrMortgagee1()).isSameAs(bank);
    }

    @Test
    void shouldNotClearAnswersOfAClaimThatIsNotALegalRepPrivateLandlordClaim() {
        stubFindCase();
        stubClaimCreation();

        underTest.createMainClaimOnCase(CASE_REFERENCE, PCSCase.builder().build());

        verifyNoInteractions(privateLandlordTenancyAnswersCleaner);
    }

    @Test
    void shouldCreatePartiesWithMainClaimOnCase() {
        // Given
        final PcsCaseEntity pcsCaseEntity = stubFindCase();
        final ClaimEntity mainClaimEntity = stubClaimCreation();

        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.createMainClaimOnCase(CASE_REFERENCE, caseData);

        // Then
        verify(partyService).createAllParties(caseData, pcsCaseEntity, mainClaimEntity);
    }

    @Test
    void shouldCreateDocumentsWithMainClaimOnCase() {
        // Given
        final PcsCaseEntity pcsCaseEntity = stubFindCase();
        final ClaimEntity mainClaimEntity = stubClaimCreation();

        PCSCase caseData = PCSCase.builder().build();

        List<DocumentEntity> documentEntities = List.of(mock(DocumentEntity.class), mock(DocumentEntity.class));
        when(documentService.createAllDocuments(caseData, pcsCaseEntity)).thenReturn(documentEntities);

        // When
        underTest.createMainClaimOnCase(CASE_REFERENCE, caseData);

        // Then
        verify(pcsCaseEntity).addDocuments(documentEntities);
        verify(mainClaimEntity).addClaimDocuments(documentEntities);
        verify(pcsCaseRepository).save(pcsCaseEntity);
    }

    @Test
    void shouldCreateTenancyLicenceWithMainClaimOnCase() {
        // Given
        final PcsCaseEntity pcsCaseEntity = stubFindCase();
        stubClaimCreation();

        PCSCase caseData = PCSCase.builder().build();

        TenancyLicenceEntity tenancyLicenceEntity = mock(TenancyLicenceEntity.class);
        when(tenancyLicenceService.createTenancyLicenceEntity(caseData))
            .thenReturn(tenancyLicenceEntity);


        // When
        underTest.createMainClaimOnCase(CASE_REFERENCE, caseData);

        // Then
        verify(pcsCaseEntity).setTenancyLicence(tenancyLicenceEntity);
    }

    @Test
    void shouldSetSocialLandlordRentArrearsCaseTypeWhenClaimHasRentArrearsGround() {
        // Given
        final PcsCaseEntity pcsCaseEntity = stubFindCase();
        ClaimEntity mainClaimEntity = stubClaimCreation();
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(mainClaimEntity.getClaimantType()).thenReturn(ClaimantType.PROVIDER_OF_SOCIAL_HOUSING);
        when(mainClaimEntity.getClaimGrounds()).thenReturn(Set.of(claimGround(false), claimGround(true)));

        // When
        underTest.createMainClaimOnCase(CASE_REFERENCE, PCSCase.builder().build());

        // Then
        verify(pcsCaseEntity).setCaseTypeKey("AAA3-RA-SL");
        verify(pcsCaseEntity).setCaseSubtypeKey("AAA3-RA-SL");
    }

    @Test
    void shouldSetSocialLandlordNonRentArrearsCaseTypeWhenClaimHasNoRentArrearsGround() {
        // Given
        final PcsCaseEntity pcsCaseEntity = stubFindCase();
        ClaimEntity mainClaimEntity = stubClaimCreation();
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(mainClaimEntity.getClaimantType()).thenReturn(ClaimantType.PROVIDER_OF_SOCIAL_HOUSING);
        when(mainClaimEntity.getClaimGrounds()).thenReturn(Set.of(claimGround(false), claimGround(null)));

        // When
        underTest.createMainClaimOnCase(CASE_REFERENCE, PCSCase.builder().build());

        // Then
        verify(pcsCaseEntity).setCaseTypeKey("AAA3-RNA-SL");
        verify(pcsCaseEntity).setCaseSubtypeKey("AAA3-RNA-SL");
    }

    @Test
    void shouldSetSocialLandlordRentArrearsCaseTypeWhenCommunityLandlordClaimHasRentArrearsGround() {
        // Given
        final PcsCaseEntity pcsCaseEntity = stubFindCase();
        ClaimEntity mainClaimEntity = stubClaimCreation();
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(mainClaimEntity.getClaimantType()).thenReturn(ClaimantType.COMMUNITY_LANDLORD);
        when(mainClaimEntity.getClaimGrounds()).thenReturn(Set.of(claimGround(false), claimGround(true)));

        // When
        underTest.createMainClaimOnCase(CASE_REFERENCE, PCSCase.builder().build());

        // Then
        verify(pcsCaseEntity).setCaseTypeKey("AAA3-RA-SL");
        verify(pcsCaseEntity).setCaseSubtypeKey("AAA3-RA-SL");
    }

    @Test
    void shouldSetSocialLandlordNonRentArrearsCaseTypeWhenCommunityLandlordClaimHasNoRentArrearsGround() {
        // Given
        final PcsCaseEntity pcsCaseEntity = stubFindCase();
        ClaimEntity mainClaimEntity = stubClaimCreation();
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(mainClaimEntity.getClaimantType()).thenReturn(ClaimantType.COMMUNITY_LANDLORD);
        when(mainClaimEntity.getClaimGrounds()).thenReturn(Set.of(claimGround(false)));

        // When
        underTest.createMainClaimOnCase(CASE_REFERENCE, PCSCase.builder().build());

        // Then
        verify(pcsCaseEntity).setCaseTypeKey("AAA3-RNA-SL");
        verify(pcsCaseEntity).setCaseSubtypeKey("AAA3-RNA-SL");
    }

    @Test
    void shouldSetPrivateLandlordRentArrearsCaseTypeWhenToldTheClaimIsForRentArrears() {
        // Given
        final PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);

        // When
        underTest.applyCaseTypeKeys(pcsCaseEntity, ClaimantType.PRIVATE_LANDLORD, true);

        // Then
        verify(pcsCaseEntity).setCaseTypeKey("AAA3-RA-PL");
        verify(pcsCaseEntity).setCaseSubtypeKey("AAA3-RA-PL");
    }

    @Test
    void shouldSetSocialLandlordNonRentArrearsCaseTypeWhenToldTheClaimIsNotForRentArrears() {
        // Given
        final PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);

        // When
        underTest.applyCaseTypeKeys(pcsCaseEntity, ClaimantType.PROVIDER_OF_SOCIAL_HOUSING, false);

        // Then
        verify(pcsCaseEntity).setCaseTypeKey("AAA3-RNA-SL");
    }

    @Test
    void shouldStillReadRentArrearsFromTheClaimGroundsOnlyForAnOnlineClaim() {
        // Given
        final PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);
        ClaimEntity claim = mock(ClaimEntity.class);
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(claim.getClaimantType()).thenReturn(ClaimantType.PRIVATE_LANDLORD);
        when(claim.getClaimGrounds()).thenReturn(Set.of());

        // When
        underTest.applyCaseTypeKeys(pcsCaseEntity, claim);

        // Then
        verify(pcsCaseEntity).setCaseTypeKey("AAA3-RNA-PL");
    }

    @Test
    void shouldNotSetCaseTypeKeysWhenHmcIntegrationIsOff() {
        // Given
        PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);

        // When
        underTest.applyCaseTypeKeys(pcsCaseEntity, mock(ClaimEntity.class));

        // Then
        verify(pcsCaseEntity, never()).setCaseTypeKey(any());
    }

    @Test
    void shouldSetSocialLandlordNonRentArrearsCaseTypeWhenClaimHasNoGrounds() {
        // Given
        final PcsCaseEntity pcsCaseEntity = stubFindCase();
        ClaimEntity mainClaimEntity = stubClaimCreation();
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(mainClaimEntity.getClaimantType()).thenReturn(ClaimantType.PROVIDER_OF_SOCIAL_HOUSING);
        when(mainClaimEntity.getClaimGrounds()).thenReturn(null);

        // When
        underTest.createMainClaimOnCase(CASE_REFERENCE, PCSCase.builder().build());

        // Then
        verify(pcsCaseEntity).setCaseTypeKey("AAA3-RNA-SL");
        verify(pcsCaseEntity).setCaseSubtypeKey("AAA3-RNA-SL");
    }

    @Test
    void shouldSetPrivateLandlordRentArrearsCaseTypeWhenClaimHasRentArrearsGround() {
        // Given
        final PcsCaseEntity pcsCaseEntity = stubFindCase();
        ClaimEntity mainClaimEntity = stubClaimCreation();
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(mainClaimEntity.getClaimantType()).thenReturn(ClaimantType.PRIVATE_LANDLORD);
        when(mainClaimEntity.getClaimGrounds()).thenReturn(Set.of(claimGround(false), claimGround(true)));

        // When
        underTest.createMainClaimOnCase(CASE_REFERENCE, PCSCase.builder().build());

        // Then
        verify(pcsCaseEntity).setCaseTypeKey("AAA3-RA-PL");
        verify(pcsCaseEntity).setCaseSubtypeKey("AAA3-RA-PL");
    }

    @Test
    void shouldSetPrivateLandlordNonRentArrearsCaseTypeWhenClaimHasNoRentArrearsGround() {
        // Given
        final PcsCaseEntity pcsCaseEntity = stubFindCase();
        ClaimEntity mainClaimEntity = stubClaimCreation();
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(mainClaimEntity.getClaimantType()).thenReturn(ClaimantType.PRIVATE_LANDLORD);
        when(mainClaimEntity.getClaimGrounds()).thenReturn(Set.of(claimGround(false), claimGround(null)));

        // When
        underTest.createMainClaimOnCase(CASE_REFERENCE, PCSCase.builder().build());

        // Then
        verify(pcsCaseEntity).setCaseTypeKey("AAA3-RNA-PL");
        verify(pcsCaseEntity).setCaseSubtypeKey("AAA3-RNA-PL");
    }

    @Test
    void shouldSetNullCaseTypeWhenClaimantIsNotALandlord() {
        // Given
        final PcsCaseEntity pcsCaseEntity = stubFindCase();
        ClaimEntity mainClaimEntity = stubClaimCreation();
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(true);
        when(mainClaimEntity.getClaimantType()).thenReturn(ClaimantType.MORTGAGE_LENDER);

        // When
        underTest.createMainClaimOnCase(CASE_REFERENCE, PCSCase.builder().build());

        // Then
        verify(pcsCaseEntity).setCaseTypeKey(null);
        verify(pcsCaseEntity).setCaseSubtypeKey(null);
        verify(mainClaimEntity, never()).getClaimGrounds();
    }

    @Test
    void shouldNotSetCaseTypeWhenHmcIntegrationDisabled() {
        // Given
        PcsCaseEntity pcsCaseEntity = stubFindCase();
        final ClaimEntity mainClaimEntity = stubClaimCreation();
        when(featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)).thenReturn(false);

        // When
        underTest.createMainClaimOnCase(CASE_REFERENCE, PCSCase.builder().build());

        // Then
        verify(pcsCaseEntity, never()).setCaseTypeKey(any());
        verify(pcsCaseEntity, never()).setCaseSubtypeKey(any());
        verify(mainClaimEntity, never()).getClaimantType();
    }

    @Test
    void shouldPatchCaseData() {
        // Given
        PcsCaseEntity pcsCaseEntity =  mock(PcsCaseEntity.class);
        PCSCase caseData = PCSCase.builder().caseLinks(List.of()).build();
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(java.util.Optional.of(pcsCaseEntity));

        // When
        underTest.patchCaseLinks(CASE_REFERENCE, caseData);

        // Then
        verify(caseLinkService, times(1)).mergeCaseLinks(caseData.getCaseLinks(), pcsCaseEntity);
    }

    @Test
    void shouldNotPatchCaseLinksWhenCaseLinksNull() {
        // Given
        PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);
        PCSCase caseData = PCSCase.builder().build();
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(java.util.Optional.of(pcsCaseEntity));

        // When
        underTest.patchCaseLinks(CASE_REFERENCE, caseData);

        // Then
        verify(caseLinkService, never()).mergeCaseLinks(any(), any());
    }

    @Test
    void shouldPatchCaseDataWithCaseLinks() {
        // Given
        CaseLinkReasonEntity caseLinkReasonEntity = createCaseLinkReasonEntity();
        CaseLinkEntity caseLinkEntity = createCaseLinkEntity(List.of(caseLinkReasonEntity));
        List<ListValue<LinkReason>> linkReasons = List.of(createLinkReasonValue(caseLinkReasonEntity));

        CaseLink caseLink = createCaseLink(String.valueOf(caseLinkEntity.getLinkedCaseReference()),
                                           caseLinkEntity.getCcdListId(), linkReasons);

        List<ListValue<CaseLink>> caseLinks = List.of(createCaseLinkValue(caseLink));

        PcsCaseEntity pcsCaseEntity =  PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .build();

        PCSCase caseData = PCSCase.builder()
            .caseLinks(caseLinks)
            .build();

        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCaseEntity));

        // When
        underTest.patchCaseLinks(CASE_REFERENCE, caseData);

        // Then
        verify(caseLinkService).mergeCaseLinks(caseLinks, pcsCaseEntity);
        verify(caseLinkService, times(1)).mergeCaseLinks(caseLinks, pcsCaseEntity);
    }


    @Test
    void shouldThrowExceptionWhenCaseDataIsNull() {
        // Given // When
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                                                          () -> underTest.patchCaseFlags(CASE_REFERENCE, null));

        // Then
        assertThat(exception.getMessage()).isEqualTo("PCSCase cannot be null");
    }

    @Test
    void shouldPatchCaseDataWithCaseFlags() {
        // Given
        PcsCaseEntity pcsCaseEntity =  PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .build();

        List<ListValue<FlagDetail>> details = List.of(createFlagDetails());

        Flags flags = Flags.builder()
            .visibility(FlagVisibility.INTERNAL)
            .details(details)
            .build();

        PCSCase caseData = PCSCase.builder()
            .caseFlags(flags)
            .build();

        List<ListValue<Party>> parties = createParties();
        caseData.setParties(parties);

        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCaseEntity));
        when(caseFlagService.mergeCaseFlags(flags, pcsCaseEntity)).thenReturn(createCaseFlagEntity());

        // When
        underTest.patchCaseFlags(CASE_REFERENCE, caseData);

        // Then
        verify(caseFlagService).mergeCaseFlags(flags, pcsCaseEntity);
        verify(caseFlagService, times(1)).mergeCaseFlags(flags, pcsCaseEntity);
    }

    private List<CaseFlagEntity> createCaseFlagEntity() {


        FlagRefDataEntity flagRefDataEntity = new FlagRefDataEntity();
        CaseFlagEntity caseFlagEntity = new CaseFlagEntity();
        caseFlagEntity.setFlagRefData(flagRefDataEntity);
        caseFlagEntity.setDefaultStatus("Active");
        caseFlagEntity.getFlagRefData().setFlagCode("CF0008");
        caseFlagEntity.setFlagComment("Police arrest inactive");
        caseFlagEntity.setDateTimeModified(LocalDateTime.now());

        List<CaseFlagEntity> caseFlagEntities = new ArrayList<>();
        caseFlagEntities.add(caseFlagEntity);

        return caseFlagEntities;
    }

    private List<ListValue<Party>> createParties() {
        List<ListValue<Party>> parties = new ArrayList<>();
        parties.add(ListValue.<Party>builder().value(Party.builder().build()).build());

        return parties;
    }

    private ListValue<FlagDetail> createFlagDetails() {

        return ListValue.<FlagDetail>builder()
            .id(UUID.randomUUID().toString())
            .value(FlagDetail.builder()
                .flagCode("CF0007")
                .name("Urgent case")
                .flagComment("Needs to be handled ASAP")
                .build())
            .build();
    }

    @Test
    void shouldPatchCaseFlagsWithCaseData() {
        // Given
        PcsCaseEntity pcsCaseEntity = stubFindCase();

        List<ListValue<FlagDetail>> flagDetails = List.of(createFlagDetail());
        Flags flags = createFlags(flagDetails);

        PCSCase caseData = PCSCase.builder()
            .caseFlags(flags)
            .build();

        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCaseEntity));

        List<ListValue<Party>> parties = createParties();

        caseData.setParties(parties);

        // When
        underTest.patchCaseFlags(CASE_REFERENCE, caseData);

        // Then
        assertThat(pcsCaseEntity.getCaseFlags()).isEmpty();
        verify(caseFlagService).mergeCaseFlags(flags, pcsCaseEntity);
    }

    @Test
    void shouldGracefullyThrowErrorWhenNoCaseFlags() {
        // Given
        PcsCaseEntity pcsCaseEntity = stubFindCase();
        Flags flags = Flags.builder().build();

        PCSCase caseData = PCSCase.builder()
                .caseFlags(flags)
                .build();
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCaseEntity));

        // When
        underTest.patchCaseFlags(CASE_REFERENCE, caseData);

        // Then
        assertThat(pcsCaseEntity.getCaseFlags()).isEmpty();
    }

    @Test
    void shouldSetClaimIssuedDate() {
        // Given
        PcsCaseEntity pcsCaseEntity = stubFindCase();
        ClaimEntity claimEntity = ClaimEntity.builder().build();
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(claimEntity));

        // When
        underTest.setCaseIssuedDate(CASE_REFERENCE);

        // Then
        verify(pcsCaseRepository).findByCaseReference(CASE_REFERENCE);
        verify(claimService).setClaimIssuedDate(claimEntity);
    }

    @Test
    void shouldAllocateCaseManagementLocation() {
        // Given
        Integer caseManagementLocation = 123;
        String postCode = "MK10 8RD";
        PCSCase caseData = PCSCase.builder()
            .propertyAddress(AddressUK.builder().postCode(postCode).build())
            .legislativeCountry(ENGLAND)
            .build();
        when(postCodeCourtService.getCourtManagementLocation(postCode, ENGLAND)).thenReturn(caseManagementLocation);

        // When
        underTest.allocateCaseManagementLocation(caseData);

        // Then
        verify(postCodeCourtService).getCourtManagementLocation(postCode, ENGLAND);
        assertThat(caseData.getCaseManagementLocationNumber()).isEqualTo(caseManagementLocation);
    }

    @Test
    void shouldAllocateCaseManagementLocationOnPersistedCase() {
        int epimsId = 123456;
        AddressEntity addressEntity = AddressEntity.builder().postcode("SW1A 1AA").build();
        ClaimEntity claimEntity = ClaimEntity.builder().build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .propertyAddress(addressEntity)
            .legislativeCountry(ENGLAND)
            .claims(List.of(claimEntity))
            .build();
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCaseEntity));
        when(postCodeCourtService.getCourtManagementLocation("SW1A 1AA", ENGLAND)).thenReturn(epimsId);

        underTest.allocateCaseManagementLocation(CASE_REFERENCE);

        assertThat(pcsCaseEntity.getCaseManagementLocation()).isEqualTo(epimsId);
        assertThat(claimEntity.getLastModified()).isNull();
        assertThat(pcsCaseEntity.getLastModifiedDatetime()).isNull();
    }

    @Test
    void shouldAllocateRegionId() {
        // Given
        Integer caseManagementLocation = 123;
        String postCode = "MK10 8RD";
        when(postCodeCourtService.getCourtManagementLocation(postCode, ENGLAND)).thenReturn(caseManagementLocation);
        CourtVenue courtVenue = newCourtVenue();
        when(locationReferenceService.getCourtVenues(any())).thenReturn(List.of(courtVenue));
        PCSCase caseData = PCSCase.builder()
            .propertyAddress(AddressUK.builder().postCode(postCode).build())
            .legislativeCountry(ENGLAND).build();

        // When
        underTest.allocateRegionId(caseData);

        // Then
        verify(postCodeCourtService).getCourtManagementLocation(postCode, ENGLAND);
        assertThat(caseData.getRegionId()).isEqualTo(Integer.valueOf(courtVenue.regionId()));
        assertThat(caseData.getCaseManagementLocationNumber()).isEqualTo(caseManagementLocation);
    }

    @Test
    void shouldNotAllocateRegionId_WhenAnEmptyListIsReturned() {
        // Given
        Integer caseManagementLocation = 123;
        String postCode = "MK10 8RD";
        when(postCodeCourtService.getCourtManagementLocation(postCode, ENGLAND)).thenReturn(caseManagementLocation);
        when(locationReferenceService.getCourtVenues(any())).thenReturn(List.of());
        PCSCase caseData = PCSCase.builder()
            .propertyAddress(AddressUK.builder().postCode(postCode).build())
            .legislativeCountry(ENGLAND).build();

        // When
        underTest.allocateRegionId(caseData);

        // Then
        verify(postCodeCourtService).getCourtManagementLocation(postCode, ENGLAND);
        assertThat(caseData.getRegionId()).isNull();
        assertThat(caseData.getCaseManagementLocationNumber()).isEqualTo(caseManagementLocation);
    }

    @Test
    void shouldNotAllocateRegionIdWhenCaseManagementLocationIsNull() {
        // Given
        String postCode = "MK10 8RD";
        PCSCase caseData = PCSCase.builder()
            .propertyAddress(AddressUK.builder().postCode(postCode).build())
            .legislativeCountry(ENGLAND)
            .build();
        when(postCodeCourtService.getCourtManagementLocation(postCode, ENGLAND)).thenReturn(null);

        // When
        underTest.allocateRegionId(caseData);

        // Then
        verify(postCodeCourtService).getCourtManagementLocation(postCode, ENGLAND);
        verify(locationReferenceService, never()).getCourtVenues(anyList());
        assertThat(caseData.getRegionId()).isNull();
    }

    @Test
    void shouldDeleteCaseIfFound() {
        // Given
        UUID caseId = UUID.randomUUID();
        PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);
        when(pcsCaseEntity.getId()).thenReturn(caseId);
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCaseEntity));

        // When
        underTest.deleteCase(CASE_REFERENCE);

        // Then
        InOrder inOrder = inOrder(notificationRepository, claimPartyOrganisationRepository,
                                  claimPartyContactDetailsRepository, citizenClaimSubmissionRepository,
                                  pcsCaseHardDeleteRepository, pcsCaseRepository);
        inOrder.verify(notificationRepository).deleteByPcsCase_Id(caseId);
        inOrder.verify(claimPartyOrganisationRepository).deleteByParty_PcsCase_Id(caseId);
        inOrder.verify(claimPartyContactDetailsRepository).deleteByPcsCase_Id(caseId);
        inOrder.verify(citizenClaimSubmissionRepository).deleteByClaim_PcsCase_Id(caseId);
        inOrder.verify(pcsCaseHardDeleteRepository).deleteBlockingDependencies(caseId);
        inOrder.verify(pcsCaseRepository).delete(pcsCaseEntity);
    }

    @Test
    void shouldHandleDeleteCaseIfCaseNotFound() {
        // Given
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.empty());

        // When
        Throwable throwable = catchThrowable(() -> underTest.deleteCase(CASE_REFERENCE));

        // Then
        assertThat(throwable)
            .isInstanceOf(CaseNotFoundException.class)
            .hasMessage("No case found with reference %s", CASE_REFERENCE);
    }

    @Test
    void shouldReturnDocumentsIfFound() {
        // Given
        List<DocumentEntity> documents = List.of(DocumentEntity.builder().url("url1").build(),
                DocumentEntity.builder().url("url2").build());
        List<String> expectedDocs = List.of("url1","url2");
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().documents(documents).build();

        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE))
                .thenReturn(Optional.ofNullable(pcsCaseEntity));

        // When
        List<String> docs = underTest.getDocumentUrls(CASE_REFERENCE);

        // Then
        assertThat(docs).isEqualTo(expectedDocs);
    }

    @Test
    void shouldReturnEmptyListIfNoDocumentsFound() {
        // Given
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().documents(List.of()).build();

        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE))
                .thenReturn(Optional.ofNullable(pcsCaseEntity));

        // When
        List<String> docs = underTest.getDocumentUrls(CASE_REFERENCE);

        // Then
        assertThat(docs).isEmpty();
    }

    @Test
    void shouldHandleExceptionIfCaseNotFoundWhileFindingDocuments() {
        // Given
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.empty());

        // When
        Throwable throwable = catchThrowable(() -> underTest.getDocumentUrls(CASE_REFERENCE));

        // Then
        assertThat(throwable)
                .isInstanceOf(CaseNotFoundException.class)
                .hasMessage("No case found with reference %s", CASE_REFERENCE);
    }

    @Test
    void shouldDeleteDocuments() {
        // Given
        List<String> documents = List.of("url1", "url2");

        // When
        underTest.deleteDocumentsFromCdam(documents, CASE_REFERENCE);

        // Then
        verify(documentImportService).deleteDocument("url1");
        verify(documentImportService).deleteDocument("url2");
    }

    private Flags createFlags(List<ListValue<FlagDetail>> flagDetails) {

        return Flags.builder()
            .details(flagDetails)
            .visibility(FlagVisibility.INTERNAL)
            .build();
    }

    private ListValue<FlagDetail> createFlagDetail() {

        return ListValue.<FlagDetail>builder()
            .id(UUID.randomUUID().toString())
            .value(FlagDetail.builder()
                .flagCode("CF002")
                .flagComment("Complex case")
                .name("Complex Case")
                .build())
            .build();
    }

    @Test
    void shouldNotMergeSupportFlagsOnTheInternalCaseFlagsPath() {
        // Given
        stubFindCase();
        PCSCase pcsCase = PCSCase.builder()
            .partySupport(List.of(ListValue.<PartySupport>builder()
                .id(UUID.randomUUID().toString())
                .value(PartySupport.builder().build())
                .build()))
            .build();

        // When
        underTest.patchCaseFlags(CASE_REFERENCE, pcsCase);

        // Then
        verify(caseFlagService, never()).mergePartySupportFlags(anyList(), any(), any(), any());
    }

    @Test
    void shouldMergeSupportFlagsForEligibleDefendantPartiesOnly() {
        // Given
        PcsCaseEntity pcsCaseEntity = stubFindCase();
        String authenticatedUserId = UUID.randomUUID().toString();
        UUID eligibleDefendantPartyId = UUID.randomUUID();
        when(securityContextService.getCurrentUserId()).thenReturn(authenticatedUserId);
        when(defendantSupportEligibilityResolver.resolveEligibleDefendantPartyIds(
            pcsCaseEntity, authenticatedUserId)).thenReturn(Set.of(eligibleDefendantPartyId));

        List<ListValue<PartySupport>> partySupport = List.of(ListValue.<PartySupport>builder()
            .id(eligibleDefendantPartyId.toString())
            .value(PartySupport.builder().build())
            .build());
        PCSCase pcsCase = PCSCase.builder().partySupport(partySupport).build();

        // When
        underTest.patchSupportFlags(CASE_REFERENCE, pcsCase);

        // Then
        verify(caseFlagService).mergePartySupportFlags(
            partySupport, pcsCaseEntity.getParties(), authenticatedUserId,
            Set.of(eligibleDefendantPartyId));
    }

    @Test
    void shouldNotMergeSupportFlagsWhenPartySupportIsAbsent() {
        // Given
        stubFindCase();
        PCSCase pcsCase = PCSCase.builder().build();

        // When
        underTest.patchSupportFlags(CASE_REFERENCE, pcsCase);

        // Then
        verify(caseFlagService, never()).mergePartySupportFlags(anyList(), any(), any(), any());
    }

    @Test
    void shouldRetainOnlyEligibleDefendantSupportEntries() {
        // Given
        PcsCaseEntity pcsCaseEntity = stubFindCase();
        String authenticatedUserId = UUID.randomUUID().toString();
        UUID eligibleDefendantPartyId = UUID.randomUUID();
        when(securityContextService.getCurrentUserId()).thenReturn(authenticatedUserId);
        when(defendantSupportEligibilityResolver.resolveEligibleDefendantPartyIds(
            pcsCaseEntity, authenticatedUserId)).thenReturn(Set.of(eligibleDefendantPartyId));

        PCSCase pcsCase = PCSCase.builder()
            .partySupport(List.of(
                ListValue.<PartySupport>builder()
                    .id(eligibleDefendantPartyId.toString())
                    .value(PartySupport.builder().build()).build(),
                ListValue.<PartySupport>builder()
                    .id(UUID.randomUUID().toString())
                    .value(PartySupport.builder().build()).build(),
                ListValue.<PartySupport>builder()
                    .id(null).value(PartySupport.builder().build()).build(),
                ListValue.<PartySupport>builder()
                    .id("not-a-uuid").value(PartySupport.builder().build()).build()))
            .build();

        // When
        underTest.retainEligibleDefendantSupport(CASE_REFERENCE, pcsCase);

        // Then
        assertThat(pcsCase.getPartySupport())
            .extracting(ListValue::getId)
            .containsExactly(eligibleDefendantPartyId.toString());
    }

    @Test
    void shouldLeaveAbsentPartySupportUntouchedWhenRetainingEligibleDefendantSupport() {
        // Given
        PCSCase pcsCase = PCSCase.builder().build();

        // When
        underTest.retainEligibleDefendantSupport(CASE_REFERENCE, pcsCase);

        // Then
        assertThat(pcsCase.getPartySupport()).isNull();
    }

    @Test
    void shouldThrowExceptionPatchingSupportFlagsWithNullCaseData() {
        // When
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                                                         () -> underTest.patchSupportFlags(
                                                             CASE_REFERENCE, null));

        // Then
        assertThat(exception.getMessage()).isEqualTo("PCSCase cannot be null");
    }

    @Test
    void shouldTouchNothingButThePartiesWhenPatchingSupportFlags() {
        // Given
        PcsCaseEntity pcsCaseEntity = stubFindCase();
        when(securityContextService.getCurrentUserId()).thenReturn(UUID.randomUUID().toString());

        // When
        underTest.patchSupportFlags(CASE_REFERENCE, PCSCase.builder()
            .partySupport(List.of(ListValue.<PartySupport>builder()
                .id(UUID.randomUUID().toString())
                .value(PartySupport.builder().build())
                .build()))
            .build());

        // Then
        verify(pcsCaseEntity).getParties();
        verifyNoMoreInteractions(pcsCaseEntity);
        verify(pcsCaseRepository, never()).save(any());
    }

    @Test
    void shouldTouchNothingButThePartiesWhenPatchingReviewedSupportFlags() {
        // Given
        PcsCaseEntity pcsCaseEntity = stubFindCase();

        // When
        underTest.patchReviewedSupportFlags(CASE_REFERENCE, new ArrayList<>());

        // Then
        verify(pcsCaseEntity).getParties();
        verifyNoMoreInteractions(pcsCaseEntity);
        verify(pcsCaseRepository, never()).save(any());
    }

    @Test
    void shouldPatchReviewedSupportFlags() {
        // Given
        stubFindCase();

        // When
        underTest.patchReviewedSupportFlags(CASE_REFERENCE, new ArrayList<>());

        // Then
        verify(caseFlagService).applyReviewedSupportFlags(any(), any());
    }

    @Test
    void shouldHandleNoFlagsWhenCallingPatchReviewedSupportFlags() {
        // Given
        stubFindCase();

        // When
        underTest.patchReviewedSupportFlags(CASE_REFERENCE, null);

        // Then
        verify(caseFlagService, never()).applyReviewedSupportFlags(any(), any());
    }

    @Test
    void shouldReturnFirstClaimFromPcsCaseEntity() {
        // Given
        PcsCaseEntity pcsCaseEntity = stubFindCase();
        ClaimEntity firstClaim = new ClaimEntity();
        ClaimEntity secondClaim = new ClaimEntity();
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(firstClaim, secondClaim));

        // When
        ClaimEntity result = underTest.retrieveClaimEntity(CASE_REFERENCE);

        // Then
        assertThat(result).isSameAs(firstClaim);
    }

    private PcsCaseEntity stubFindCase() {
        PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCaseEntity));
        return pcsCaseEntity;
    }

    private ClaimEntity stubClaimCreation() {
        ClaimEntity claimEntity = mock(ClaimEntity.class);
        when(claimService.createMainClaimEntity(any(PCSCase.class))).thenReturn(claimEntity);
        return claimEntity;
    }

    private static ClaimGroundEntity claimGround(Boolean isRentArrears) {
        return ClaimGroundEntity.builder()
            .isRentArrears(isRentArrears)
            .build();
    }


    private ListValue<LinkReason> createLinkReasonValue(CaseLinkReasonEntity caseLinkReasonEntity) {
        return ListValue.<LinkReason>builder()
            .id(caseLinkReasonEntity.getId().toString())
            .value(createLinkReason(caseLinkReasonEntity.getReasonCode()))
            .build();
    }

    private ListValue<CaseLink> createCaseLinkValue(CaseLink caseLink) {
        return ListValue.<CaseLink>builder()
            .id(UUID.randomUUID().toString())
            .value(caseLink)
            .build();
    }

    private CaseLinkReasonEntity createCaseLinkReasonEntity() {

        CaseLinkEntity caseLinkEntity = mock(CaseLinkEntity.class);

        return CaseLinkReasonEntity.builder()
            .id(UUID.randomUUID())
            .reasonCode("CLR003")
            .caseLink(caseLinkEntity)
            .build();
    }

    private CaseLinkEntity createCaseLinkEntity(List<CaseLinkReasonEntity> linkReasonEntities) {

        return CaseLinkEntity.builder()
            .id(1)
            .linkedCaseReference(CASE_REFERENCE)
            .ccdListId("PCS")
            .reasons(linkReasonEntities)
            .build();
    }

    private CaseLink createCaseLink(String ref, String caseType, List<ListValue<LinkReason>> reasons) {

        return CaseLink.builder()
            .caseReference(ref)
            .caseType(caseType)
            .reasonForLink(reasons)
            .build();
    }

    private LinkReason createLinkReason(String reason) {

        return LinkReason.builder()
            .reason(reason)
            .build();
    }

    CourtVenue newCourtVenue() {
        String siteName = "ABERDEEN TRIBUNAL HEARING CENTRE 1";
        return new CourtVenue(
            "1",
            "123",
            siteName,
            "1",
            "London",
            "Central London County Court",
            "7",
            null,
            null,
            "YES",
            "Brentford County Court, Alexandra Road",
            "TW8 0JJ",
            "020 1234 5678",
            null,
            "",
            "DX 12345 Brentford",
            "",
            "",
            "Open",
            null,
            siteName,
            siteName,
            "N",
            "Y",
            "",
            "N",
            "N",
            "COURT",
            "",
            "",
            "",
            "",
            "",
            "",
            "",
            "",
            "",
            ""
        );
    }

}
