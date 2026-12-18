package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimFee;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractMandatoryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractGroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsReasonsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DocumentServiceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WalesDocuments;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WelshCompliance;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Version;
import org.hibernate.Hibernate;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.FlagDetail;
import uk.gov.hmcts.ccd.sdk.type.Flags;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.ccd.client.CaseAssignmentApi;
import uk.gov.hmcts.reform.ccd.client.model.CaseAssignmentUserRolesResource;
import uk.gov.hmcts.reform.payments.response.PaymentServiceResponse;
import uk.gov.hmcts.ccd.sdk.CaseViewRequest;
import uk.gov.hmcts.reform.pcs.ccd.PCSCaseView;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.UploadedDocumentChecklistType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimUploadedDocumentChecklistEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.citizenclaim.CitizenClaimSubmissionRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormPayloadBuilder;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeService;
import uk.gov.hmcts.reform.pcs.feesandpay.service.PaymentService;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.location.model.CourtVenue;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;

/**
 * Every row a citizen submit writes, compared with snapshots taken from the submit before it went through the
 * legal-rep case creation. A snapshot missing from {@value #SNAPSHOT_DIR} is written from the current submit.
 */
@PcsCcdEventTest
@Transactional
@DisplayName("Citizen private landlord claim: what the submit persists")
class CitizenClaimPersistenceParityIT extends AbstractPostgresContainerIT {

    private static final String SNAPSHOT_DIR = "src/integrationTest/resources/citizenclaim/parity";
    private static final String USER_ID = "8d2b3c0e-5f3a-4d43-9a3e-6a1a1d3b9c11";
    private static final String CASEWORKER_ID = "0f5e7a1c-2b3d-4e5f-8a9b-0c1d2e3f4a5b";
    private static final String COMPLETE_CLAIM_JSON = "/citizenclaim/complete-citizen-possession-claim.json";
    private static final AddressUK ENGLISH_PROPERTY = AddressUK.builder()
        .addressLine1("1 Test Street").postTown("Bradford").postCode("BD10 0JB").build();
    private static final AddressUK WELSH_PROPERTY = AddressUK.builder()
        .addressLine1("1 Test Street").postTown("Llanfairfechan").postCode("LL33 0HA").build();
    private static final Pattern VOLATILE_TIME =
        Pattern.compile("(?i).*(created|modified|updated|completed|submitted|issued|request|last).*");

    @Autowired
    private CitizenPossessionClaimCaseService caseService;
    @Autowired
    private PcsCaseService pcsCaseService;
    @Autowired
    private CitizenPossessionClaimSubmitService submitService;
    @Autowired
    private CitizenPossessionClaimApplicableAnswers applicableAnswers;
    @Autowired
    private PcsCaseRepository pcsCaseRepository;
    @Autowired
    private CitizenClaimSubmissionRepository submissionRepository;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    @Qualifier("draftCaseDataObjectMapper")
    private ObjectMapper draftObjectMapper;
    @Autowired
    private SecurityContextService securityContextService;
    @Autowired
    private FeeService feeService;
    @Autowired
    private PaymentService paymentService;
    @Autowired
    private FeatureToggleService featureToggleService;
    @Autowired
    private LocationReferenceService locationReferenceService;
    @Autowired
    private PCSCaseView pcsCaseView;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private AuthTokenGenerator authTokenGenerator;
    @Autowired
    private CaseAssignmentApi caseAssignmentApi;
    @Autowired
    private ClaimFormPayloadBuilder claimFormPayloadBuilder;

