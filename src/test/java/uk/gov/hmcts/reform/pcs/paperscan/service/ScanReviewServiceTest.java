package uk.gov.hmcts.reform.pcs.paperscan.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimDocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.TenancyLicenceEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.RentArrearsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.RentArrearsService;
import uk.gov.hmcts.reform.pcs.ccd.service.TenancyLicenceService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScanReviewServiceTest {

    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private PcsCaseRepository pcsCaseRepository;
    @Mock
    private ClaimRepository claimRepository;
    @Mock
    private PartyRepository partyRepository;
    @Mock
    private DocumentRepository documentRepository;
    @Mock
    private PartyService partyService;
    @Mock
    private TenancyLicenceService tenancyLicenceService;
    @Mock
    private RentArrearsService rentArrearsService;
    @Mock
    private AddressMapper addressMapper;
    @Spy
    private MoneyFormatter moneyFormatter = new MoneyFormatter();
    @Mock
    private PaperScanService paperScanService;

    private PcsCaseEntity pcsCaseEntity;
    private PartyEntity claimantStub;
    private ScanReviewService underTest;

    @BeforeEach
    void setUp() {
        claimantStub = new PartyEntity();
        claimantStub.setClaimCreator(true);
        pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setCaseReference(CASE_REFERENCE);
        pcsCaseEntity.addParty(claimantStub);

        lenient().when(pcsCaseService.createCaseFromPaperScan(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        lenient().when(partyService.findClaimantStub(pcsCaseEntity)).thenReturn(Optional.of(claimantStub));
        lenient().when(partyRepository.save(any(PartyEntity.class))).thenAnswer(call -> call.getArgument(0));

        underTest = new ScanReviewService(pcsCaseService, pcsCaseRepository, claimRepository, partyRepository,
                                          documentRepository, partyService, tenancyLicenceService,
                                          rentArrearsService, addressMapper, moneyFormatter, paperScanService);
    }

    @Test
    void shouldSaveThePropertyAddressCountryAndCourtOnTheCase() {
        // Given
        PCSCase reviewed = reviewedClaim();
        AddressEntity addressEntity = new AddressEntity();
        when(addressMapper.toAddressEntityAndNormalise(reviewed.getPropertyAddress())).thenReturn(addressEntity);
        doAnswer(call -> {
            PCSCase data = call.getArgument(0);
            data.setCaseManagementLocationNumber(20262);
            data.setRegionId(4);
            return null;
        }).when(pcsCaseService).allocateRegionId(reviewed);

        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewed);

        // Then
        assertThat(pcsCaseEntity.getPropertyAddress()).isSameAs(addressEntity);
        assertThat(pcsCaseEntity.getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
        assertThat(pcsCaseEntity.getCaseManagementLocation()).isEqualTo(20262);
        assertThat(pcsCaseEntity.getBaseLocation()).isEqualTo(20262);
        assertThat(pcsCaseEntity.getRegionId()).isEqualTo(4);
    }

    @Test
    void shouldClearTheRegionAndCourtWhenTheCorrectedPostcodeHasNoCourt() {
        // Given
        PCSCase reviewed = reviewedClaim();
        reviewed.setRegionId(4);
        reviewed.setCaseManagementLocationNumber(20262);
        pcsCaseEntity.setRegionId(4);
        pcsCaseEntity.setBaseLocation(20262);
        pcsCaseEntity.setCaseManagementLocation(20262);

        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewed);

        // Then
        assertThat(pcsCaseEntity.getRegionId()).isNull();
        assertThat(pcsCaseEntity.getBaseLocation()).isNull();
        assertThat(pcsCaseEntity.getCaseManagementLocation()).isNull();
    }

    @Test
    void shouldCreateAClaimWithTheClaimantTypeAndTheClaimantAndDefendantsFromTheSharedPartyService() {
        // Given
        PCSCase reviewed = reviewedClaim();
        PartyEntity defendantOne = new PartyEntity();
        PartyEntity defendantTwo = new PartyEntity();
        when(partyService.createDefendants(reviewed)).thenReturn(List.of(defendantOne, defendantTwo));

        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewed);

        // Then
        ClaimEntity claim = pcsCaseEntity.getMainClaim();
        assertThat(claim.getClaimantType()).isEqualTo(ClaimantType.PRIVATE_LANDLORD);
        assertThat(claim.getDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(claimantStub.getOrgName()).isEqualTo("Greenfield Housing Association");
        assertThat(claimantStub.getNameKnown()).isEqualTo(VerticalYesNo.YES);
        assertThat(claim.getClaimParties())
            .extracting(party -> party.getRole() + ":" + party.getRank())
            .containsExactly("CLAIMANT:1", "DEFENDANT:1", "DEFENDANT:2");
        assertThat(pcsCaseEntity.getParties()).containsExactlyInAnyOrder(claimantStub, defendantOne, defendantTwo);
    }

    @Test
    void shouldBuildTheTenancyAndArrearsWithTheServicesAnOnlineClaimUses() {
        // Given
        PCSCase reviewed = reviewedClaim();
        TenancyLicenceEntity tenancy = new TenancyLicenceEntity();
        RentArrearsEntity arrears = new RentArrearsEntity();
        when(tenancyLicenceService.createTenancyLicenceEntity(reviewed)).thenReturn(tenancy);
        when(rentArrearsService.createRentArrearsEntity(reviewed)).thenReturn(arrears);

        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewed);

        // Then
        assertThat(pcsCaseEntity.getTenancyLicence()).isSameAs(tenancy);
        assertThat(pcsCaseEntity.getMainClaim().getRentArrears()).isSameAs(arrears);
        assertThat(reviewed.getRentDetails().getCalculatedDailyCharge()).isEqualByComparingTo("17.21");
    }

    @Test
    void shouldLeaveTheDailyChargeToTheCaseworkerWhenTheRentFrequencyIsOther() {
        // Given
        PCSCase reviewed = reviewedClaim();
        reviewed.getRentDetails().setFrequency(RentPaymentFrequency.OTHER);
        reviewed.getRentDetails().setDailyCharge(new BigDecimal("20.00"));

        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewed);

        // Then
        assertThat(reviewed.getRentDetails().getCalculatedDailyCharge()).isNull();
        verify(tenancyLicenceService).createTenancyLicenceEntity(reviewed);
    }

    @Test
    void shouldFlagTheClaimAsRentArrearsForTheCaseTypeKeyOnlyWhenArrearsWereGiven() {
        // Given
        PCSCase reviewed = reviewedClaim();
        reviewed.setRentArrears(null);

        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewed);

        // Then
        verify(pcsCaseService).applyCaseTypeKeys(pcsCaseEntity, ClaimantType.PRIVATE_LANDLORD, false);
    }

    @Test
    void shouldNotTreatAZeroTotalAsRentArrears() {
        // Given
        PCSCase reviewed = reviewedClaim();
        reviewed.getRentArrears().setTotal(BigDecimal.ZERO);

        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewed);

        // Then
        assertThat(pcsCaseEntity.getMainClaim().getDueToRentArrears()).isNull();
        verify(pcsCaseService).applyCaseTypeKeys(pcsCaseEntity, ClaimantType.PRIVATE_LANDLORD, false);
    }

    @Test
    void shouldClearAStaleCalculatedDailyChargeWhenTheRentWasCleared() {
        // Given
        PCSCase reviewed = reviewedClaim();
        reviewed.getRentDetails().setCalculatedDailyCharge(new BigDecimal("17.21"));
        reviewed.getRentDetails().setCurrentRent(null);

        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewed);

        // Then
        assertThat(reviewed.getRentDetails().getCalculatedDailyCharge()).isNull();
    }

    @Test
    void shouldStoreTheDailyRateFromTheFormWhenTheCaseworkerSaysTheWorkedOutChargeIsNotCorrect() {
        // Given
        PCSCase reviewed = reviewedClaim();
        reviewed.getRentDetails().setFrequency(RentPaymentFrequency.MONTHLY);
        reviewed.getRentDetails().setCurrentRent(new BigDecimal("650.00"));
        reviewed.getRentDetails().setPerDayCorrect(VerticalYesNo.NO);
        reviewed.getRentDetails().setAmendedDailyCharge(new BigDecimal("21.37"));
        TenancyLicenceEntity tenancy = new TenancyLicenceEntity();
        tenancy.setRentPerDay(new BigDecimal("21.35"));
        when(tenancyLicenceService.createTenancyLicenceEntity(reviewed)).thenReturn(tenancy);

        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewed);

        // Then
        assertThat(tenancy.getRentPerDay()).isEqualByComparingTo("21.37");
    }

    @Test
    void shouldKeepTheWorkedOutDailyChargeWhenTheCaseworkerAgreesWithIt() {
        // Given
        PCSCase reviewed = reviewedClaim();
        reviewed.getRentDetails().setPerDayCorrect(VerticalYesNo.YES);
        reviewed.getRentDetails().setAmendedDailyCharge(new BigDecimal("99.00"));
        TenancyLicenceEntity tenancy = new TenancyLicenceEntity();
        tenancy.setRentPerDay(new BigDecimal("17.21"));
        when(tenancyLicenceService.createTenancyLicenceEntity(reviewed)).thenReturn(tenancy);

        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewed);

        // Then
        assertThat(tenancy.getRentPerDay()).isEqualByComparingTo("17.21");
    }

    @Test
    void shouldSetTheCaseTypeKeysTheWayAnOnlineClaimDoes() {
        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewedClaim());

        // Then
        verify(pcsCaseService).applyCaseTypeKeys(pcsCaseEntity, ClaimantType.PRIVATE_LANDLORD, true);
    }

    @Test
    void shouldAttachTheScanToTheClaimAsAStatementOfCaseDocumentWithItsHashToken() {
        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewedClaim());

        // Then
        ArgumentCaptor<DocumentEntity> saved = ArgumentCaptor.forClass(DocumentEntity.class);
        verify(documentRepository).save(saved.capture());
        DocumentEntity document = saved.getValue();
        assertThat(document.getUrl()).isEqualTo(PaperScanFixtures.DOCUMENT_URL);
        assertThat(document.getBinaryUrl()).isEqualTo(PaperScanFixtures.DOCUMENT_URL + "/binary");
        assertThat(document.getDocumentId()).isEqualTo(PaperScanFixtures.DOCUMENT_ID);
        assertThat(document.getFileName()).isEqualTo("paper-claim-N5-N119.pdf");
        assertThat(document.getCategoryId()).isEqualTo(CaseFileCategory.STATEMENTS_OF_CASE.getId());
        assertThat(document.getHashToken()).isEqualTo("hash");
        assertThat(document.getClaim()).isSameAs(pcsCaseEntity.getMainClaim());
        assertThat(pcsCaseEntity.getDocuments()).containsExactly(document);
        assertThat(pcsCaseEntity.getMainClaim().getClaimDocuments())
            .extracting(ClaimDocumentEntity::getDocument).containsExactly(document);
    }

    @Test
    void shouldMarkTheScanAsMadeIntoTheCaseAfterSavingIt() {
        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewedClaim());

        // Then
        InOrder inOrder = inOrder(pcsCaseRepository, paperScanService);
        inOrder.verify(pcsCaseRepository).save(pcsCaseEntity);
        inOrder.verify(paperScanService).markCaseCreated(PaperScanFixtures.SCAN_ID, pcsCaseEntity);
        verify(claimRepository).save(pcsCaseEntity.getMainClaim());
    }

    private static PaperScanSnapshot scan() {
        return PaperScanFixtures.snapshot(PaperScanStatus.ANSWERS_SAVED).build();
    }

    private static PCSCase reviewedClaim() {
        return PCSCase.builder()
            .propertyAddress(AddressUK.builder().addressLine1("14 Acacia Avenue").postTown("Manchester")
                                 .postCode("M14 5TB").build())
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .claimantType(DynamicStringList.builder()
                              .value(DynamicStringListElement.builder()
                                         .code(ClaimantType.PRIVATE_LANDLORD.name())
                                         .label(ClaimantType.PRIVATE_LANDLORD.getLabel()).build())
                              .build())
            .claimantInformation(ClaimantInformation.builder()
                                     .fallbackClaimantName("Greenfield Housing Association").build())
            .defendant1(DefendantDetails.builder().nameKnown(VerticalYesNo.YES)
                            .firstName("John").lastName("Smith").build())
            .addAnotherDefendant(VerticalYesNo.NO)
            .rentDetails(RentDetails.builder()
                             .currentRent(new BigDecimal("120.50"))
                             .frequency(RentPaymentFrequency.WEEKLY)
                             .build())
            .rentArrears(RentArrearsSection.builder().total(new BigDecimal("1445.00")).build())
            .build();
    }
}
