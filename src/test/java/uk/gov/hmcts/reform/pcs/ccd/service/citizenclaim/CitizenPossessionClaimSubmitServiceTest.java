package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeType;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.FeignException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.Flags;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.payments.response.PaymentServiceResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.CitizenClaimRentProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentIntervalUnit;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPaymentPattern;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWeekday;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaimFixtures;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsReasonsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractDiscretionaryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractGroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractMandatoryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.TenancyLicenceEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.citizenclaim.CitizenClaimSubmissionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.RentArrearsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseHardDeleteRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.citizenclaim.CitizenClaimSubmissionRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.ClaimPartyContactDetailsRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.ClaimPartyOrganisationRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.AsbProhibitedConductService;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseLinkService;
import uk.gov.hmcts.reform.pcs.ccd.service.ClaimGroundService;
import uk.gov.hmcts.reform.pcs.ccd.service.ClaimService;
import uk.gov.hmcts.reform.pcs.ccd.service.NoticeOfPossessionService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.PossessionAlternativesService;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordTenancyAnswersCleaner;
import uk.gov.hmcts.reform.pcs.ccd.service.RentArrearsService;
import uk.gov.hmcts.reform.pcs.ccd.service.StatementOfTruthService;
import uk.gov.hmcts.reform.pcs.ccd.service.TenancyLicenceService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentService;
import uk.gov.hmcts.reform.pcs.ccd.service.ground.PrivateLandlordClaimGroundService;
import uk.gov.hmcts.reform.pcs.ccd.service.ground.WalesSecureClaimGroundService;
import uk.gov.hmcts.reform.pcs.ccd.service.ground.WalesStandardClaimGroundService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.DefendantSupportEligibilityResolver;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.AssuredTenancyRentSectionRoutingPolicy;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.IntroductoryDemotedOtherRentSectionRoutingPolicy;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.RegulatedTenancyRentSectionRoutingPolicy;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.RentSectionRoutingService;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.SecureFlexibleRentSectionRoutingPolicy;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.ccd.util.PostcodeValidator;
import uk.gov.hmcts.reform.pcs.exception.IdamException;
import uk.gov.hmcts.reform.pcs.feesandpay.exception.FeeNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeesAndPayTaskData;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeService;
import uk.gov.hmcts.reform.pcs.feesandpay.service.PaymentService;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;
import uk.gov.hmcts.reform.pcs.notify.repository.NotificationRepository;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.PostCodeCourtService;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.WALES_SECURE_DISCRETIONARY;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.WALES_SECURE_ESTATE_MANAGEMENT;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.WALES_SECURE_MANDATORY;