    @BeforeEach
    void setUp() throws IOException {
        doReturn(List.of(draftObjectMapper.readValue("{\"region_id\": \"4\"}", CourtVenue.class)))
            .when(locationReferenceService).getCourtVenues(any());
        UserInfo citizen = UserInfo.builder().uid(USER_ID).roles(List.of("citizen")).build();
        doReturn(citizen).when(securityContextService).getCurrentUserDetails();
        doReturn(USER_ID).when(securityContextService).getCurrentUserId();
        doAnswer(invocation -> invocation.getArgument(0)).when(securityContextService).toUserId(anyString());
        doReturn(FeeDetails.builder().code("FEE0412").version(1).feeAmount(new BigDecimal("404.00")).build())
            .when(feeService).getFee(FeeType.CASE_ISSUE_FEE);
        PaymentServiceResponse serviceRequest = new PaymentServiceResponse();
        serviceRequest.setServiceRequestReference("2026-1762441234567");
        doReturn(serviceRequest).when(paymentService).createServiceRequest(any());
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM);
    }

    @Test
    @DisplayName("An England assured tenancy claim with rent arrears")
    void englandAssuredWithRentArrears() throws Exception {
        CitizenPossessionClaim answers = completeClaim();
        answers.setPcqId("pcq-0001");
        answers.setSupportFlags(Flags.builder()
            .details(List.of(ListValue.<FlagDetail>builder()
                                 .id("2b1d7a5e-4c4b-4a0c-9a0e-3f8e2b1c0d11")
                                 .value(FlagDetail.builder()
                                            .flagCode("RA0019")
                                            .name("Step free / wheelchair access")
                                            .status("Requested")
                                            .path(List.of(ListValue.<String>builder().id("1")
                                                              .value("Reasonable adjustment").build()))
                                            .build())
                                 .build()))
            .build());
        assertSnapshot("england-assured-rent-arrears", submit(LegislativeCountry.ENGLAND, answers));
    }

    @Test
    @DisplayName("A Wales standard contract claim with its required documents")
    void walesStandardContractWithDocuments() throws Exception {
        assertSnapshot("wales-standard-contract", submit(LegislativeCountry.WALES, walesStandardClaim()));
    }

    @Test
    @DisplayName("A Wales standard contract claim on the antisocial behaviour ground, with a reason for it")
    void walesStandardContractOnTheAntisocialGround() throws Exception {
        CitizenPossessionClaim answers = walesStandardClaim();
        answers.setGroundsForPossessionWales(GroundsForPossessionWales.builder()
            .privateLandlordDiscretionaryGrounds(Set.of(PrivateLandlordDiscretionaryGroundWales
                .ANTISOCIAL_BEHAVIOUR_S157))
            .build());
        answers.setGroundsReasonsWales(
            GroundsReasonsWales.builder().antisocialBehaviourSection157Reason("Noise every night").build());
        assertSnapshot("wales-standard-antisocial", submit(LegislativeCountry.WALES, answers));
    }

    @Test
    @DisplayName("An excluded tenancy claim whose only ground is rent arrears")
    void excludedTenancyOnRentArrearsOnly() throws Exception {
        CitizenPossessionClaim answers = excludedClaim(true);
        answers.getIntroductoryDemotedOrOtherGroundsForPossession()
            .setIntroductoryDemotedOrOtherGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS));
        assertSnapshot("excluded-rent-arrears-only", submit(LegislativeCountry.ENGLAND, answers));
    }

    @Test
    @DisplayName("A Wales secure contract claim")
    void walesSecureContract() throws Exception {
        assertSnapshot("wales-secure-contract", submit(LegislativeCountry.WALES, walesSecureClaim()));
    }

    @Test
    @DisplayName("An excluded tenancy claim with grounds")
    void excludedTenancyWithGrounds() throws Exception {
        assertSnapshot("excluded-with-grounds", submit(LegislativeCountry.ENGLAND, excludedClaim(true)));
    }

    @Test
    @DisplayName("An excluded tenancy claim without grounds")
    void excludedTenancyWithoutGrounds() throws Exception {
        assertSnapshot("excluded-without-grounds", submit(LegislativeCountry.ENGLAND, excludedClaim(false)));
    }

    @Test
    @DisplayName("A claim with additional claimants")
    void additionalClaimants() throws Exception {
        CitizenPossessionClaim answers = completeClaim();
        answers.setHasAdditionalClaimants(VerticalYesNo.YES);
        answers.setAdditionalClaimants(List.of(
            additionalClaimant(AdditionalClaimantDetails.builder()
                                   .claimantType(AdditionalClaimantType.INDIVIDUAL)
                                   .firstName("Sam").lastName("Sharer")
                                   .address(ENGLISH_PROPERTY)
                                   .emailAddress("sam@example.com")
                                   .contactByPhone(VerticalYesNo.YES).phoneNumber("07700900001")
                                   .contactByText(VerticalYesNo.NO)
                                   .build()),
            additionalClaimant(AdditionalClaimantDetails.builder()
                                   .claimantType(AdditionalClaimantType.ORGANISATION)
                                   .organisationName("Sharer Lettings Ltd")
                                   .address(ENGLISH_PROPERTY)
                                   .contactByPhone(VerticalYesNo.NO).contactByText(VerticalYesNo.NO)
                                   .build())));
        assertSnapshot("additional-claimants", submit(LegislativeCountry.ENGLAND, answers));
    }

    @Test
    @DisplayName("A claim whose fee is covered by Help with Fees")
    void helpWithFees() throws Exception {
        CitizenPossessionClaim answers = completeClaim();
        answers.setHelpWithFees(CitizenClaimHelpWithFees.builder()
                                    .needHwf(VerticalYesNo.YES)
                                    .appliedForHwf(VerticalYesNo.YES)
                                    .hwfReference("hwf a1b 23c")
                                    .build());
        assertSnapshot("help-with-fees", submit(LegislativeCountry.ENGLAND, answers));
    }

    @Test
    @DisplayName("A regulated tenancy claim")
    void regulatedTenancy() throws Exception {
        CitizenPossessionClaim answers = completeClaim();
        answers.getTenancyLicenceDetails()
            .setPrivateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.REGULATED_TENANCY);
        answers.setGroundsForPossession(PrivateLandlordGroundsForPossession.builder()
            .regulatedDiscretionaryGrounds(Set.of(PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_1,
                                                  PrivateLandlordRegulatedDiscretionaryGround.OTHERS))
            .regulatedMandatoryGrounds(Set.of(PrivateLandlordRegulatedMandatoryGround.REGULATED_GROUND_13))
            .regulatedOwedRent(VerticalYesNo.YES)
            .regulatedOtherGroundDescription("Another reason")
            .build());
        PrivateLandlordRegulatedGroundReasons reasons = new PrivateLandlordRegulatedGroundReasons();
        reasons.setReasonFor(PrivateLandlordRegulatedGround.REGULATED_GROUND_13, "Let as a holiday home");
        reasons.setReasonFor(PrivateLandlordRegulatedGround.REGULATED_GROUND_1, "Rent unpaid since March");
        answers.setRegulatedGroundReasons(reasons);
        assertSnapshot("regulated-tenancy", submit(LegislativeCountry.ENGLAND, answers));
    }

    @Test
    @DisplayName("An Other tenancy claim in England")
    void otherTenancy() throws Exception {
        CitizenPossessionClaim answers = completeClaim();
        answers.getTenancyLicenceDetails()
            .setPrivateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.OTHER);
        answers.getTenancyLicenceDetails().setDetailsOfOtherTypeOfTenancyLicence("Company let");
        setOtherTenancyGrounds(answers);
        assertSnapshot("other-tenancy", submit(LegislativeCountry.ENGLAND, answers));
    }

    @Test
    @DisplayName("An Other contract claim in Wales")
    void walesOtherContract() throws Exception {
        CitizenPossessionClaim answers = walesClaim();
        answers.getOccupationLicenceDetailsWales().setOccupationLicenceTypeWales(OccupationLicenceTypeWales.OTHER);
        answers.getOccupationLicenceDetailsWales().setOtherLicenceTypeDetails("Licence");
        setOtherTenancyGrounds(answers);
        assertSnapshot("wales-other-contract", submit(LegislativeCountry.WALES, answers));
    }

    @Test
    @DisplayName("A Wales claim keeps the uploaded documents checklist")
    void walesClaimKeepsTheUploadedDocumentsChecklist() throws Exception {
        CitizenPossessionClaim answers = walesStandardClaim();
        answers.setDocumentsYouveUploaded(
            Set.of(UploadedDocumentChecklistType.OCCUPATION_LICENCE,
                   UploadedDocumentChecklistType.ENERGY_PERFORMANCE_CERTIFICATE));

        long caseReference = submitClaim(LegislativeCountry.WALES, answers);

        assertThat(pcsCaseRepository.findByCaseReference(caseReference).orElseThrow()
                       .getClaims().getFirst().getUploadedDocumentChecklist())
            .extracting(ClaimUploadedDocumentChecklistEntity::getDocumentType)
            .containsExactlyInAnyOrder(UploadedDocumentChecklistType.OCCUPATION_LICENCE,
                                       UploadedDocumentChecklistType.ENERGY_PERFORMANCE_CERTIFICATE);
    }

    @Test
    @DisplayName("With hearings integration on, a citizen claim gets the case type keys of a private landlord claim")
    void hearingsIntegrationGivesTheCaseTypeKeysOfAPrivateLandlordClaim() throws Exception {
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.HMC_INTEGRATION);

        long caseReference = submitClaim(LegislativeCountry.ENGLAND, completeClaim());

        PcsCaseEntity persisted = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
        verify(featureToggleService, atLeastOnce()).isEnabled(FeatureFlag.HMC_INTEGRATION);
        ClaimEntity claim = persisted.getClaims().getFirst();
        assertThat(claim.getClaimantType()).isEqualTo(ClaimantType.PRIVATE_LANDLORD);
        String expectedKey = claim.getClaimGrounds().stream()
            .anyMatch(ground -> Boolean.TRUE.equals(ground.getIsRentArrears())) ? "AAA3-RA-PL" : "AAA3-RNA-PL";
        assertThat(persisted.getCaseTypeKey()).isEqualTo(expectedKey);
        assertThat(persisted.getCaseSubtypeKey()).isEqualTo(expectedKey);
    }

    @ParameterizedTest
    @EnumSource(value = LegislativeCountry.class, names = {"ENGLAND", "WALES"})
    @DisplayName("A claim reads the same, in the tabs and on the claim form, whether a citizen or a legal "
        + "representative made it")
    void readsTheSameWhoeverMadeTheClaim(LegislativeCountry country) throws Exception {
        doReturn("Bearer user").when(securityContextService).getCurrentUserAuthToken();
        doReturn("s2s").when(authTokenGenerator).generate();
        doReturn(CaseAssignmentUserRolesResource.builder().caseAssignmentUserRoles(List.of()).build())
            .when(caseAssignmentApi).getUserRoles(anyString(), anyString(), anyList(), anyList());
        CitizenPossessionClaim answers = country == LegislativeCountry.WALES ? walesStandardClaim() : completeClaim();
        answers.setHasAdditionalClaimants(VerticalYesNo.YES);
        answers.setAdditionalClaimants(List.of(additionalClaimant(AdditionalClaimantDetails.builder()
            .claimantType(AdditionalClaimantType.INDIVIDUAL)
            .firstName("Sam").lastName("Sharer")
            .address(ENGLISH_PROPERTY)
            .contactByPhone(VerticalYesNo.NO).contactByText(VerticalYesNo.NO)
            .build())));
        long caseReference = submitClaim(country, answers);
        final ClaimRead citizenRead = read(caseReference);

        PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
        pcsCase.getParties().stream().filter(party -> party.isClaimCreator()).forEach(creator -> {
            creator.setIdamId(null);
            creator.setOrganisationId("ORG1");
        });
        entityManager.flush();
        entityManager.clear();
        assertThat(pcsCaseRepository.findByCaseReference(caseReference).orElseThrow().isCitizenClaim()).isFalse();

        assertThat(read(caseReference)).isEqualTo(citizenRead);
    }

    @Test
    @DisplayName("Every reader of the case sees the claim fee, whether a citizen or a legal representative made the "
        + "claim")
    void showsTheClaimFeeWhoeverMadeTheClaim() throws Exception {
        long caseReference = submitClaim(LegislativeCountry.ENGLAND, completeClaim());
        pcsCaseRepository.findByCaseReference(caseReference).orElseThrow().getClaims().getFirst()
            .addFeePayment(FeePaymentEntity.builder()
                               .serviceRequestReference("2026-1762441234567")
                               .amount(new BigDecimal("404.00"))
                               .paymentStatus(PaymentStatus.NOT_PAID)
                               .paymentCallbackHandlerType(PaymentCallbackHandlerType.CLAIM)
                               .build());
        entityManager.flush();
        entityManager.clear();

        ClaimFee citizenClaimFee = viewed(caseReference).privateLandlordClaim().getClaimFee();
        assertThat(citizenClaimFee).isEqualTo(ClaimFee.builder()
                                                  .serviceRequestReference("2026-1762441234567")
                                                  .feeAmount(new BigDecimal("404.00"))
                                                  .paymentStatus("NOT_PAID")
                                                  .build());

        PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
        pcsCase.getParties().stream().filter(party -> party.isClaimCreator()).forEach(creator -> {
            creator.setIdamId(null);
            creator.setOrganisationId("ORG1");
        });
        entityManager.flush();
        entityManager.clear();
        assertThat(pcsCaseRepository.findByCaseReference(caseReference).orElseThrow().isCitizenClaim()).isFalse();

        assertThat(viewed(caseReference).privateLandlordClaim().getClaimFee()).isEqualTo(citizenClaimFee);
    }

    @Test
    @DisplayName("A claim with no claim fee payment shows no claim fee")
    void showsNoClaimFeeWithoutAClaimFeePayment() throws Exception {
        long caseReference = submitClaim(LegislativeCountry.ENGLAND, completeClaim());
        pcsCaseRepository.findByCaseReference(caseReference).orElseThrow()
            .getClaims().getFirst().getFeePayments().clear();
        entityManager.flush();
        entityManager.clear();

        assertThat(viewed(caseReference).privateLandlordClaim().getClaimFee()).isNull();
    }

    private PCSCase viewed(long caseReference) {
        doReturn("Bearer user").when(securityContextService).getCurrentUserAuthToken();
        doReturn("s2s").when(authTokenGenerator).generate();
        doReturn(CaseAssignmentUserRolesResource.builder().caseAssignmentUserRoles(List.of()).build())
            .when(caseAssignmentApi).getUserRoles(anyString(), anyString(), anyList(), anyList());
        doReturn(UserInfo.builder().uid(CASEWORKER_ID).roles(List.of("caseworker-pcs")).build())
            .when(securityContextService).getCurrentUserDetails();
        doReturn(CASEWORKER_ID).when(securityContextService).getCurrentUserId();
        PCSCase viewed = pcsCaseView.getCase(new CaseViewRequest<>(caseReference, State.PENDING_CASE_ISSUED));
        entityManager.clear();
        return viewed;
    }

    /**
     * What a claim reads as, as JSON with list order and the ids the view gives list items on each read left out.
     */
    private record ClaimRead(String summaryTab, String caseDetailsTab, String casePartiesTab, String claimForm) {
    }

    private static final Pattern GENERATED_ID =
        Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private String normalised(Object value) {
        JsonNode tree = sortArrays(objectMapper.valueToTree(value));
        return GENERATED_ID.matcher(tree.toString()).replaceAll("<id>");
    }

    private static JsonNode sortArrays(JsonNode node) {
        if (node.isArray()) {
            List<JsonNode> items = new ArrayList<>();
            node.forEach(item -> items.add(sortArrays(item)));
            items.sort(Comparator.comparing(item -> GENERATED_ID.matcher(item.toString()).replaceAll("<id>")));
            ArrayNode sorted = JsonNodeFactory.instance.arrayNode();
            items.forEach(sorted::add);
            return sorted;
        }
        if (node.isObject()) {
            ObjectNode copy = JsonNodeFactory.instance.objectNode();
            node.properties().forEach(field -> copy.set(field.getKey(), sortArrays(field.getValue())));
            return copy;
        }
        return node;
    }

    /**
     * The claim as a caseworker reads it, so what the viewer may see does not depend on who made the claim.
     */
    private ClaimRead read(long caseReference) {
        doReturn(UserInfo.builder().uid(CASEWORKER_ID).roles(List.of("caseworker-pcs")).build())
            .when(securityContextService).getCurrentUserDetails();
        doReturn(CASEWORKER_ID).when(securityContextService).getCurrentUserId();
        PCSCase viewed = pcsCaseView.getCase(new CaseViewRequest<>(caseReference, State.PENDING_CASE_ISSUED));
        ClaimRead read = new ClaimRead(normalised(viewed.getSummaryTab()), normalised(viewed.getCaseDetailsTab()),
                                       normalised(viewed.getCasePartiesTab()),
                                       normalised(claimFormPayloadBuilder.build(
                                           pcsCaseRepository.findByCaseReference(caseReference).orElseThrow())));
        entityManager.clear();
        return read;
    }

    private String submit(LegislativeCountry country, CitizenPossessionClaim answers) {
        long caseReference = submitClaim(country, answers);
        PcsCaseEntity persisted = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
        StringBuilder snapshot = new StringBuilder();
        new EntityDump(snapshot).dump("pcsCase", persisted, 0);
        submissionRepository.findByClaimId(persisted.getClaims().getFirst().getId())
            .ifPresent(row -> snapshot.append("citizenClaimSubmission: 1 row\n"));
        return snapshot.toString();
    }

    private long submitClaim(LegislativeCountry country, CitizenPossessionClaim answers) {
        long caseReference = 1_700_000_000_000_000L + (System.nanoTime() % 1_000_000_000L);
        caseService.createCase(caseReference, country == LegislativeCountry.WALES ? WELSH_PROPERTY : ENGLISH_PROPERTY,
                               CitizenClaimEligibility.builder().claimantType(ClaimantType.PRIVATE_LANDLORD).build(),
                               country, null);
        PcsCaseEntity createdCase = pcsCaseService.loadCase(caseReference);
        CitizenPossessionClaim claim = CitizenPossessionClaimCaseService.withCaseCountry(answers, createdCase);
        submitService.submit(createdCase, claim, applicableAnswers.of(claim));
        entityManager.flush();
        entityManager.clear();
        return caseReference;
    }

    private static void assertSnapshot(String name, String actual) throws IOException {
        Path file = Path.of(SNAPSHOT_DIR, name + ".txt");
        if (!Files.exists(file)) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, actual, StandardCharsets.UTF_8);
        }
        assertThat(actual).isEqualTo(Files.readString(file, StandardCharsets.UTF_8));
    }

    /**
     * Moves the England tenancy answers of the complete claim onto a Wales occupation contract of the given type.
     */
    private static WelshCompliance walesTenancy(CitizenPossessionClaim answers, OccupationLicenceTypeWales type) {
        TenancyLicenceDetails englandTenancy = answers.getTenancyLicenceDetails();
        answers.setTenancyLicenceDetails(null);
        answers.setOccupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
            .occupationLicenceTypeWales(type)
            .licenceStartDate(englandTenancy.getTenancyLicenceDate())
            .hasCopyOfLicence(englandTenancy.getHasCopyOfTenancyLicence())
            .licenceDocuments(englandTenancy.getTenancyLicenceDocuments())
            .build());
        WelshCompliance tenancy = new WelshCompliance();
        answers.setWelshCompliance(tenancy);
        answers.setRequiredDocumentsWales(new WalesDocuments());
        return tenancy;
    }

    private CitizenPossessionClaim completeClaim() throws IOException {
        try (InputStream json = getClass().getResourceAsStream(COMPLETE_CLAIM_JSON)) {
            return draftObjectMapper.readValue(json, PCSCase.class).getCitizenPossessionClaim();
        }
    }

    private CitizenPossessionClaim walesClaim() throws IOException {
        CitizenPossessionClaim answers = completeClaim();
        WelshCompliance tenancy = walesTenancy(answers, null);
        tenancy.setEnergyPerformanceServed(VerticalYesNo.NO);
        tenancy.setNoEnergyPerformanceServedReason("Not needed");
        tenancy.setGasSafetyReportServed(VerticalYesNo.NO);
        tenancy.setNoGasSafetyReportServedReason("The property has no gas supply");
        tenancy.setElectricalInstallationServed(VerticalYesNo.NO);
        tenancy.setNoElectricalInstallationServedReason("Not inspected yet");
        tenancy.setWrittenTermsServed(VerticalYesNo.YES);
        tenancy.setWrittenTermsService(DocumentServiceDetails.builder()
            .methods(Set.of(NoticeServiceMethod.FIRST_CLASS_POST))
            .postedDate(LocalDate.of(2025, 1, 2))
            .build());
        tenancy.setWrittenTermsAvailable(VerticalYesNo.NO);
        tenancy.setNoWrittenTermsReason("Lost");
        tenancy.setRentSmartWalesLicensed(VerticalYesNo.YES);
        tenancy.setLandlordRegistrationNumber("RN0001");
        tenancy.setDepositReceived(VerticalYesNo.NO);
        tenancy.setHouseInMultipleOccupation(VerticalYesNo.NO);
        answers.setNoticeServed(null);
        answers.getNoticeServedDetails().setNoticeType(null);
        answers.setWalesNoticeDetails(WalesNoticeDetails.builder()
            .noticeServed(YesOrNo.YES)
            .typeOfNoticeServed("Form RHW20")
            .build());
        return answers;
    }

    private CitizenPossessionClaim walesStandardClaim() throws IOException {
        CitizenPossessionClaim answers = walesClaim();
        answers.getOccupationLicenceDetailsWales()
            .setOccupationLicenceTypeWales(OccupationLicenceTypeWales.STANDARD_CONTRACT);
        WelshCompliance tenancy = answers.getWelshCompliance();
        answers.getRequiredDocumentsWales().setHasEnergyPerformanceCertificate(VerticalYesNo.YES);
        answers.getRequiredDocumentsWales().setEnergyPerformance(List.of(document("epc.pdf")));
        answers.getRequiredDocumentsWales().setHasGasSafetyReport(VerticalYesNo.NO);
        answers.getRequiredDocumentsWales().setNoGasReportReason("The property has no gas supply");
        answers.getRequiredDocumentsWales().setHasElectricalInstallationConditionReport(VerticalYesNo.YES);
        answers.getRequiredDocumentsWales().setElectricalInstallation(List.of(document("eicr.pdf")));
        answers.setGroundsForPossessionWales(GroundsForPossessionWales.builder()
            .privateLandlordDiscretionaryGrounds(Set.of(
                PrivateLandlordDiscretionaryGroundWales.RENT_ARREARS_S157,
                PrivateLandlordDiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160,
                PrivateLandlordDiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157,
                PrivateLandlordDiscretionaryGroundWales.OTHERS))
            .privateLandlordOtherGroundsDetails("Another reason")
            .mandatoryGrounds(Set.of(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199,
                                     MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181))
            .estateManagementGrounds(Set.of(EstateManagementGroundsWales.BUILDING_WORKS,
                                            EstateManagementGroundsWales.CHARITIES))
            .build());
        answers.setGroundsReasonsWales(GroundsReasonsWales.builder()
            .buildingWorksReason("Building works planned")
            .charitiesReason("Let by a charity")
            .otherBreachSection157Reason("Pets kept")
            .landlordBreakClauseS199Reason("Break clause used")
            .seriousArrearsPeriodicS181Reason("Three months unpaid")
            .build());
        return answers;
    }

    private CitizenPossessionClaim walesSecureClaim() throws IOException {
        CitizenPossessionClaim answers = walesClaim();
        answers.getOccupationLicenceDetailsWales()
            .setOccupationLicenceTypeWales(OccupationLicenceTypeWales.SECURE_CONTRACT);
        WelshCompliance tenancy = answers.getWelshCompliance();
        answers.getRequiredDocumentsWales().setHasEnergyPerformanceCertificate(VerticalYesNo.NO);
        answers.getRequiredDocumentsWales().setNoEpcReason("Not needed");
        answers.getRequiredDocumentsWales().setHasGasSafetyReport(VerticalYesNo.NO);
        answers.getRequiredDocumentsWales().setNoGasReportReason("The property has no gas supply");
        answers.getRequiredDocumentsWales().setHasElectricalInstallationConditionReport(VerticalYesNo.NO);
        answers.getRequiredDocumentsWales().setNoEicrReason("Not inspected yet");
        answers.setSecureContractGroundsForPossessionWales(SecureContractGroundsForPossessionWales.builder()
            .privateLandlordDiscretionaryGrounds(Set.of(
                PrivateLandlordDiscretionaryGroundWales.RENT_ARREARS_S157,
                PrivateLandlordDiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160))
            .estateManagementGrounds(Set.of(EstateManagementGroundsWales.RESERVE_SUCCESSORS))
            .mandatoryGrounds(Set.of(SecureContractMandatoryGroundsWales.FAILURE_TO_GIVE_UP_POSSESSION_S170,
                                     SecureContractMandatoryGroundsWales.LANDLORD_NOTICE_S186))
            .build());
        answers.setGroundsReasonsWales(GroundsReasonsWales.builder()
            .secureReserveSuccessorsReason("A reserve successor")
            .secureFailureToGiveUpPossessionSection170Reason("Did not leave")
            .secureLandlordNoticeSection186Reason("Fixed term ended")
            .build());
        return answers;
    }

    private CitizenPossessionClaim excludedClaim(boolean hasGrounds) throws IOException {
        CitizenPossessionClaim answers = completeClaim();
        answers.getTenancyLicenceDetails()
            .setPrivateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.EXCLUDED_TENANCY);
        answers.setIntroductoryDemotedOrOtherGroundsForPossession(IntroductoryDemotedOtherGroundsForPossession.builder()
            .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.from(hasGrounds))
            .introductoryDemotedOrOtherGrounds(hasGrounds
                ? Set.of(IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS, IntroductoryDemotedOrOtherGrounds.OTHER,
                         IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL)
                : null)
            .otherGroundDescription(hasGrounds ? "Unlicensed occupier" : null)
            .build());
        answers.setIntroductoryDemotedOtherGroundReason(hasGrounds
            ? IntroductoryDemotedOtherGroundReason.builder()
                .absoluteGrounds("The occupier is a lodger")
                .antiSocialBehaviourGround("Noise every night")
                .otherGround("Subletting")
                .build()
            : IntroductoryDemotedOtherGroundReason.builder().noGrounds("The occupier is a lodger").build());
        return answers;
    }

    private static void setOtherTenancyGrounds(CitizenPossessionClaim answers) {
        answers.setIntroductoryDemotedOrOtherGroundsForPossession(IntroductoryDemotedOtherGroundsForPossession.builder()
            .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES)
            .introductoryDemotedOrOtherGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS,
                                                      IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL,
                                                      IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS,
                                                      IntroductoryDemotedOrOtherGrounds.OTHER))
            .build());
        answers.setIntroductoryDemotedOtherGroundReason(IntroductoryDemotedOtherGroundReason.builder()
            .antiSocialBehaviourGround("Noise every night")
            .absoluteGrounds("Serious offence")
            .otherGround("Subletting")
            .build());
    }

    private static ListValue<AdditionalClaimantDetails> additionalClaimant(
        AdditionalClaimantDetails claimant) {
        return ListValue.<AdditionalClaimantDetails>builder().id(UUID.randomUUID().toString())
            .value(claimant).build();
    }

    private static ListValue<Document> document(String filename) {
        String id = UUID.nameUUIDFromBytes(filename.getBytes(StandardCharsets.UTF_8)).toString();
        return ListValue.<Document>builder()
            .value(Document.builder()
                       .url("http://dm-store/documents/" + id)
                       .binaryUrl("http://dm-store/documents/" + id + "/binary")
                       .filename(filename)
                       .build())
            .build();
    }

    /**
     * The persisted values of an entity and everything it owns, as indented text. Generated ids, row
     * timestamps, optimistic locking versions and references back up the graph are left out; collections
     * are sorted so the text does not depend on load order.
     */
    private static final class EntityDump {

        private static final Set<String> FOLLOWED_MANY_TO_ONE = Set.of("party", "document", "helpWithFees",
                                                                       "flagRefData");

        private final StringBuilder out;
        private final Map<Object, Boolean> onPath = new IdentityHashMap<>();

        private EntityDump(StringBuilder out) {
            this.out = out;
        }

        private void dump(String name, Object value, int depth) {
            Object entity = Hibernate.unproxy(value);
            out.append("  ".repeat(depth)).append(name).append(":\n");
            out.append(render(entity, depth + 1));
        }

        private String render(Object entity, int depth) {
            if (onPath.containsKey(entity)) {
                return "  ".repeat(depth) + "<cycle>\n";
            }
            onPath.put(entity, true);
            StringBuilder text = new StringBuilder();
            for (Field field : fieldsOf(entity.getClass())) {
                Object fieldValue = read(field, entity);
                if (fieldValue == null || skipped(field, fieldValue)) {
                    continue;
                }
                String indent = "  ".repeat(depth);
                if (fieldValue instanceof Collection<?> items) {
                    List<String> rendered = new ArrayList<>();
                    for (Object item : items) {
                        Object element = Hibernate.unproxy(item);
                        rendered.add(isEntity(element)
                                         ? indent + "  -\n" + render(element, depth + 2)
                                         : indent + "  - " + element + "\n");
                    }
                    if (!rendered.isEmpty()) {
                        rendered.sort(Comparator.naturalOrder());
                        text.append(indent).append(field.getName()).append(":\n");
                        rendered.forEach(text::append);
                    }
                } else if (isEntity(Hibernate.unproxy(fieldValue))) {
                    text.append(indent).append(field.getName()).append(":\n")
                        .append(render(Hibernate.unproxy(fieldValue), depth + 1));
                } else {
                    text.append(indent).append(field.getName()).append(": ").append(fieldValue).append('\n');
                }
            }
            onPath.remove(entity);
            return text.toString();
        }

        private static boolean skipped(Field field, Object value) {
            String name = field.getName();
            if ("id".equals(name) || "caseReference".equals(name) || value instanceof UUID) {
                return true;
            }
            if (field.isAnnotationPresent(CreationTimestamp.class)
                || field.isAnnotationPresent(UpdateTimestamp.class)
                || field.isAnnotationPresent(Version.class)) {
                return true;
            }
            if (value instanceof Temporal && !(value instanceof LocalDate) && VOLATILE_TIME.matcher(name).matches()) {
                return true;
            }
            if (value instanceof Collection<?> items && items.isEmpty()) {
                return true;
            }
            return field.isAnnotationPresent(ManyToOne.class) && !FOLLOWED_MANY_TO_ONE.contains(name)
                || value instanceof PcsCaseEntity;
        }

        private static boolean isEntity(Object value) {
            return value != null && value.getClass().isAnnotationPresent(jakarta.persistence.Entity.class);
        }

        private static List<Field> fieldsOf(Class<?> type) {
            List<Field> fields = new ArrayList<>();
            for (Class<?> current = type; current != null && current != Object.class;
                 current = current.getSuperclass()) {
                for (Field field : current.getDeclaredFields()) {
                    if (!Modifier.isStatic(field.getModifiers()) && !field.isSynthetic()) {
                        fields.add(field);
                    }
                }
            }
            fields.sort(Comparator.comparing(Field::getName));
            return fields;
        }

        private static Object read(Field field, Object entity) {
            try {
                field.setAccessible(true);
                return field.get(entity);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
