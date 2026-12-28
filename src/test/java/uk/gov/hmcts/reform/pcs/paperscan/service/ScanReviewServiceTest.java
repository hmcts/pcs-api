package uk.gov.hmcts.reform.pcs.paperscan.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.PossessionAlternativesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimDocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.TenancyLicenceEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.RentArrearsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyType;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseNoteService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.PossessionAlternativesService;
import uk.gov.hmcts.reform.pcs.ccd.service.RentArrearsService;
import uk.gov.hmcts.reform.pcs.ccd.service.StatementOfTruthService;
import uk.gov.hmcts.reform.pcs.ccd.service.TenancyLicenceService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType;
import uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Claimant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.GroundReason;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Notice;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Particulars;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScanReviewServiceTest {

    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private PcsCaseService pcsCaseService;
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
    @Mock
    private StatementOfTruthService statementOfTruthService;
    @Mock
    private CaseNoteService caseNoteService;
    @Mock
    private PossessionAlternativesService possessionAlternativesService;

    private static final Claimant PERSON = new Claimant("PERSON", "Priya", "Raman", null);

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

        underTest = new ScanReviewService(pcsCaseService, claimRepository, partyRepository,
                                          documentRepository, partyService, tenancyLicenceService,
                                          rentArrearsService, addressMapper, moneyFormatter, paperScanService,
                                          statementOfTruthService, caseNoteService,
                                          possessionAlternativesService);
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
    void shouldSaveTheGroundsTheWayAnOnlineClaimDoesAndTakeRentArrearsFromThem() {
        // When
        underTest.createClaim(CASE_REFERENCE, scan(answers(PERSON, null, "ASSURED_TENANCY", "GROUND_8", "GROUND_12")),
                              reviewedClaim());

        // Then
        ClaimEntity claim = pcsCaseEntity.getMainClaim();
        assertThat(claim.getClaimGrounds())
            .extracting(ground -> ground.getCategory() + ":" + ground.getCode() + ":" + ground.getIsRentArrears())
            .containsExactlyInAnyOrder("PRIVATE_LANDLORD_ASSURED_MANDATORY:GROUND_8:true",
                                       "PRIVATE_LANDLORD_ASSURED_DISCRETIONARY:GROUND_12:false");
        assertThat(claim.getDueToRentArrears()).isEqualTo(YesOrNo.YES);
        verify(pcsCaseService).applyCaseTypeKeys(pcsCaseEntity, claim);
    }

    @Test
    void shouldNotTakeRentArrearsFromTheArrearsTotalWhenNoGroundIsForRentArrears() {
        // When
        underTest.createClaim(CASE_REFERENCE, scan(answers(PERSON, null, "ASSURED_TENANCY", "GROUND_1")),
                              reviewedClaim());

        // Then
        ClaimEntity claim = pcsCaseEntity.getMainClaim();
        assertThat(claim.getDueToRentArrears()).isEqualTo(YesOrNo.NO);
        assertThat(claim.getClaimGrounds()).singleElement()
            .satisfies(ground -> assertThat(ground.getIsRentArrears()).isFalse());
    }

    @Test
    void shouldLeaveRentArrearsUnansweredForATenancyTheOnlineClaimDoesNotAskItFor() {
        // When
        underTest.createClaim(CASE_REFERENCE, scan(answers(PERSON, null, "SECURE_TENANCY", "SECURE_RENT_ARREARS")),
                              reviewedClaim());

        // Then
        ClaimEntity claim = pcsCaseEntity.getMainClaim();
        assertThat(claim.getDueToRentArrears()).isNull();
        assertThat(claim.getClaimGrounds()).singleElement().satisfies(ground -> {
            assertThat(ground.getCode()).isEqualTo("RENT_ARREARS_OR_BREACH_OF_TENANCY");
            assertThat(ground.getIsRentArrears()).isTrue();
        });
    }

    @Test
    void shouldSaveTheOtherGroundWithItsDescription() {
        // Given
        PaperClaimReviewRequest base = answers(PERSON, null, "ASSURED_TENANCY", "OTHER");
        PaperClaimReviewRequest request = new PaperClaimReviewRequest(base.propertyAddress(),
            base.legislativeCountry(), base.claimant(), base.additionalClaimants(), base.claimantType(),
            base.defendants(), base.tenancy(), base.rent(), base.dailyRate(), base.arrearsTotal(), base.grounds(),
            "Nuisance to neighbours", base.fees(), base.statementOfTruth());

        // When
        underTest.createClaim(CASE_REFERENCE, scan(request), reviewedClaim());

        // Then
        assertThat(pcsCaseEntity.getMainClaim().getClaimGrounds()).singleElement().satisfies(ground -> {
            assertThat(ground.getCategory().name()).isEqualTo("PRIVATE_LANDLORD_ASSURED_OTHER");
            assertThat(ground.getDescription()).isEqualTo("Nuisance to neighbours");
        });
    }

    @Test
    void shouldKeepHelpWithFeesAppliedForOnlineAsTheOnlineClaimKeepsItWithTheClaimantAsTheParty() {
        // Given
        PaperClaimReviewRequest base = PaperScanFixtures.validAnswers();
        PaperClaimReviewRequest request = base.withFeesAndStatementOfTruth(
            new PaperClaimReviewRequest.Fees("HWF_ONLINE", "hwf a1b 23c", null, null, null, null),
            base.statementOfTruth());

        // When
        underTest.createClaim(CASE_REFERENCE, scan(request), reviewedClaim());

        // Then
        ClaimEntity claim = pcsCaseEntity.getMainClaim();
        assertThat(claim.getFeePayments()).singleElement().satisfies(payment -> {
            assertThat(payment.getPaymentCallbackHandlerType()).isEqualTo(PaymentCallbackHandlerType.CLAIM);
            assertThat(payment.getParty()).isSameAs(claimantStub);
            assertThat(payment.getServiceRequestReference()).isNull();
            assertThat(payment.getHelpWithFees().getHwfReference()).isEqualTo("HWF-A1B-23C");
        });
        assertThat(claim.latestClaimFeePayment()).isPresent();
    }

    @Test
    void shouldKeepNoFeePaymentForTheOtherWaysTheFeeIsPaidOrNotIncluded() {
        // Given
        PaperClaimReviewRequest base = PaperScanFixtures.validAnswers();
        List<PaperClaimReviewRequest.Fees> others = List.of(
            new PaperClaimReviewRequest.Fees("HWF_EX160", null, null, null, null, null),
            new PaperClaimReviewRequest.Fees("OTHER", null, "Account being opened", null, null, null),
            new PaperClaimReviewRequest.Fees(null, null, null, "PBA", "PBA1234567", "CASE-42"));

        for (PaperClaimReviewRequest.Fees fees : others) {
            PcsCaseEntity fresh = new PcsCaseEntity();
            fresh.setCaseReference(CASE_REFERENCE);
            fresh.addParty(claimantStub);
            when(pcsCaseService.createCaseFromPaperScan(CASE_REFERENCE)).thenReturn(fresh);
            when(partyService.findClaimantStub(fresh)).thenReturn(Optional.of(claimantStub));

            // When
            underTest.createClaim(CASE_REFERENCE,
                                  scan(base.withFeesAndStatementOfTruth(fees, base.statementOfTruth())),
                                  reviewedClaim());

            // Then
            assertThat(fresh.getMainClaim().getFeePayments()).as(String.valueOf(fees)).isEmpty();
        }
    }

    @Test
    void shouldSaveTheStatementOfTruthTheOnlineClaimBuildsWithTheDateItWasSigned() {
        // Given
        StatementOfTruthEntity statement = StatementOfTruthEntity.builder()
            .completedBy(StatementOfTruthCompletedBy.CLAIMANT).fullName("Priya Raman")
            .completedDate(LocalDateTime.of(2026, 12, 28, 10, 0)).build();
        PCSCase reviewed = reviewedClaim();
        when(statementOfTruthService.createStatementOfTruthEntity(reviewed)).thenReturn(statement);

        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewed);

        // Then
        ClaimEntity claim = pcsCaseEntity.getMainClaim();
        assertThat(claim.getStatementOfTruth()).isSameAs(statement);
        assertThat(statement.getClaim()).isSameAs(claim);
        assertThat(statement.getCompletedDate()).isEqualTo(LocalDateTime.of(2026, 12, 10, 0, 0));
    }

    @Test
    void shouldKeepTheCompletedDateTheOnlineClaimGivesWhenNoSigningDateWasRead() {
        // Given
        PaperClaimReviewRequest base = PaperScanFixtures.validAnswers();
        PaperClaimReviewRequest request = base.withFeesAndStatementOfTruth(base.fees(),
            new PaperClaimReviewRequest.StatementOfTruth("CLAIMANT", "BELIEVE_TRUE", "Priya Raman", null, null,
                                                         null));
        StatementOfTruthEntity statement = StatementOfTruthEntity.builder()
            .completedDate(LocalDateTime.of(2026, 12, 28, 10, 0)).build();
        PCSCase reviewed = reviewedClaim();
        when(statementOfTruthService.createStatementOfTruthEntity(reviewed)).thenReturn(statement);

        // When
        underTest.createClaim(CASE_REFERENCE, scan(request), reviewed);

        // Then
        assertThat(statement.getCompletedDate()).isEqualTo(LocalDateTime.of(2026, 12, 28, 10, 0));
    }

    @Test
    void shouldSaveAPersonClaimantByTheirNamesAsAnIndividual() {
        // When
        underTest.createClaim(CASE_REFERENCE, scan(answers(PERSON, null, "ASSURED_TENANCY", "GROUND_8")),
                              reviewedClaim());

        // Then
        assertThat(claimantStub.getType()).isEqualTo(PartyType.INDIVIDUAL);
        assertThat(claimantStub.getFirstName()).isEqualTo("Priya");
        assertThat(claimantStub.getLastName()).isEqualTo("Raman");
        assertThat(claimantStub.getOrgName()).isNull();
        assertThat(claimantStub.getNameKnown()).isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldSaveAnOrganisationClaimantByItsNameAsAnOrganisation() {
        // Given
        Claimant organisation = new Claimant("ORGANISATION", null, null, "Greenfield Housing Association");

        // When
        underTest.createClaim(CASE_REFERENCE, scan(answers(organisation, null, "ASSURED_TENANCY", "GROUND_8")),
                              reviewedClaim());

        // Then
        assertThat(claimantStub.getType()).isEqualTo(PartyType.ORGANISATION);
        assertThat(claimantStub.getOrgName()).isEqualTo("Greenfield Housing Association");
        assertThat(claimantStub.getFirstName()).isNull();
        assertThat(claimantStub.getLastName()).isNull();
    }

    @Test
    void shouldSaveFurtherClaimantsAsClaimantsOfTheClaimAfterTheFirst() {
        // Given
        List<Claimant> others = List.of(new Claimant("PERSON", "Dev", "Raman", null),
                                        new Claimant("ORGANISATION", null, null, "Raman Lettings"));

        // When
        underTest.createClaim(CASE_REFERENCE, scan(answers(PERSON, others, "ASSURED_TENANCY", "GROUND_8")),
                              reviewedClaim());

        // Then
        ClaimEntity claim = pcsCaseEntity.getMainClaim();
        assertThat(claim.getClaimParties())
            .extracting(party -> party.getRole() + ":" + party.getRank())
            .containsExactly("CLAIMANT:1", "CLAIMANT:2", "CLAIMANT:3");
        assertThat(pcsCaseEntity.getParties())
            .filteredOn(party -> !party.isClaimCreator() && party.getType() != null)
            .extracting(party -> party.getType() + ":" + party.getFirstName() + ":" + party.getOrgName())
            .containsExactlyInAnyOrder("INDIVIDUAL:Dev:null", "ORGANISATION:null:Raman Lettings");
    }

    @Test
    void shouldSaveEachClaimantsAddressAsTheirRegisteredAddressAndTheAddressForDocuments() {
        // Given
        PaperClaimReviewRequest.Address first = new PaperClaimReviewRequest.Address(
            "41 Placeholder Gardens", "Didsbury", "", "Manchester", "Greater Manchester", "M20 2RN");
        PaperClaimReviewRequest.Address second = new PaperClaimReviewRequest.Address(
            "9 Sample Close", "", "", "Stockport", "", "SK4 4AB");
        mapAddresses();

        // When
        underTest.createClaim(CASE_REFERENCE, scan(answers(
            new Claimant("PERSON", "Priya", "Raman", null, first),
            List.of(new Claimant("PERSON", "Dev", "Raman", null, second)), "ASSURED_TENANCY", "GROUND_8")),
                              reviewedClaim());

        // Then
        assertThat(claimantStub.getRegisteredAddress().getAddressLine1()).isEqualTo("41 Placeholder Gardens");
        assertThat(claimantStub.getAddress().getPostcode()).isEqualTo("M20 2RN");
        assertThat(claimantStub.getAddress()).isNotSameAs(claimantStub.getRegisteredAddress());
        assertThat(pcsCaseEntity.getParties())
            .filteredOn(party -> "Dev".equals(party.getFirstName()))
            .singleElement().satisfies(party -> {
                assertThat(party.getRegisteredAddress().getPostcode()).isEqualTo("SK4 4AB");
                assertThat(party.getAddress().getPostcode()).isEqualTo("SK4 4AB");
            });
    }

    @Test
    void shouldSendDocumentsToTheAddressGivenForThemAndKeepTheEmailAndPhoneOnTheFirstClaimant() {
        // Given
        mapAddresses();
        PaperClaimReviewRequest base = PaperScanFixtures.validAnswers();
        PaperClaimReviewRequest request = base.withContactAndPaperOnly(new PaperClaimReviewRequest.Contact(
            new PaperClaimReviewRequest.Address("Suite 5, Notreal House", "200 Deansgate", "", "Manchester", "",
                                                "M3 4LZ"),
            "harriet@example.com", "0161 496 0734"), null);

        // When
        underTest.createClaim(CASE_REFERENCE, scan(request), reviewedClaim());

        // Then
        assertThat(claimantStub.getAddress().getAddressLine1()).isEqualTo("Suite 5, Notreal House");
        assertThat(claimantStub.getRegisteredAddress().getAddressLine1()).isEqualTo("22 Mill Lane");
        assertThat(claimantStub.getEmailAddress()).isEqualTo("harriet@example.com");
        assertThat(claimantStub.getPhoneNumberProvided()).isEqualTo(VerticalYesNo.YES);
        assertThat(claimantStub.getPhoneNumber()).isEqualTo("01614960734");
    }

    @Test
    void shouldKeepNoPhoneNumberWhenNoneWasGiven() {
        // Given
        mapAddresses();
        PaperClaimReviewRequest base = PaperScanFixtures.validAnswers();

        // When
        underTest.createClaim(CASE_REFERENCE, scan(base.withContactAndPaperOnly(
            new PaperClaimReviewRequest.Contact(null, "harriet@example.com", null), null)), reviewedClaim());

        // Then
        assertThat(claimantStub.getPhoneNumberProvided()).isEqualTo(VerticalYesNo.NO);
        assertThat(claimantStub.getPhoneNumber()).isNull();
        assertThat(claimantStub.getAddress().getAddressLine1()).isEqualTo("22 Mill Lane");
    }

    @Test
    void shouldAddACaseNoteOfTheAnswersWithNoOnlineFieldToTheNewCase() {
        // Given
        PaperClaimReviewRequest base = PaperScanFixtures.validAnswers();
        PaperClaimReviewRequest request = base.withContactAndPaperOnly(null, new PaperClaimReviewRequest.PaperOnly(
            true, false, null, null, null, "QF/FICT/017", null));

        // When
        underTest.createClaim(CASE_REFERENCE, scan(request), reviewedClaim());

        // Then
        ArgumentCaptor<List<String>> notes = ArgumentCaptor.captor();
        verify(caseNoteService).addCaseNotes(org.mockito.ArgumentMatchers.same(pcsCaseEntity), notes.capture());
        assertThat(notes.getValue()).singleElement().asString()
            .contains("N5 page 8, Reference number: QF/FICT/017")
            .contains("N5 3.5, Does, or will, the claim include any issues under the Human Rights Act 1998?: No");
    }

    @Test
    void shouldAddNoCaseNoteWhenNoAnswerHasNoOnlineField() {
        // Given
        PaperClaimReviewRequest base = PaperScanFixtures.validAnswers();

        // When
        underTest.createClaim(CASE_REFERENCE,
                              scan(base.withFeesAndStatementOfTruth(null, base.statementOfTruth())), reviewedClaim());

        // Then
        verify(caseNoteService, never()).addCaseNotes(any(), any());
    }

    private void mapAddresses() {
        lenient().when(partyService.mapAddress(any(AddressUK.class))).thenAnswer(call -> {
            AddressUK address = call.getArgument(0);
            AddressEntity entity = new AddressEntity();
            entity.setAddressLine1(address.getAddressLine1());
            entity.setPostcode(address.getPostCode());
            return entity;
        });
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
    void shouldSaveEachGroundWithTheReasonKeyedByItAsTheOnlineClaimKeepsAGroundsReason() {
        // Given
        PaperClaimReviewRequest base = answers(PERSON, null, "ASSURED_TENANCY", "GROUND_8", "GROUND_12");
        PaperClaimReviewRequest request = base.withParticulars(new Particulars(
            List.of(new GroundReason("GROUND_12", "Breach of clause 4."),
                    new GroundReason("GROUND_8", "Over two months.")),
            null, null, null, null, null, null, null));

        // When
        underTest.createClaim(CASE_REFERENCE, scan(request), reviewedClaim());

        // Then
        assertThat(pcsCaseEntity.getMainClaim().getClaimGrounds())
            .extracting(ClaimGroundEntity::getCode, ClaimGroundEntity::getReason)
            .containsExactlyInAnyOrder(tuple("GROUND_8", "Over two months."),
                                       tuple("GROUND_12", "Breach of clause 4."));
    }

    @Test
    void shouldNotPutTheReasonsOfUnchosenGroundsOnTheOnlyChosenGroundWhenItsReasonIsEmptied() {
        // Given
        PaperClaimReviewRequest base = answers(PERSON, null, "ASSURED_TENANCY", "GROUND_8");
        PaperClaimReviewRequest request = base.withParticulars(new Particulars(
            List.of(new GroundReason("GROUND_8", " "), new GroundReason("GROUND_10", "Rent unpaid.")),
            null, null, null, null, null, null, null));

        // When
        underTest.createClaim(CASE_REFERENCE, scan(request), reviewedClaim());

        // Then
        assertThat(pcsCaseEntity.getMainClaim().getClaimGrounds())
            .extracting(ClaimGroundEntity::getCode, ClaimGroundEntity::getReason)
            .containsExactly(tuple("GROUND_8", null));
        verify(caseNoteService).addCaseNotes(eq(pcsCaseEntity), argThat(notes -> notes.stream().anyMatch(
            note -> note.contains("reason for ground") && note.contains("which was not chosen: Rent unpaid."))));
    }

    @Test
    void shouldSaveWhatIsKnownOfTheClaimantAndTheDefendantsOnTheClaim() {
        // Given
        PCSCase reviewed = reviewedClaim();
        reviewed.setClaimantCircumstances(ClaimantCircumstances.builder()
            .claimantCircumstancesSelect(VerticalYesNo.YES).claimantCircumstancesDetails("Owns one flat.").build());
        reviewed.setDefendantCircumstances(DefendantCircumstances.builder()
            .hasDefendantCircumstancesInfo(VerticalYesNo.NO).build());

        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewed);

        // Then
        ClaimEntity claim = pcsCaseEntity.getMainClaim();
        assertThat(claim.getClaimantCircumstancesProvided()).isEqualTo(VerticalYesNo.YES);
        assertThat(claim.getClaimantCircumstances()).isEqualTo("Owns one flat.");
        assertThat(claim.getDefendantCircumstancesProvided()).isEqualTo(VerticalYesNo.NO);
        assertThat(claim.getDefendantCircumstances()).isNull();
    }

    @Test
    void shouldSaveTheNoticeWithItsTypeAndTheDayItWasServedAndItsMethodWhenTheCaseworkerGaveOne() {
        // Given
        PaperClaimReviewRequest request = PaperScanFixtures.validAnswers().withParticulars(new Particulars(
            null, null, new Notice(true, "NOTICE_SEEKING_POSSESSION", null, "FIRST_CLASS_POST", "2026-09-03"), null,
            null, null, null, null));

        // When
        underTest.createClaim(CASE_REFERENCE, scan(request), reviewedClaim());

        // Then
        NoticeOfPossessionEntity notice = pcsCaseEntity.getMainClaim().getNoticeOfPossession();
        assertThat(notice.getNoticeServed()).isEqualTo(YesOrNo.YES);
        assertThat(notice.getNoticeType()).isEqualTo("Notice seeking possession");
        assertThat(notice.getNoticeDate()).isEqualTo(java.time.LocalDate.of(2026, 9, 3));
        assertThat(notice.getServingMethod()).isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST);
        assertThat(notice.getServiceMethods()).singleElement().satisfies(method -> {
            assertThat(method.getMethod()).isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST);
            assertThat(method.getServedDate()).isEqualTo(java.time.LocalDate.of(2026, 9, 3));
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"PERSONALLY_HANDED", "EMAIL", "OTHER_ELECTRONIC", "OTHER"})
    void shouldSaveTheDayServedAsTheStartOfThatDayForTheMethodsThatKeepATime(String serviceMethod) {
        // Given
        PaperClaimReviewRequest request = PaperScanFixtures.validAnswers().withParticulars(new Particulars(
            null, null, new Notice(true, "NOTICE_SEEKING_POSSESSION", null, serviceMethod, "2026-09-03"), null,
            null, null, null, null));

        // When
        underTest.createClaim(CASE_REFERENCE, scan(request), reviewedClaim());

        // Then
        NoticeOfPossessionEntity notice = pcsCaseEntity.getMainClaim().getNoticeOfPossession();
        assertThat(notice.getNoticeDateTime()).isEqualTo(java.time.LocalDate.of(2026, 9, 3).atStartOfDay());
        assertThat(notice.getNoticeDate()).isNull();
        assertThat(notice.getServingMethod()).isEqualTo(NoticeServiceMethod.valueOf(serviceMethod));
    }

    @ParameterizedTest
    @ValueSource(strings = {"FIRST_CLASS_POST", "DELIVERED_PERMITTED_PLACE"})
    void shouldSaveTheDayServedAsADateForThePostAndPermittedPlaceMethods(String serviceMethod) {
        // Given
        PaperClaimReviewRequest request = PaperScanFixtures.validAnswers().withParticulars(new Particulars(
            null, null, new Notice(true, "NOTICE_SEEKING_POSSESSION", null, serviceMethod, "2026-09-03"), null,
            null, null, null, null));

        // When
        underTest.createClaim(CASE_REFERENCE, scan(request), reviewedClaim());

        // Then
        NoticeOfPossessionEntity notice = pcsCaseEntity.getMainClaim().getNoticeOfPossession();
        assertThat(notice.getNoticeDate()).isEqualTo(java.time.LocalDate.of(2026, 9, 3));
        assertThat(notice.getNoticeDateTime()).isNull();
    }

    @Test
    void shouldSaveAnOtherNoticeByTheDetailsWrittenForItAndNoMethodWhenNoneWasGiven() {
        // Given
        PaperClaimReviewRequest request = answers(PERSON, null, "ASSURED_TENANCY", "GROUND_8")
            .withParticulars(new Particulars(null, null, new Notice(true, "OTHER", "Letter before action", null,
                                                                    "2026-10-01"), null, null, null, null, null));
        PaperClaimReviewRequest notPrivateLandlord = new PaperClaimReviewRequest(request.propertyAddress(),
            request.legislativeCountry(), request.claimant(), null, "OTHER", request.defendants(),
            request.tenancy(), request.rent(), request.dailyRate(), request.arrearsTotal(),
            List.of("SERIOUS_RENT_ARREARS_GROUND8"), null, request.fees(), request.statementOfTruth(), null, null,
            request.particulars());

        // When
        underTest.createClaim(CASE_REFERENCE, scan(notPrivateLandlord), reviewedClaim());

        // Then
        NoticeOfPossessionEntity notice = pcsCaseEntity.getMainClaim().getNoticeOfPossession();
        assertThat(notice.getNoticeType()).isEqualTo("Letter before action");
        assertThat(notice.getServingMethod()).isNull();
        assertThat(notice.getServiceMethods()).isEmpty();
    }

    @Test
    void shouldSaveNoNoticeServedWithNothingElse() {
        // Given
        PaperClaimReviewRequest request = PaperScanFixtures.validAnswers().withParticulars(new Particulars(
            null, null, new Notice(false, null, null, null, null), null, null, null, null, null));

        // When
        underTest.createClaim(CASE_REFERENCE, scan(request), reviewedClaim());

        // Then
        NoticeOfPossessionEntity notice = pcsCaseEntity.getMainClaim().getNoticeOfPossession();
        assertThat(notice.getNoticeServed()).isEqualTo(YesOrNo.NO);
        assertThat(notice.getNoticeType()).isNull();
    }

    @Test
    void shouldSaveTheUnderlesseeOrMortgageeAsAPartyOfTheClaimAndTheAnswersOnTheClaim() {
        // Given
        PCSCase reviewed = reviewedClaim();
        reviewed.setHasUnderlesseeOrMortgagee(VerticalYesNo.YES);
        reviewed.setAddAdditionalUnderlesseeOrMortgagee(VerticalYesNo.NO);
        PartyEntity underlessee = new PartyEntity();
        when(partyService.createUnderlesseeOrMortgagees(reviewed)).thenReturn(List.of(underlessee));

        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewed);

        // Then
        ClaimEntity claim = pcsCaseEntity.getMainClaim();
        assertThat(claim.getUnderlesseeOrMortgagee()).isEqualTo(VerticalYesNo.YES);
        assertThat(claim.getAdditionalUnderlesseesOrMortgagees()).isEqualTo(VerticalYesNo.NO);
        assertThat(pcsCaseEntity.getParties()).contains(underlessee);
        assertThat(claim.getClaimParties()).anySatisfy(party -> {
            assertThat(party.getParty()).isSameAs(underlessee);
            assertThat(party.getRole()).isEqualTo(PartyRole.UNDERLESSEE_OR_MORTGAGEE);
        });
    }

    @Test
    void shouldSaveTheClaimInTheAlternativeToPossessionWithTheOnlineClaimsService() {
        // Given
        PCSCase reviewed = reviewedClaim();
        PossessionAlternativesEntity alternatives = new PossessionAlternativesEntity();
        when(possessionAlternativesService.createPossessionAlternativesEntity(reviewed)).thenReturn(alternatives);

        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewed);

        // Then
        assertThat(pcsCaseEntity.getMainClaim().getPossessionAlternativesEntity()).isSameAs(alternatives);
        assertThat(alternatives.getClaim()).isSameAs(pcsCaseEntity.getMainClaim());
    }

    @Test
    void shouldAddTheAnswersThatHaveNoOnlineFieldToTheCaseNotes() {
        // Given
        PaperClaimReviewRequest request = PaperScanFixtures.validAnswers().withParticulars(new Particulars(
            List.of(new GroundReason("GROUND_8", "Over two months.")), null, null, null, null, null, null, null,
            List.of("The claimants rely on ground 8."), null));

        // When
        underTest.createClaim(CASE_REFERENCE, scan(request), reviewedClaim());

        // Then
        verify(caseNoteService).addCaseNotes(pcsCaseEntity, List.of(
            "Paper claim: answers with no online field:\nN5 page 6, How to pay the court fee: Debit or credit card\n"
                + "N119 4.1, reason not for a ground: "
                + "The claimants rely on ground 8."));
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
    void shouldMarkTheScanAsMadeIntoTheCaseAfterSavingTheDocument() {
        // When
        underTest.createClaim(CASE_REFERENCE, scan(), reviewedClaim());

        // Then
        InOrder inOrder = inOrder(documentRepository, paperScanService);
        inOrder.verify(documentRepository).save(any(DocumentEntity.class));
        inOrder.verify(paperScanService).markCaseCreated(PaperScanFixtures.SCAN_ID, pcsCaseEntity);
        verify(claimRepository).save(pcsCaseEntity.getMainClaim());
    }

    private static PaperScanSnapshot scan() {
        return scan(PaperScanFixtures.validAnswers());
    }

    private static PaperScanSnapshot scan(PaperClaimReviewRequest answers) {
        return PaperScanFixtures.snapshot(PaperScanStatus.ANSWERS_SAVED).answers(answers).build();
    }

    private static PaperClaimReviewRequest answers(Claimant claimant, List<Claimant> others, String tenancyType,
                                                   String... grounds) {
        PaperClaimReviewRequest base = PaperScanFixtures.validAnswers();
        return new PaperClaimReviewRequest(base.propertyAddress(), base.legislativeCountry(), claimant, others,
            base.claimantType(), base.defendants(),
            new PaperClaimReviewRequest.Tenancy(tenancyType, null, null, null, "2019-03-01"), base.rent(),
            base.dailyRate(), base.arrearsTotal(), List.of(grounds), null, base.fees(), base.statementOfTruth());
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
