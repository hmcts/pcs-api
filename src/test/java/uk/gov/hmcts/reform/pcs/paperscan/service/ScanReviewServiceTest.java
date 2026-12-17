package uk.gov.hmcts.reform.pcs.paperscan.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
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
    private PartyService partyService;
    @Mock
    private AddressMapper addressMapper;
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

        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(partyRepository.save(any(PartyEntity.class))).thenAnswer(call -> call.getArgument(0));
        when(partyRepository.saveAll(any())).thenAnswer(call -> call.getArgument(0));
        when(partyService.createDefendant(any())).thenAnswer(call -> {
            DefendantDetails details = call.getArgument(0);
            PartyEntity party = new PartyEntity();
            party.setFirstName(details.getFirstName());
            party.setLastName(details.getLastName());
            return party;
        });

        underTest = new ScanReviewService(pcsCaseService, pcsCaseRepository, claimRepository, partyRepository,
                                          partyService, addressMapper, paperScanService);
    }

    @Test
    void shouldSaveThePropertyAddressAndCountryOnTheCase() {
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
        underTest.applyReviewedClaim(CASE_REFERENCE, reviewed);

        // Then
        assertThat(pcsCaseEntity.getPropertyAddress()).isSameAs(addressEntity);
        assertThat(pcsCaseEntity.getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
        assertThat(pcsCaseEntity.getCaseManagementLocation()).isEqualTo(20262);
        assertThat(pcsCaseEntity.getBaseLocation()).isEqualTo(20262);
        assertThat(pcsCaseEntity.getRegionId()).isEqualTo(4);
    }

    @Test
    void shouldCreateAClaimWithTheClaimantAndEveryDefendant() {
        // When
        underTest.applyReviewedClaim(CASE_REFERENCE, reviewedClaim());

        // Then
        ClaimEntity claim = pcsCaseEntity.getMainClaim();
        assertThat(claim).isNotNull();
        assertThat(claim.getDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(claimantStub.getOrgName()).isEqualTo("Greenfield Housing Association");
        assertThat(claimantStub.getNameKnown()).isEqualTo(VerticalYesNo.YES);
        assertThat(claim.getClaimParties())
            .extracting(party -> party.getRole() + ":" + party.getRank())
            .containsExactly("CLAIMANT:1", "DEFENDANT:1", "DEFENDANT:2");
        assertThat(claim.getClaimParties().stream()
                       .filter(party -> party.getRole() == PartyRole.DEFENDANT)
                       .map(party -> party.getParty().getLastName()))
            .containsExactly("Smith", "Smith");
        assertThat(pcsCaseEntity.getParties()).hasSize(3);
    }

    @Test
    void shouldSaveTheTenancyRentAndArrears() {
        // When
        underTest.applyReviewedClaim(CASE_REFERENCE, reviewedClaim());

        // Then
        assertThat(pcsCaseEntity.getTenancyLicence().getType()).isEqualTo(CombinedLicenceType.ASSURED_TENANCY);
        assertThat(pcsCaseEntity.getTenancyLicence().getStartDate()).isEqualTo(LocalDate.of(2019, 3, 1));
        assertThat(pcsCaseEntity.getTenancyLicence().getRentAmount()).isEqualByComparingTo("120.50");
        assertThat(pcsCaseEntity.getTenancyLicence().getRentFrequency()).isEqualTo(RentPaymentFrequency.WEEKLY);
        assertThat(pcsCaseEntity.getTenancyLicence().getRentPerDay()).isEqualByComparingTo("17.21");
        assertThat(pcsCaseEntity.getMainClaim().getRentArrears().getTotalRentArrears())
            .isEqualByComparingTo("1445.00");
    }

    @Test
    void shouldRecordAnUnknownTenancyTypeAsOther() {
        // Given
        PCSCase reviewed = reviewedClaim();
        reviewed.setTenancyLicenceDetails(new TenancyLicenceDetails());
        reviewed.setRentDetails(null);
        reviewed.setRentArrears(null);

        // When
        underTest.applyReviewedClaim(CASE_REFERENCE, reviewed);

        // Then
        assertThat(pcsCaseEntity.getTenancyLicence().getType()).isEqualTo(CombinedLicenceType.OTHER);
        assertThat(pcsCaseEntity.getTenancyLicence().getOtherTypeDetails())
            .isEqualTo(ScanReviewService.TENANCY_TYPE_NOT_RECORDED);
        assertThat(pcsCaseEntity.getTenancyLicence().getRentAmount()).isNull();
        assertThat(pcsCaseEntity.getMainClaim().getRentArrears()).isNull();
        assertThat(pcsCaseEntity.getMainClaim().getDueToRentArrears()).isNull();
    }

    @Test
    void shouldMarkTheScanReviewedAfterSavingTheCase() {
        // When
        underTest.applyReviewedClaim(CASE_REFERENCE, reviewedClaim());

        // Then
        var inOrder = inOrder(pcsCaseRepository, paperScanService);
        inOrder.verify(pcsCaseRepository).save(pcsCaseEntity);
        inOrder.verify(paperScanService).markReviewed(CASE_REFERENCE);
        verify(claimRepository).save(pcsCaseEntity.getMainClaim());
    }

    private static PCSCase reviewedClaim() {
        return PCSCase.builder()
            .propertyAddress(AddressUK.builder().addressLine1("14 Acacia Avenue").postTown("Manchester")
                                 .postCode("M14 5TB").build())
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .claimantInformation(ClaimantInformation.builder()
                                     .fallbackClaimantName("Greenfield Housing Association").build())
            .defendant1(defendant("John", "Smith"))
            .addAnotherDefendant(VerticalYesNo.YES)
            .additionalDefendants(List.of(ListValue.<DefendantDetails>builder()
                                              .id("1").value(defendant("Jane", "Smith")).build()))
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .typeOfTenancyLicence(TenancyLicenceType.ASSURED_TENANCY)
                                       .tenancyLicenceDate(LocalDate.of(2019, 3, 1))
                                       .build())
            .rentDetails(RentDetails.builder()
                             .currentRent(new BigDecimal("120.50"))
                             .frequency(RentPaymentFrequency.WEEKLY)
                             .build())
            .rentArrears(RentArrearsSection.builder().total(new BigDecimal("1445.00")).build())
            .build();
    }

    private static DefendantDetails defendant(String firstName, String lastName) {
        return DefendantDetails.builder().nameKnown(VerticalYesNo.YES).firstName(firstName).lastName(lastName).build();
    }
}