@ExtendWith(MockitoExtension.class)
class CitizenPossessionClaimSubmitServiceTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final UUID CLAIMANT_PARTY_ID = UUID.randomUUID();
    private static final AddressUK CASE_ADDRESS = AddressUK.builder()
        .addressLine1("1 Case Street").postTown("Bradford").postCode("BD10 0JB").build();

    @Mock
    private PcsCaseRepository pcsCaseRepository;
    @Mock
    private ClaimRepository claimRepository;
    @Mock
    private PartyRepository partyRepository;
    @Mock
    private CaseFlagService caseFlagService;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private PostCodeCourtService postCodeCourtService;
    @Mock
    private DocumentService documentService;
    @Mock
    private AddressMapper addressMapper;
    @Mock
    private CitizenClaimSubmissionRepository submissionRepository;
    @Mock
    private FeeService feeService;
    @Mock
    private PaymentService paymentService;

    @Captor
    private ArgumentCaptor<ClaimEntity> claimCaptor;
    @Captor
    private ArgumentCaptor<CitizenClaimSubmissionEntity> submissionCaptor;
    @Captor
    private ArgumentCaptor<FeesAndPayTaskData> feeTaskCaptor;
    @Captor
    private ArgumentCaptor<PCSCase> documentCaseCaptor;

    private final ObjectMapper objectMapper = CitizenPossessionClaimFixtures.draftObjectMapper();
    private final CitizenPossessionClaimApplicableAnswers applicableAnswers =
        new CitizenPossessionClaimApplicableAnswers(objectMapper);
    private final FeeDetails caseIssueFee = FeeDetails.builder().code("FEE0412").feeAmount(new BigDecimal("404.00"))
        .build();

    private PcsCaseEntity pcsCaseEntity;
    private PartyEntity claimantStub;
    private PartyService partyService;
    private CitizenPossessionClaimSubmitService underTest;

    @BeforeEach
    void setUp() {
        pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setCaseReference(CASE_REFERENCE);
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.ENGLAND);
        pcsCaseEntity.setPropertyAddress(new AddressEntity());
        claimantStub = new PartyEntity();
        claimantStub.setId(CLAIMANT_PARTY_ID);
        claimantStub.setClaimCreator(true);
        claimantStub.setIdamId("citizen-1");
        pcsCaseEntity.addParty(claimantStub);

        when(claimRepository.save(any(ClaimEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(partyRepository.save(any(PartyEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(partyRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(documentService.createAllDocuments(any(PCSCase.class), any(PcsCaseEntity.class)))
            .thenReturn(List.of());
        lenient().when(addressMapper.toAddressEntityAndNormalise(any())).thenAnswer(invocation -> new AddressEntity());
        lenient().when(addressMapper.toAddressUK(pcsCaseEntity.getPropertyAddress())).thenReturn(CASE_ADDRESS);
        lenient().when(feeService.getFee(FeeType.CASE_ISSUE_FEE)).thenReturn(caseIssueFee);
        lenient().when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCaseEntity));
        PaymentServiceResponse serviceRequest = new PaymentServiceResponse();
        serviceRequest.setServiceRequestReference("2026-1762441234567");
        lenient().when(paymentService.createServiceRequest(any())).thenReturn(serviceRequest);

        Clock clock = Clock.fixed(Instant.parse("2026-11-06T10:00:00Z"), ZoneOffset.UTC);
        partyService = new PartyService(partyRepository, addressMapper, mock(OrganisationService.class),
                                        featureToggleService, mock(PostcodeValidator.class));
        ClaimService claimService = new ClaimService(
            claimRepository, claimGroundService(), new PossessionAlternativesService(),
            new AsbProhibitedConductService(), new RentArrearsService(), new NoticeOfPossessionService(),
            new StatementOfTruthService(null, null, clock), clock);
        PcsCaseService pcsCaseService = new PcsCaseService(
            pcsCaseRepository, mock(PcsCaseHardDeleteRepository.class), mock(NotificationRepository.class),
            mock(ClaimPartyOrganisationRepository.class), mock(ClaimPartyContactDetailsRepository.class),
            submissionRepository, claimService, partyService, documentService, mock(DocumentImportService.class),
            new TenancyLicenceService(), addressMapper, mock(CaseLinkService.class), caseFlagService,
            postCodeCourtService, mock(LocationReferenceService.class), mock(SecurityContextService.class),
            mock(DefendantSupportEligibilityResolver.class), featureToggleService,
            new PrivateLandlordTenancyAnswersCleaner(),
            new RentSectionRoutingService(List.of(new AssuredTenancyRentSectionRoutingPolicy(),
                                                  new SecureFlexibleRentSectionRoutingPolicy(),
                                                  new IntroductoryDemotedOtherRentSectionRoutingPolicy(),
                                                  new RegulatedTenancyRentSectionRoutingPolicy())));
        underTest = new CitizenPossessionClaimSubmitService(
            pcsCaseService, pcsCaseRepository, partyService, caseFlagService, new CitizenClaimCaseMapper(),
            addressMapper, submissionRepository, feeService, paymentService, objectMapper);
    }

    private CitizenPossessionClaimSubmitService.SubmittedClaim submit(CitizenPossessionClaim claim) {
        return underTest.submit(pcsCaseEntity, claim, applicableAnswers.of(claim));
    }

    private static ClaimGroundService claimGroundService() {
        return new ClaimGroundService(new WalesSecureClaimGroundService(), new WalesStandardClaimGroundService(),
                                      new PrivateLandlordClaimGroundService());
    }

    @Test
    void shouldTreatABlankAnsweredCircumstancesPageAsNoInformationProvided() {
        CitizenPossessionClaim blank = CitizenPossessionClaimFixtures.completeClaim().toBuilder()
            .claimantCircumstances(ClaimantCircumstances.builder().claimantCircumstancesDetails("").build())
            .defendantCircumstances(DefendantCircumstances.builder().defendantCircumstancesInfo("").build())
            .defendantCircumstancesAnswered(VerticalYesNo.YES)
            .claimantCircumstancesAnswered(VerticalYesNo.YES)
            .build();

        submit(blank);

        verify(claimRepository).save(claimCaptor.capture());
        ClaimEntity claim = claimCaptor.getValue();
        assertThat(claim.getDefendantCircumstancesProvided()).isEqualTo(VerticalYesNo.NO);
        assertThat(claim.getDefendantCircumstances()).isNull();
        assertThat(claim.getClaimantCircumstancesProvided()).isEqualTo(VerticalYesNo.NO);
        assertThat(claim.getClaimantCircumstances()).isNull();
    }

    @Test
    void shouldMapTheClaimOntoTheExistingDomain() {
        submit(CitizenPossessionClaimFixtures.completeClaim());

        verify(claimRepository).save(claimCaptor.capture());
        ClaimEntity claim = claimCaptor.getValue();
        assertThat(claim.getClaimantType()).isEqualTo(ClaimantType.PRIVATE_LANDLORD);
        assertThat(claim.getAgainstTrespassers()).isEqualTo(VerticalYesNo.NO);
        assertThat(claim.getDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(claim.getLanguageUsed()).isEqualTo(LanguageUsed.ENGLISH);
        assertThat(claim.getAdditionalReasons()).isEqualTo("The tenant has refused access for repairs.");
        assertThat(claim.getDefendantCircumstances()).isEqualTo("The tenant has lost their job.");
        assertThat(claim.getUnderlesseeOrMortgagee()).isEqualTo(VerticalYesNo.NO);
        assertThat(claim.getAdditionalUnderlesseesOrMortgagees()).isNull();
        assertThat(claim.getGenAppExpected()).isEqualTo(VerticalYesNo.NO);
        assertThat(claim.getPcsCase()).isSameAs(pcsCaseEntity);

        assertThat(claim.getClaimGrounds())
            .extracting(ClaimGroundEntity::getCode, ClaimGroundEntity::getCategory, ClaimGroundEntity::getIsRentArrears)
            .containsExactlyInAnyOrder(
                tuple(
                    "GROUND_1A", ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_MANDATORY, false),
                tuple(
                    "GROUND_8", ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_MANDATORY, true),
                tuple(
                    "GROUND_10", ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_DISCRETIONARY, true),
                tuple(
                    "GROUND_14", ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_DISCRETIONARY, false)
            );
        assertThat(claim.getClaimGrounds())
            .filteredOn(ground -> ground.getCode().equals("GROUND_1A"))
            .singleElement()
            .extracting(ClaimGroundEntity::getReason)
            .isEqualTo("I am selling the property.");

        assertThat(claim.getRentArrears().getTotalRentArrears()).isEqualByComparingTo("5000.00");
        assertThat(claim.getRentArrears().getArrearsJudgmentWanted()).isEqualTo(VerticalYesNo.YES);
        assertThat(claim.getRentArrears().getRecoveryAttemptDetails()).isEqualTo("Sent three reminder letters.");

        NoticeOfPossessionEntity notice = claim.getNoticeOfPossession();
        assertThat(notice.getNoticeServed()).isEqualTo(YesOrNo.YES);
        assertThat(notice.getNoticeType()).isEqualTo("Notice seeking possession");
        assertThat(notice.getServingMethod()).isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST);
        assertThat(notice.getNoticeDate()).isEqualTo(LocalDate.of(2026, 8, 1));

        assertThat(claim.getStatementOfTruth().getCompletedBy()).isEqualTo(StatementOfTruthCompletedBy.CLAIMANT);
        assertThat(claim.getStatementOfTruth().getAccepted()).isEqualTo(YesOrNo.YES);
        assertThat(claim.getStatementOfTruth().getFullName()).isEqualTo("Jane Landlord");
    }

    @Test
    void shouldAddEachAdditionalClaimantAsAClaimantPartyAfterTheClaimant() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setHasAdditionalClaimants(VerticalYesNo.YES);
        claim.setAdditionalClaimants(List.of(
            additionalClaimant(AdditionalClaimantDetails.builder()
                                   .claimantType(AdditionalClaimantType.INDIVIDUAL)
                                   .firstName("Sam").lastName("Sharer")
                                   .emailAddress("sam@example.com")
                                   .contactByPhone(VerticalYesNo.YES).phoneNumber("07700900111")
                                   .contactByText(VerticalYesNo.YES)
                                   .build()),
            additionalClaimant(AdditionalClaimantDetails.builder()
                                   .claimantType(AdditionalClaimantType.ORGANISATION)
                                   .organisationName("Joint Lettings Ltd")
                                   .contactByPhone(VerticalYesNo.NO).contactByText(VerticalYesNo.NO)
                                   .build())));

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getClaimParties())
            .extracting(ClaimPartyEntity::getRole)
            .containsExactly(PartyRole.CLAIMANT, PartyRole.CLAIMANT, PartyRole.CLAIMANT,
                             PartyRole.DEFENDANT, PartyRole.DEFENDANT);
        List<PartyEntity> claimants = claimCaptor.getValue().getClaimParties().stream()
            .filter(party -> party.getRole() == PartyRole.CLAIMANT)
            .map(ClaimPartyEntity::getParty)
            .toList();
        assertThat(claimants.getFirst()).isSameAs(claimantStub);
        PartyEntity individual = claimants.get(1);
        assertThat(individual.getOrgName()).isNull();
        assertThat(individual.getFirstName()).isEqualTo("Sam");
        assertThat(individual.getNameKnown()).isEqualTo(VerticalYesNo.YES);
        assertThat(individual.getEmailAddress()).isEqualTo("sam@example.com");
        assertThat(individual.getPhoneNumber()).isEqualTo("07700900111");
        assertThat(individual.getTextMessageNumber()).isEqualTo("07700900111");
        assertThat(individual.getContactPreferences().getContactByText()).isEqualTo(VerticalYesNo.YES);
        PartyEntity organisation = claimants.get(2);
        assertThat(organisation.getOrgName()).isEqualTo("Joint Lettings Ltd");
        assertThat(organisation.getFirstName()).isNull();
        assertThat(pcsCaseEntity.getParties()).contains(individual, organisation);
    }

    @Test
    void shouldAddNoAdditionalClaimantPartiesWhenThereAreNoOtherClaimants() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setAdditionalClaimants(List.of(additionalClaimant(AdditionalClaimantDetails.builder().build())));

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getClaimParties())
            .extracting(ClaimPartyEntity::getRole)
            .containsOnlyOnce(PartyRole.CLAIMANT);
    }

    @Test
    void shouldFileAnExcludedTenancyGroundsAsLegalRepClaimsDo() {
        CitizenPossessionClaim claim = excludedClaim();
        claim.getGrounds().setHasExcludedGrounds(VerticalYesNo.YES);
        claim.getGrounds().setExcludedGrounds(Set.of(
            IntroductoryDemotedOrOtherGrounds.RENT_ARREARS, IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL,
            IntroductoryDemotedOrOtherGrounds.OTHER));
        claim.getGrounds().setExcludedOtherGroundDetails("Unlicensed occupier");
        claim.getGrounds().setExcludedReason("The occupier is a lodger");

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        ClaimEntity saved = claimCaptor.getValue();
        assertThat(saved.getDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(saved.getClaimGrounds())
            .extracting(ClaimGroundEntity::getCode, ClaimGroundEntity::getCategory,
                        ClaimGroundEntity::getIsRentArrears, ClaimGroundEntity::getReason,
                        ClaimGroundEntity::getDescription)
            .containsExactlyInAnyOrder(
                tuple("RENT_ARREARS", ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, true, null, null),
                tuple("ANTI_SOCIAL", ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, false, null, null),
                tuple("OTHER", ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, false,
                      "The occupier is a lodger", "Unlicensed occupier"));
    }

    @Test
    void shouldKeepTheExcludedReasonOnOneGroundWhenNoAbsoluteOrOtherGroundIsChosen() {
        CitizenPossessionClaim claim = excludedClaim();
        claim.getGrounds().setHasExcludedGrounds(VerticalYesNo.YES);
        claim.getGrounds().setExcludedGrounds(Set.of(
            IntroductoryDemotedOrOtherGrounds.RENT_ARREARS, IntroductoryDemotedOrOtherGrounds.BREACH_OF_THE_TENANCY,
            IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL));
        claim.getGrounds().setExcludedReason("The occupier is a lodger");

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getClaimGrounds())
            .filteredOn(ground -> ground.getReason() != null)
            .singleElement()
            .extracting(ClaimGroundEntity::getCode)
            .isEqualTo("ANTI_SOCIAL");
    }

    @Test
    void shouldKeepTheReasonOnRentArrearsWhenItIsTheOnlyExcludedGround() {
        CitizenPossessionClaim claim = excludedClaim();
        claim.getGrounds().setHasExcludedGrounds(VerticalYesNo.YES);
        claim.getGrounds().setExcludedGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS));
        claim.getGrounds().setExcludedReason("Unpaid rent");

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getClaimGrounds())
            .singleElement()
            .extracting(ClaimGroundEntity::getReason)
            .isEqualTo("Unpaid rent");
    }

    @Test
    void shouldFileNoGroundsOnAnExcludedTenancyWithTheReason() {
        CitizenPossessionClaim claim = excludedClaim();
        claim.getGrounds().setHasExcludedGrounds(VerticalYesNo.NO);
        claim.getGrounds().setExcludedReason("Lodger of the landlord");

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        ClaimEntity saved = claimCaptor.getValue();
        assertThat(saved.getDueToRentArrears()).isEqualTo(YesOrNo.NO);
        assertThat(saved.getClaimGrounds())
            .singleElement()
            .satisfies(ground -> {
                assertThat(ground.getCategory())
                    .isEqualTo(ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER_NO_GROUNDS);
                assertThat(ground.getCode()).isEqualTo("NO_GROUNDS");
                assertThat(ground.getReason()).isEqualTo("Lodger of the landlord");
            });
    }

    @Test
    void shouldRecordThePcqIdAndSaveTheSupportFlagsOnTheClaimant() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        Flags flags = Flags.builder().partyName("Jane Landlord").roleOnCase("Claimant").details(List.of()).build();
        claim.setPcqId("pcq-123");
        claim.setSupportFlags(flags);

        submit(claim);

        assertThat(claimantStub.getPcqId()).isEqualTo("pcq-123");
        verify(caseFlagService).saveReasonableAdjustmentFlags(claimantStub, flags, CASE_REFERENCE);
    }

    private static ListValue<AdditionalClaimantDetails> additionalClaimant(AdditionalClaimantDetails value) {
        return ListValue.<AdditionalClaimantDetails>builder().id(UUID.randomUUID().toString())
            .value(value).build();
    }

    private static CitizenPossessionClaim excludedClaim() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getTenancyLicenceDetails()
            .setPrivateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.EXCLUDED_TENANCY);
        return claim;
    }

    @Test
    void shouldLeaveOutAnEmptyWalesGroundAsTheValidatorDoes() {
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.WALES);
        CitizenPossessionClaim walesClaim = CitizenPossessionClaimFixtures.completeWalesClaim();
        walesClaim.getGrounds().setWalesDiscretionaryGrounds(
            new HashSet<>(Arrays.asList(null, DiscretionaryGroundWales.RENT_ARREARS_S157)));
        walesClaim.getGrounds().setWalesMandatoryGrounds(new HashSet<>(Arrays.asList((MandatoryGroundWales) null)));

        submit(walesClaim);

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getClaimGrounds())
            .extracting(ClaimGroundEntity::getCode)
            .contains("RENT_ARREARS_S157")
            .doesNotContainNull();
    }

    @Test
    void shouldMapTheWalesGroundsAsTheLegalRepClaimDoes() {
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.WALES);

        submit(CitizenPossessionClaimFixtures.completeWalesClaim());

        verify(claimRepository).save(claimCaptor.capture());
        ClaimEntity claim = claimCaptor.getValue();
        assertThat(claim.getDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(claim.getClaimGrounds())
            .extracting(ClaimGroundEntity::getCode, ClaimGroundEntity::getCategory, ClaimGroundEntity::getReason,
                        ClaimGroundEntity::getIsRentArrears)
            .containsExactlyInAnyOrder(
                tuple("RENT_ARREARS_S157", ClaimGroundCategory.WALES_STANDARD_OTHER_DISCRETIONARY, null, true),
                tuple("ESTATE_MANAGEMENT_GROUNDS_S160", ClaimGroundCategory.WALES_STANDARD_OTHER_DISCRETIONARY, null,
                      false),
                tuple("BUILDING_WORKS", ClaimGroundCategory.WALES_STANDARD_OTHER_ESTATE_MANAGEMENT,
                      "Building works planned", false),
                tuple("RESERVE_SUCCESSORS", ClaimGroundCategory.WALES_STANDARD_OTHER_ESTATE_MANAGEMENT,
                      "A reserve successor", false),
                tuple("LANDLORD_BREAK_CLAUSE_S199", ClaimGroundCategory.WALES_STANDARD_OTHER_MANDATORY,
                      "Break clause used", false),
                tuple("OTHER", ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_OTHER, null, false));
        assertThat(claim.getClaimGrounds())
            .filteredOn(ground -> ground.getCode().equals("OTHER"))
            .singleElement()
            .extracting(ClaimGroundEntity::getDescription)
            .isEqualTo("Another reason");
    }

    @Test
    void shouldFileTheGroundsOfASecureContractUnderTheSecureContractCategoriesAndCodes() {
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.WALES);

        submit(CitizenPossessionClaimFixtures.completeWalesSecureContractClaim());

        verify(claimRepository).save(claimCaptor.capture());
        ClaimEntity claim = claimCaptor.getValue();
        assertThat(claim.getDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(claim.getClaimGrounds())
            .extracting(ClaimGroundEntity::getCode, ClaimGroundEntity::getCategory, ClaimGroundEntity::getReason,
                        ClaimGroundEntity::getIsRentArrears)
            .containsExactlyInAnyOrder(
                tuple("RENT_ARREARS_S157", WALES_SECURE_DISCRETIONARY, null, true),
                tuple("ANTISOCIAL_BEHAVIOUR_S157", WALES_SECURE_DISCRETIONARY, "Noise every night", false),
                tuple("OTHER_BREACH_OF_CONTRACT_S157", WALES_SECURE_DISCRETIONARY, "Kept a dog", false),
                tuple("ESTATE_MANAGEMENT_GROUNDS_S160", WALES_SECURE_DISCRETIONARY, null, false),
                tuple("BUILDING_WORKS", WALES_SECURE_ESTATE_MANAGEMENT, "Reason for BUILDING_WORKS", false),
                tuple("REDEVELOPMENT_SCHEMES", WALES_SECURE_ESTATE_MANAGEMENT, "Reason for REDEVELOPMENT_SCHEMES",
                      false),
                tuple("CHARITIES", WALES_SECURE_ESTATE_MANAGEMENT, "Reason for CHARITIES", false),
                tuple("DISABLED_SUITABLE_DWELLING", WALES_SECURE_ESTATE_MANAGEMENT,
                      "Reason for DISABLED_SUITABLE_DWELLING", false),
                tuple("HOUSING_ASSOCIATIONS_AND_TRUSTS", WALES_SECURE_ESTATE_MANAGEMENT,
                      "Reason for HOUSING_ASSOCIATIONS_AND_TRUSTS", false),
                tuple("SPECIAL_NEEDS_DWELLINGS", WALES_SECURE_ESTATE_MANAGEMENT,
                      "Reason for SPECIAL_NEEDS_DWELLINGS", false),
                tuple("RESERVE_SUCCESSORS", WALES_SECURE_ESTATE_MANAGEMENT, "Reason for RESERVE_SUCCESSORS", false),
                tuple("JOINT_CONTRACT_HOLDERS", WALES_SECURE_ESTATE_MANAGEMENT, "Reason for JOINT_CONTRACT_HOLDERS",
                      false),
                tuple("OTHER_ESTATE_MANAGEMENT_REASONS", WALES_SECURE_ESTATE_MANAGEMENT,
                      "Reason for OTHER_ESTATE_MANAGEMENT_REASONS", false),
                tuple("FAILURE_TO_GIVE_UP_POSSESSION_S170", WALES_SECURE_MANDATORY,
                      "Reason for FAILURE_TO_GIVE_UP_POSSESSION_S170", false),
                tuple("LANDLORD_NOTICE_S186", WALES_SECURE_MANDATORY, "Reason for LANDLORD_NOTICE_FT_END_S186", false),
                tuple("FAILURE_TO_GIVE_UP_POSSESSION_S191", WALES_SECURE_MANDATORY,
                      "Reason for FAIL_TO_GIVE_UP_BREAK_NOTICE_S191", false),
                tuple("LANDLORD_NOTICE_S199", WALES_SECURE_MANDATORY, "Reason for LANDLORD_BREAK_CLAUSE_S199", false));
    }

    @Test
    void shouldFileTheGroundsOfASecureContractAsTheLegalRepSecureContractClaimDoes() {
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.WALES);

        submit(CitizenPossessionClaimFixtures.completeWalesSecureContractClaim());

        PCSCase legalRepCase = PCSCase.builder()
            .secureContractGroundsForPossessionWales(SecureContractGroundsForPossessionWales.builder()
                .discretionaryGrounds(EnumSet.allOf(SecureContractDiscretionaryGroundsWales.class))
                .estateManagementGrounds(EnumSet.allOf(EstateManagementGroundsWales.class))
                .mandatoryGrounds(EnumSet.allOf(SecureContractMandatoryGroundsWales.class))
                .build())
            .groundsReasonsWales(GroundsReasonsWales.builder().build())
            .build();
        List<ClaimGroundEntity> legalRepGrounds = new WalesSecureClaimGroundService()
            .createClaimGroundEntities(legalRepCase);

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getClaimGrounds())
            .extracting(ClaimGroundEntity::getCategory, ClaimGroundEntity::getCode, ClaimGroundEntity::getIsRentArrears)
            .containsExactlyInAnyOrderElementsOf(legalRepGrounds.stream()
                .map(ground -> tuple(ground.getCategory(), ground.getCode(), ground.getIsRentArrears()))
                .toList());
    }

    @Test
    void shouldFileTheGroundsOfAnOtherTenancyAsTheLegalRepOtherTenancyClaimDoes() {
        submit(CitizenPossessionClaimFixtures.completeOtherTenancyClaim());

        verify(claimRepository).save(claimCaptor.capture());
        ClaimEntity claim = claimCaptor.getValue();
        assertThat(claim.getDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(claim.getClaimGrounds())
            .extracting(ClaimGroundEntity::getCode, ClaimGroundEntity::getCategory, ClaimGroundEntity::getReason,
                        ClaimGroundEntity::getDescription, ClaimGroundEntity::getIsRentArrears)
            .containsExactlyInAnyOrder(
                tuple("RENT_ARREARS", ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, null, null, true),
                tuple("ANTI_SOCIAL", ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "Noise every night", null,
                      false),
                tuple("ABSOLUTE_GROUNDS", ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "Serious offence", null,
                      false));
        assertThat(pcsCaseEntity.getTenancyLicence().getType()).isEqualTo(CombinedLicenceType.OTHER);
        assertThat(pcsCaseEntity.getTenancyLicence().getOtherTypeDetails()).isEqualTo("Company let");
    }

    @Test
    void shouldFileTheGroundsOfAnOtherOccupationContractInWalesAsAnOtherTenancyInEngland() {
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.WALES);
        CitizenPossessionClaim walesOther = CitizenPossessionClaimFixtures.completeWalesOtherContractClaim();
        walesOther.getGrounds().setOtherTenancyGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.OTHER));
        walesOther.getGrounds().setOtherTenancyGroundReasons(List.of(
            CitizenPossessionClaimFixtures.otherTenancyReason(IntroductoryDemotedOrOtherGrounds.OTHER, "Subletting")));

        submit(walesOther);

        verify(claimRepository).save(claimCaptor.capture());
        ClaimEntity claim = claimCaptor.getValue();
        assertThat(claim.getDueToRentArrears()).isEqualTo(YesOrNo.NO);
        assertThat(claim.getClaimGrounds())
            .extracting(ClaimGroundEntity::getCode, ClaimGroundEntity::getCategory, ClaimGroundEntity::getReason)
            .containsExactly(tuple("OTHER", ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "Subletting"));
        assertThat(claim.getRentArrears()).isNull();
    }

    @Test
    void shouldFileTheRegulatedTenancyGroundsWithGroundOneForRentArrearsWhenRentIsOwed() {
        submit(CitizenPossessionClaimFixtures.completeRegulatedClaim());

        verify(claimRepository).save(claimCaptor.capture());
        ClaimEntity claim = claimCaptor.getValue();
        assertThat(claim.getDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(claim.getClaimGrounds())
            .extracting(ClaimGroundEntity::getCode, ClaimGroundEntity::getCategory, ClaimGroundEntity::getReason,
                        ClaimGroundEntity::getIsRentArrears)
            .containsExactlyInAnyOrder(
                tuple("REGULATED_GROUND_13", ClaimGroundCategory.PRIVATE_LANDLORD_REGULATED_MANDATORY,
                      "Let as a holiday home", false),
                tuple("REGULATED_GROUND_1", ClaimGroundCategory.PRIVATE_LANDLORD_REGULATED_DISCRETIONARY,
                      "Rent unpaid since March", true),
                tuple("OTHER", ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_OTHER, null, false));
        assertThat(claim.getClaimGrounds())
            .filteredOn(ground -> ground.getCode().equals("OTHER"))
            .singleElement()
            .extracting(ClaimGroundEntity::getDescription)
            .isEqualTo("Another reason");
        TenancyLicenceEntity tenancy = pcsCaseEntity.getTenancyLicence();
        assertThat(tenancy.getType()).isEqualTo(CombinedLicenceType.REGULATED_TENANCY);
        assertThat(tenancy.getOtherTypeDetails()).isNull();
        assertThat(tenancy.getRentAmount()).isEqualByComparingTo("1250.00");
    }

    @Test
    void shouldFileRegulatedGroundOneWithoutRentArrearsWhenNoRentIsOwed() {
        CitizenPossessionClaim regulated = CitizenPossessionClaimFixtures.completeRegulatedClaim();
        regulated.getGrounds().setHasRentArrearsGrounds(VerticalYesNo.NO);

        submit(regulated);

        verify(claimRepository).save(claimCaptor.capture());
        ClaimEntity claim = claimCaptor.getValue();
        assertThat(claim.getDueToRentArrears()).isEqualTo(YesOrNo.NO);
        assertThat(claim.getClaimGrounds())
            .filteredOn(ground -> ground.getCode().equals("REGULATED_GROUND_1"))
            .singleElement()
            .extracting(ClaimGroundEntity::getIsRentArrears)
            .isEqualTo(false);
        assertThat(pcsCaseEntity.getTenancyLicence().getRentAmount()).isNull();
    }

    @Test
    void shouldMapTheRequiredDocumentsOfAPropertyInWalesAsTheLegalRepClaimDoes() {
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.WALES);

        submit(CitizenPossessionClaimFixtures.completeWalesClaim());

        verify(claimRepository).save(claimCaptor.capture());
        ClaimEntity claim = claimCaptor.getValue();
        assertThat(claim.getEnergyPerformanceCertificateProvided()).isEqualTo(VerticalYesNo.YES);
        assertThat(claim.getNoEnergyPerformanceCertificateReason()).isNull();
        assertThat(claim.getGasSafetyReportProvided()).isEqualTo(VerticalYesNo.NO);
        assertThat(claim.getNoGasSafetyReportReason()).isEqualTo("The property has no gas supply");
        assertThat(claim.getElectricalInstallationConditionProvided()).isEqualTo(VerticalYesNo.YES);
        verify(documentService).createAllDocuments(documentCaseCaptor.capture(), any(PcsCaseEntity.class));
        WalesDocuments documents = documentCaseCaptor.getValue().getRequiredDocumentsWales();
        assertThat(documents.getEnergyPerformance()).hasSize(1);
        assertThat(documents.getGasSafetyReport()).isNull();
        assertThat(documents.getElectricalInstallation()).hasSize(1);
    }

    @Test
    void shouldNotMapRequiredDocumentsForAPropertyInEngland() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setTenancy(new CitizenClaimTenancy());
        claim.getTenancy().setHasGasSafetyReport(VerticalYesNo.YES);

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getGasSafetyReportProvided()).isNull();
        verify(documentService).createAllDocuments(documentCaseCaptor.capture(), any(PcsCaseEntity.class));
        assertThat(documentCaseCaptor.getValue().getRequiredDocumentsWales()).isNull();
    }

    @Test
    void shouldFileTheOtherGroundUnderItsOwnCategoryWithItsDetails() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setOtherGrounds(Set.of(PrivateLandlordAssuredGround.OTHER));
        claim.getGrounds().setOtherGroundsDetails("The tenant sublet without consent.");

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getClaimGrounds())
            .filteredOn(ground -> ground.getCode().equals("OTHER"))
            .singleElement()
            .satisfies(ground -> {
                assertThat(ground.getCategory()).isEqualTo(ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_OTHER);
                assertThat(ground.getDescription()).isEqualTo("The tenant sublet without consent.");
                assertThat(ground.getIsRentArrears()).isFalse();
            });
    }

    @Test
    void shouldRecordTheDescriptionOfAnOtherNoticeType() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getNoticeServedDetails().setNoticeType(NoticeType.OTHER);
        claim.getNoticeServedDetails().setOtherNoticeTypeDetails("Section 8 notice (old form)");

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getNoticeOfPossession().getNoticeType())
            .isEqualTo("Section 8 notice (old form)");
    }

    @Test
    void shouldReportPaymentsApiFailuresAsPaymentUnavailable() {
        FeignException paymentsDown = mock(FeignException.class);
        when(paymentService.createServiceRequest(any())).thenThrow(paymentsDown);

        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        assertThatThrownBy(() -> submit(claim))
            .isInstanceOf(CitizenClaimPaymentUnavailableException.class)
            .hasCause(paymentsDown);
    }

    @Test
    void shouldReportADatabaseFailureWhileRecordingThePaymentAsPaymentUnavailable() {
        DataIntegrityViolationException dbError = new DataIntegrityViolationException("fee_payment insert failed");
        when(paymentService.createServiceRequest(any())).thenThrow(dbError);

        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        assertThatThrownBy(() -> submit(claim))
            .isInstanceOf(CitizenClaimPaymentUnavailableException.class)
            .hasCause(dbError);
    }

    @Test
    void shouldReportASystemUserTokenFailureAsPaymentUnavailable() {
        IdamException idamDown = new IdamException("Unable to get access token response");
        when(paymentService.createServiceRequest(any())).thenThrow(idamDown);

        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        assertThatThrownBy(() -> submit(claim))
            .isInstanceOf(CitizenClaimPaymentUnavailableException.class)
            .hasCause(idamDown);
    }

    @Test
    void shouldReportAServiceRequestWithNoReferenceAsPaymentUnavailable() {
        when(paymentService.createServiceRequest(any())).thenReturn(new PaymentServiceResponse());

        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        assertThatThrownBy(() -> submit(claim)).isInstanceOf(CitizenClaimPaymentUnavailableException.class);
    }

    @Test
    void shouldNotReportAProgrammingErrorAsPaymentUnavailable() {
        IllegalArgumentException bug = new IllegalArgumentException("bad fee");
        when(paymentService.createServiceRequest(any())).thenThrow(bug);

        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        assertThatThrownBy(() -> submit(claim)).isSameAs(bug);
    }

    @Test
    void shouldFailOnAClaimWriteErrorBeforeCallingPayments() {
        DataIntegrityViolationException dbError = new DataIntegrityViolationException("claim insert failed");
        doThrow(dbError).when(pcsCaseRepository).flush();

        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        assertThatThrownBy(() -> submit(claim)).isSameAs(dbError);
        verifyNoInteractions(paymentService);
    }

    @Test
    void shouldFlushTheClaimBeforeCallingPayments() {
        submit(CitizenPossessionClaimFixtures.completeClaim());

        InOrder inOrder = inOrder(pcsCaseRepository, paymentService);
        inOrder.verify(pcsCaseRepository).flush();
        inOrder.verify(paymentService).createServiceRequest(any());
    }

    @Test
    void shouldReportAFeesRegisterOutageAsPaymentUnavailable() {
        FeeNotFoundException feesDown = new FeeNotFoundException("Unable to retrieve fee", mock(FeignException.class));
        when(feeService.getFee(FeeType.CASE_ISSUE_FEE)).thenThrow(feesDown);

        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        assertThatThrownBy(() -> submit(claim))
            .isInstanceOf(CitizenClaimPaymentUnavailableException.class)
            .hasCause(feesDown);
        verifyNoInteractions(paymentService);
    }

    @Test
    void shouldNameAnIndividualClaimantByTheirNamesAsALegalRepresentativesClientIs() {
        submit(CitizenPossessionClaimFixtures.completeClaim());

        assertThat(claimantStub.getOrgName()).isNull();
        assertThat(claimantStub.getFirstName()).isEqualTo("Jane");
        assertThat(claimantStub.getLastName()).isEqualTo("Landlord");
    }

    @Test
    void shouldNameAnOrganisationClaimantByItsName() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setClientClaimantType(ClientClaimantType.ORGANISATION);
        claim.getClaimant().setOrganisationName("Landlord Lettings Ltd");

        submit(claim);

        assertThat(claimantStub.getOrgName()).isEqualTo("Landlord Lettings Ltd");
        assertThat(claimantStub.getFirstName()).isNull();
    }

    @Test
    void shouldWriteNoReasonForAGroundThatIsNeverAskedForOne() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        List<ListValue<CitizenClaimGroundReason>> reasons = new ArrayList<>(claim.getGrounds().getGroundReasons());
        reasons.add(ListValue.<CitizenClaimGroundReason>builder()
                        .value(CitizenClaimGroundReason.builder()
                                   .ground(PrivateLandlordAssuredGround.GROUND_8)
                                   .reason("x".repeat(600))
                                   .build())
                        .build());
        claim.getGrounds().setGroundReasons(reasons);

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getClaimGrounds())
            .filteredOn(ground -> ground.getCode().equals("GROUND_8"))
            .singleElement()
            .extracting(ClaimGroundEntity::getReason)
            .isNull();
    }

    @Test
    void shouldTextThePhoneNumberWhenNoTextNumberIsGiven() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setContactByText(VerticalYesNo.YES);
        claim.getClaimant().setTextMessageNumber(null);

        submit(claim);

        assertThat(claimantStub.getTextMessageNumber()).isEqualTo("07700900000");
        assertThat(claimantStub.getPhoneNumberProvided()).isEqualTo(VerticalYesNo.YES);
        assertThat(claimantStub.getPhoneNumber()).isEqualTo("07700900000");
    }

    @Test
    void shouldNotTextALeftoverPhoneNumberWhenTheClaimantSaidNoToCalls() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setContactByPhone(VerticalYesNo.NO);
        claim.getClaimant().setContactByText(VerticalYesNo.YES);
        claim.getClaimant().setTextMessageNumber("07700900111");

        submit(claim);

        assertThat(claimantStub.getTextMessageNumber()).isEqualTo("07700900111");
        assertThat(claimantStub.getPhoneNumber()).isNull();
    }

    @Test
    void shouldRecordEmailUpdatesForAnAddressOtherThanTheAccountEmail() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getClaimant().setContactByEmail(VerticalYesNo.NO);
        claim.getClaimant().setEmailAddress("other@example.com");

        submit(claim);

        assertThat(claimantStub.getEmailAddress()).isEqualTo("other@example.com");
        assertThat(claimantStub.getContactPreferences().getContactByEmail()).isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldStoreTheClaimantAddressThroughThePartyService() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();

        submit(claim);

        verify(addressMapper).toAddressEntityAndNormalise(claim.getClaimant().getAddress());
    }

    @Test
    void shouldMapOnlyTheFirstDefendantUnlessAdditionalDefendantsIsYes() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setAdditionalDefendants(VerticalYesNo.NO);

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getClaimParties())
            .extracting(ClaimPartyEntity::getRole)
            .containsExactly(PartyRole.CLAIMANT, PartyRole.DEFENDANT);
    }

    @Test
    void shouldRecordThatThereIsNoUnderlesseeAndAddNoUnderlesseeParty() {
        submit(CitizenPossessionClaimFixtures.completeClaim());

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getUnderlesseeOrMortgagee()).isEqualTo(VerticalYesNo.NO);
        assertThat(claimCaptor.getValue().getClaimParties())
            .extracting(ClaimPartyEntity::getRole)
            .doesNotContain(PartyRole.UNDERLESSEE_OR_MORTGAGEE);
    }

    @Test
    void shouldIgnoreGroundsListsTheCitizenSaidNoTo() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setHasOtherGrounds(VerticalYesNo.NO);

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getClaimGrounds())
            .extracting(ClaimGroundEntity::getCode)
            .containsExactlyInAnyOrder("GROUND_8", "GROUND_10");
    }

    @Test
    void shouldUseOnlyTheRentEvidenceTheProofTypeNames() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setProofType(CitizenClaimRentProofType.UPLOAD_STATEMENT);
        claim.getRentArrears().setRentStatementDocuments(claim.getTenancyLicenceDetails().getTenancyLicenceDocuments());

        submit(claim);

        verify(documentService).createAllDocuments(documentCaseCaptor.capture(), any(PcsCaseEntity.class));
        assertThat(documentCaseCaptor.getValue().getRentArrears().getStatementDocuments()).hasSize(1);
    }

    @Test
    void shouldKeepTheOriginalDocumentNamesInTheSubmittedAnswers() {
        when(documentService.createAllDocuments(any(PCSCase.class), any())).thenAnswer(invocation -> {
            PCSCase documentCase = invocation.getArgument(0);
            documentCase.getTenancyLicenceDetails().getTenancyLicenceDocuments()
                .forEach(item -> item.getValue().setFilename("tenancy - Claimant 1.pdf"));
            return List.of();
        });
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();

        submit(claim);

        verify(submissionRepository).save(submissionCaptor.capture());
        assertThat(submissionCaptor.getValue().getSubmittedClaim())
            .contains("tenancy.pdf")
            .doesNotContain("Claimant 1");
        assertThat(claim.getTenancyLicenceDetails().getTenancyLicenceDocuments().getFirst().getValue().getFilename())
            .isEqualTo("tenancy.pdf");
    }

    @Test
    void shouldLeaveTheConfirmedSectionsOutOfTheSubmittedAnswers() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setConfirmedSections(Set.of(CitizenClaimSection.CLAIMANT, CitizenClaimSection.TENANCY));

        submit(claim);

        verify(submissionRepository).save(submissionCaptor.capture());
        assertThat(submissionCaptor.getValue().getSubmittedClaim())
            .doesNotContain("confirmedSections")
            .doesNotContain("claimant-cya");
    }

    @Test
    void shouldLeaveSaveForLaterOutOfTheSubmittedAnswers() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setSaveForLater(VerticalYesNo.YES);

        submit(claim);

        verify(submissionRepository).save(submissionCaptor.capture());
        assertThat(submissionCaptor.getValue().getSubmittedClaim()).doesNotContain("saveForLater");
    }

    @Test
    void shouldWriteNoRentArrearsDetailsWithoutARentArrearsGround() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getGrounds().setRentArrearsGrounds(null);
        claim.getGrounds().setHasRentArrearsGrounds(VerticalYesNo.NO);

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getRentArrears()).isNull();
        assertThat(claimCaptor.getValue().getDueToRentArrears()).isEqualTo(YesOrNo.NO);
        assertThat(pcsCaseEntity.getTenancyLicence().getRentAmount()).isNull();
        assertThat(pcsCaseEntity.getTenancyLicence().getRentFrequency()).isNull();
        verify(documentService).createAllDocuments(documentCaseCaptor.capture(), any(PcsCaseEntity.class));
        assertThat(documentCaseCaptor.getValue().getRentArrears().getStatementDocuments()).isNull();

        verify(submissionRepository).save(submissionCaptor.capture());
        assertThat(submissionCaptor.getValue().getSubmittedClaim()).contains("rentHistoryTable");
    }

    @Test
    void shouldWriteNoNoticeDetailsWhenNoticeWasNotServed() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setNoticeServed(YesOrNo.NO);

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        NoticeOfPossessionEntity notice = claimCaptor.getValue().getNoticeOfPossession();
        assertThat(notice.getNoticeServed()).isEqualTo(YesOrNo.NO);
        assertThat(notice.getNoticeType()).isNull();
        assertThat(notice.getServingMethod()).isNull();
        assertThat(notice.getNoticeDate()).isNull();
        verify(documentService).createAllDocuments(documentCaseCaptor.capture(), any(PcsCaseEntity.class));
        assertThat(documentCaseCaptor.getValue().getNoticeServedDetails()).isNull();

        verify(submissionRepository).save(submissionCaptor.capture());
        assertThat(submissionCaptor.getValue().getSubmittedClaim()).contains("tom.tenant@example.com");
    }

    @Test
    void shouldPopulateTheCitizenClaimantAndAddDefendants() {
        submit(CitizenPossessionClaimFixtures.completeClaim());

        assertThat(claimantStub.getFirstName()).isEqualTo("Jane");
        assertThat(claimantStub.getLastName()).isEqualTo("Landlord");
        assertThat(claimantStub.getEmailAddress()).isEqualTo("jane.landlord@example.com");
        assertThat(claimantStub.getPhoneNumber()).isEqualTo("07700900000");
        assertThat(claimantStub.getContactPreferences().getContactByEmail()).isEqualTo(VerticalYesNo.YES);
        assertThat(claimantStub.getOrganisationId()).isNull();

        verify(claimRepository).save(claimCaptor.capture());
        List<ClaimPartyEntity> claimParties = claimCaptor.getValue().getClaimParties();
        assertThat(claimParties).extracting(ClaimPartyEntity::getRole).containsExactly(
            PartyRole.CLAIMANT, PartyRole.DEFENDANT, PartyRole.DEFENDANT);

        PartyEntity firstDefendant = claimParties.get(1).getParty();
        assertThat(firstDefendant.getFirstName()).isEqualTo("Tom");
        assertThat(firstDefendant.getAddressSameAsProperty()).isEqualTo(VerticalYesNo.YES);
        PartyEntity secondDefendant = claimParties.get(2).getParty();
        assertThat(secondDefendant.getNameKnown()).isEqualTo(VerticalYesNo.NO);
        assertThat(secondDefendant.getAddress()).isNotNull();
        verify(addressMapper).toAddressEntityAndNormalise(
            CitizenPossessionClaimFixtures.completeClaim().getDefendants().get(1).getValue()
                .getCorrespondenceAddress());
    }

    @Test
    void shouldMapTheTenancyAndRent() {
        submit(CitizenPossessionClaimFixtures.completeClaim());

        TenancyLicenceEntity tenancy = pcsCaseEntity.getTenancyLicence();
        assertThat(tenancy.getType()).isEqualTo(CombinedLicenceType.ASSURED_TENANCY);
        assertThat(tenancy.getStartDate()).isEqualTo(LocalDate.of(2023, 4, 1));
        assertThat(tenancy.getRentAmount()).isEqualByComparingTo("1250.00");
        assertThat(tenancy.getRentFrequency()).isEqualTo(RentPaymentFrequency.MONTHLY);
        assertThat(tenancy.getRentPerDay()).isEqualByComparingTo("41.06");
        verify(pcsCaseRepository).save(pcsCaseEntity);
    }

    @Test
    void shouldLeaveTheDailyRentUnsetWhenTheRentFrequencyIsOther() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.OTHER);
        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        claim.getRentArrears().setRentDueWeekday(CitizenClaimWeekday.MONDAY);

        submit(claim);

        TenancyLicenceEntity tenancy = pcsCaseEntity.getTenancyLicence();
        assertThat(tenancy.getRentAmount()).isEqualByComparingTo("1250.00");
        assertThat(tenancy.getOtherRentFrequency()).isEqualTo("Fixed intervals");
        assertThat(tenancy.getRentPerDay()).isNull();
    }

    @ParameterizedTest
    @CsvSource({
        "2, WEEKS, 1250.00, Every 2 weeks, 89.29",
        "1, MONTHS, 1250.00, Every month, 41.06",
        "3, MONTHS, 1250.00, Every 3 months, 13.69",
        "10, DAYS, 1250.00, Every 10 days, 125.00",
        "1, YEARS, 3650.00, Every year, 10.00"
    })
    void shouldDescribeAndPriceRentPaidAtFixedIntervals(int count, CitizenClaimRentIntervalUnit unit,
                                                         String rent, String description, String perDay) {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentAmount(new BigDecimal(rent));
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.OTHER);
        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        claim.getRentArrears().setRentIntervalCount(count);
        claim.getRentArrears().setRentIntervalUnit(unit);

        submit(claim);

        TenancyLicenceEntity tenancy = pcsCaseEntity.getTenancyLicence();
        assertThat(tenancy.getOtherRentFrequency()).isEqualTo(description);
        assertThat(tenancy.getRentPerDay()).isEqualByComparingTo(perDay);
    }

    @Test
    void shouldLabelAnInformalRentPaymentPatternOnTheTenancy() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.OTHER);
        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.INFORMAL);

        submit(claim);

        assertThat(pcsCaseEntity.getTenancyLicence().getOtherRentFrequency()).isEqualTo("Informal arrangement");
    }

    @ParameterizedTest
    @CsvSource({"REGULATED_TENANCY, REGULATED_TENANCY", "EXCLUDED_TENANCY, EXCLUDED_TENANCY"})
    void shouldRecordExcludedAndRegulatedTenanciesAsTheirOwnTypes(PrivateLandlordTenancyLicenceType tenancyType,
                                                                  CombinedLicenceType expectedType) {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getTenancyLicenceDetails().setPrivateLandlordTypeOfTenancyLicence(tenancyType);
        claim.getTenancyLicenceDetails().setDetailsOfOtherTypeOfTenancyLicence("Not asked for this type");

        submit(claim);

        assertThat(pcsCaseEntity.getTenancyLicence().getType()).isEqualTo(expectedType);
        assertThat(pcsCaseEntity.getTenancyLicence().getOtherTypeDetails()).isNull();
    }

    @Test
    void shouldKeepTheGroundsOfAnExcludedTenancyAsTheyWereFiledWhenItWasHeldAsOther() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getTenancyLicenceDetails()
            .setPrivateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.EXCLUDED_TENANCY);
        claim.getGrounds().setHasExcludedGrounds(VerticalYesNo.YES);
        claim.getGrounds().setExcludedGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS,
                                                     IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS));
        claim.getGrounds().setExcludedReason("The occupier is a lodger");

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getClaimGrounds())
            .extracting(ClaimGroundEntity::getCategory, ClaimGroundEntity::getCode, ClaimGroundEntity::getReason,
                        ClaimGroundEntity::getIsRentArrears)
            .containsExactlyInAnyOrder(
                tuple(ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "RENT_ARREARS", null, true),
                tuple(ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "ABSOLUTE_GROUNDS",
                      "The occupier is a lodger", false));
    }

    @ParameterizedTest
    @CsvSource({"STANDARD_CONTRACT, STANDARD_CONTRACT,", "SECURE_CONTRACT, SECURE_CONTRACT,",
        "OTHER, OTHER, Supported standard contract"})
    void shouldMapTheOccupationContractOfAPropertyInWalesAsTheLegalRepClaimDoes(
        OccupationLicenceTypeWales contractType, CombinedLicenceType expectedType, String expectedDetails) {
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.WALES);
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesClaim();
        claim.getOccupationLicenceDetailsWales().setOccupationLicenceTypeWales(contractType);
        claim.getOccupationLicenceDetailsWales().setOtherLicenceTypeDetails("Supported standard contract");

        submit(claim);

        TenancyLicenceEntity tenancy = pcsCaseEntity.getTenancyLicence();
        assertThat(tenancy.getType()).isEqualTo(expectedType);
        assertThat(tenancy.getOtherTypeDetails()).isEqualTo(expectedDetails);
        assertThat(tenancy.getStartDate()).isEqualTo(LocalDate.of(2023, 4, 1));
        assertThat(tenancy.getHasCopyOfTenancyLicence()).isEqualTo(VerticalYesNo.YES);
        verify(documentService).createAllDocuments(documentCaseCaptor.capture(), any(PcsCaseEntity.class));
        PCSCase documentCase = documentCaseCaptor.getValue();
        assertThat(documentCase.getTenancyLicenceDetails()).isNull();
        assertThat(documentCase.getOccupationLicenceDetailsWales().getLicenceDocuments()).hasSize(1);
    }

    @Test
    void shouldKeepTheSubmittedAnswersSoNothingIsDropped() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();

        submit(claim);

        verify(submissionRepository).save(submissionCaptor.capture());
        CitizenPossessionClaim stored = objectMapper.readValue(
            submissionCaptor.getValue().getSubmittedClaim(), CitizenPossessionClaim.class);
        assertThat(stored).isEqualTo(claim.toBuilder().propertyAddress(CASE_ADDRESS).build());
        assertThat(stored.getNoticeServedDetails().getEmailAddress()).isEqualTo("tom.tenant@example.com");
        assertThat(stored.getPropertyAddress()).isEqualTo(CASE_ADDRESS);
        assertThat(stored.getDraftVersion()).isNull();
    }

    @Test
    void shouldPassTheClaimDocumentsToTheDocumentService() {
        submit(CitizenPossessionClaimFixtures.completeClaim());

        verify(documentService).createAllDocuments(documentCaseCaptor.capture(), any(PcsCaseEntity.class));
        PCSCase documentCase = documentCaseCaptor.getValue();
        assertThat(documentCase.getTenancyLicenceDetails().getTenancyLicenceDocuments()).hasSize(1);
        assertThat(documentCase.getNoticeServedDetails().getDocuments()).hasSize(1);
        assertThat(documentCase.getAdditionalDocuments())
            .extracting(ListValue::getValue)
            .extracting(AdditionalDocument::getDocument)
            .extracting(document -> document.getFilename())
            .containsExactly("letters.pdf");
        assertThat(documentCase.getAdditionalDocuments().getFirst().getValue().getDocumentType().getValueLabel())
            .isEqualTo("Other document");
    }

    @Test
    void shouldCreateTheClaimIssueFeeServiceRequestForTheClaimant() {
        CitizenPossessionClaimSubmitService.SubmittedClaim submitted =
            submit(CitizenPossessionClaimFixtures.completeClaim());

        verify(paymentService).createServiceRequest(feeTaskCaptor.capture());
        FeesAndPayTaskData task = feeTaskCaptor.getValue();
        assertThat(task.getFeeDetails()).isSameAs(caseIssueFee);
        assertThat(task.getCaseReference()).isEqualTo(CASE_REFERENCE);
        assertThat(task.getCcdCaseNumber()).isEqualTo(String.valueOf(CASE_REFERENCE));
        assertThat(task.getResponsiblePartyId()).isEqualTo(CLAIMANT_PARTY_ID);
        assertThat(task.getResponsiblePartyName()).isEqualTo("Jane Landlord");
        assertThat(task.getPaymentCallbackHandlerType()).isEqualTo(PaymentCallbackHandlerType.CLAIM);

        assertThat(submitted.serviceRequestReference()).isEqualTo("2026-1762441234567");
        assertThat(submitted.feeDetails()).isSameAs(caseIssueFee);
    }

    @Test
    void shouldMakeNoServiceRequestAndKeepTheReferenceWhenHelpWithFeesCoversTheFee() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim().toBuilder()
            .helpWithFees(CitizenClaimHelpWithFees.builder()
                              .needHwf(VerticalYesNo.YES)
                              .appliedForHwf(VerticalYesNo.YES)
                              .hwfReference(" HWF-A1B-23C ")
                              .build())
            .build();

        CitizenPossessionClaimSubmitService.SubmittedClaim submitted = submit(claim);

        assertThat(submitted.paymentRequired()).isFalse();
        assertThat(submitted.serviceRequestReference()).isNull();
        verifyNoInteractions(paymentService, feeService);
        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getFeePayments()).singleElement().satisfies(payment -> {
            assertThat(payment.getClaim()).isSameAs(claimCaptor.getValue());
            assertThat(payment.getParty()).isSameAs(claimantStub);
            assertThat(payment.getPaymentCallbackHandlerType()).isEqualTo(PaymentCallbackHandlerType.CLAIM);
            assertThat(payment.getServiceRequestReference()).isNull();
            assertThat(payment.getHelpWithFees().getHwfReference()).isEqualTo("HWF-A1B-23C");
        });
        verify(submissionRepository).save(submissionCaptor.capture());
        assertThat(submissionCaptor.getValue().getSubmittedClaim()).contains("HWF-A1B-23C");
    }

    @ParameterizedTest
    @CsvSource({
        "' HWF-A1B-23C ', HWF-A1B-23C",
        "hwfa1b23c, HWF-A1B-23C",
        "'hwf a1b 23c', HWF-A1B-23C",
        "HWF-A1B23C, HWF-A1B-23C",
        "'  hwf-a1b-23c', HWF-A1B-23C",
        "' 12345 ', 12345"
    })
    void shouldKeepTheHelpWithFeesReferenceInItsCanonicalForm(String typed, String stored) {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim().toBuilder()
            .helpWithFees(CitizenClaimHelpWithFees.builder()
                              .needHwf(VerticalYesNo.YES)
                              .appliedForHwf(VerticalYesNo.YES)
                              .hwfReference(typed)
                              .build())
            .build();

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getFeePayments()).singleElement()
            .satisfies(payment -> assertThat(payment.getHelpWithFees().getHwfReference()).isEqualTo(stored));
    }

    @Test
    void shouldStillRaiseTheServiceRequestWhenHelpWithFeesIsNotNeeded() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim().toBuilder()
            .helpWithFees(CitizenClaimHelpWithFees.builder()
                              .needHwf(VerticalYesNo.NO)
                              .appliedForHwf(VerticalYesNo.YES)
                              .hwfReference("HWF-A1B-23C")
                              .build())
            .build();

        CitizenPossessionClaimSubmitService.SubmittedClaim submitted = submit(claim);

        assertThat(submitted.paymentRequired()).isTrue();
        verify(paymentService).createServiceRequest(any());
        verify(claimRepository).save(claimCaptor.capture());
        assertThat(claimCaptor.getValue().getFeePayments()).isEmpty();
    }

    @Test
    void shouldRecordEveryNoticeMethodWithItsOwnDateAndDetailsInOfferedOrder() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getNoticeServedDetails().setServiceMethods(Set.of(NoticeServiceMethod.OTHER, NoticeServiceMethod.EMAIL,
                                                  NoticeServiceMethod.PERSONALLY_HANDED,
                                                  NoticeServiceMethod.FIRST_CLASS_POST));
        claim.getNoticeServedDetails().setPostedDate(LocalDate.of(2026, 8, 1));
        claim.getNoticeServedDetails().setPersonName("Tom Tenant");
        claim.getNoticeServedDetails().setHandedOverDate(LocalDate.of(2026, 8, 2));
        claim.getNoticeServedDetails().setEmailSentDate(LocalDate.of(2026, 8, 3));
        claim.getNoticeServedDetails().setOtherExplanation("Left with the neighbour");
        claim.getNoticeServedDetails().setOtherDate(LocalDate.of(2026, 8, 4));

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        NoticeOfPossessionEntity notice = claimCaptor.getValue().getNoticeOfPossession();
        assertThat(notice.getServingMethod()).isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST);
        assertThat(notice.getNoticeDate()).isEqualTo(LocalDate.of(2026, 8, 1));
        assertThat(notice.getNoticeDetails()).isNull();
        assertThat(notice.getServiceMethods())
            .extracting(NoticeServiceMethodEntity::getMethod, NoticeServiceMethodEntity::getServedDate,
                        NoticeServiceMethodEntity::getDetails, NoticeServiceMethodEntity::getDisplayOrder)
            .containsExactly(
                tuple(NoticeServiceMethod.FIRST_CLASS_POST, LocalDate.of(2026, 8, 1), null, 1),
                tuple(NoticeServiceMethod.PERSONALLY_HANDED, LocalDate.of(2026, 8, 2), "Tom Tenant", 2),
                tuple(NoticeServiceMethod.EMAIL, LocalDate.of(2026, 8, 3), "tom.tenant@example.com", 3),
                tuple(NoticeServiceMethod.OTHER, LocalDate.of(2026, 8, 4), "Left with the neighbour", 4));
        assertThat(notice.getServiceMethods())
            .allSatisfy(method -> assertThat(method.getNoticeOfPossession()).isSameAs(notice));
    }

    @Test
    void shouldRecordTheEarliestServedMethodAsThePrimaryOne() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getNoticeServedDetails().setServiceMethods(Set.of(NoticeServiceMethod.FIRST_CLASS_POST,
                                                  NoticeServiceMethod.EMAIL));
        claim.getNoticeServedDetails().setPostedDate(LocalDate.of(2026, 8, 5));
        claim.getNoticeServedDetails().setEmailAddress("tom.tenant@example.com");
        claim.getNoticeServedDetails().setEmailSentDate(LocalDate.of(2026, 8, 3));

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        NoticeOfPossessionEntity notice = claimCaptor.getValue().getNoticeOfPossession();
        assertThat(notice.getServingMethod()).isEqualTo(NoticeServiceMethod.EMAIL);
        assertThat(notice.getNoticeDate()).isEqualTo(LocalDate.of(2026, 8, 3));
        assertThat(notice.getNoticeDetails()).isEqualTo("tom.tenant@example.com");
        assertThat(notice.getServiceMethods())
            .extracting(NoticeServiceMethodEntity::getMethod, NoticeServiceMethodEntity::getDisplayOrder)
            .containsExactly(tuple(NoticeServiceMethod.FIRST_CLASS_POST, 1), tuple(NoticeServiceMethod.EMAIL, 2));
    }

    @Test
    void shouldRecordTheDetailsOfASinglePrimaryMethodAsBefore() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getNoticeServedDetails().setServiceMethods(Set.of(NoticeServiceMethod.OTHER_ELECTRONIC));
        claim.getNoticeServedDetails().setOtherElectronicExplanation("WhatsApp message");
        claim.getNoticeServedDetails().setOtherElectronicDate(LocalDate.of(2026, 8, 5));

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        NoticeOfPossessionEntity notice = claimCaptor.getValue().getNoticeOfPossession();
        assertThat(notice.getServingMethod()).isEqualTo(NoticeServiceMethod.OTHER_ELECTRONIC);
        assertThat(notice.getNoticeDate()).isEqualTo(LocalDate.of(2026, 8, 5));
        assertThat(notice.getNoticeDetails()).isEqualTo("WhatsApp message");
        assertThat(notice.getServiceMethods())
            .extracting(NoticeServiceMethodEntity::getMethod, NoticeServiceMethodEntity::getDetails)
            .containsExactly(tuple(NoticeServiceMethod.OTHER_ELECTRONIC, "WhatsApp message"));
    }

    @Test
    void shouldRecordWhyNoticeWasNotServedAndNoMethods() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setNoticeServed(YesOrNo.NO);
        claim.setNoticeNotServedReason("The tenancy does not need a notice.");

        submit(claim);

        verify(claimRepository).save(claimCaptor.capture());
        NoticeOfPossessionEntity notice = claimCaptor.getValue().getNoticeOfPossession();
        assertThat(notice.getNoticeStatement()).isEqualTo("The tenancy does not need a notice.");
        assertThat(notice.getServiceMethods()).isEmpty();
        assertThat(claimCaptor.getValue().getRentArrears().getArrearsAtNoticeDate()).isNull();
    }

    @Test
    void shouldRecordTheArrearsDatesAndProofType() {
        submit(CitizenPossessionClaimFixtures.completeClaim());

        verify(claimRepository).save(claimCaptor.capture());
        RentArrearsEntity rentArrears = claimCaptor.getValue().getRentArrears();
        assertThat(rentArrears.getArrearsAtNoticeDate()).isEqualByComparingTo("3750.00");
        assertThat(rentArrears.getTotalRentArrearsDate()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(rentArrears.getProofType()).isEqualTo(CitizenClaimRentProofType.TABLE);
    }

    @Test
    void shouldKeepTheRentStatementTableAndDueDayInTheSubmittedAnswers() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setProofType(CitizenClaimRentProofType.TABLE);
        claim.getRentArrears().setRentDueDay(15);

        submit(claim);

        verify(submissionRepository).save(submissionCaptor.capture());
        assertThat(submissionCaptor.getValue().getSubmittedClaim())
            .contains("rentHistoryTable")
            .contains("\"rentDueDay\":15");
    }
}
