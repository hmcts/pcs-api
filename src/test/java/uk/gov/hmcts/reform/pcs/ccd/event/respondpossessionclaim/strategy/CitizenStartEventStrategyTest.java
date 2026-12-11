package uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.strategy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantContactDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantResponseStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.PossessionClaimResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.CaseDetailsTab;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.NoticeTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.TenancyLicenceTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.RentArrearsTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.utils.ClaimantProvidedCaseFieldsHydrator;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.utils.DefendantOnlyDraftBuilder;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.utils.PossessionClaimDraftBuilder;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.utils.PossessionClaimMerger;
import uk.gov.hmcts.reform.pcs.ccd.repository.DefendantResponseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.DefendantAccessValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.PossessionClaimResponseMapper;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabView;
import uk.gov.hmcts.reform.pcs.ccd.view.NoticeOfPossessionView;
import uk.gov.hmcts.reform.pcs.ccd.view.RentArrearsView;
import uk.gov.hmcts.reform.pcs.ccd.view.RentDetailsView;
import uk.gov.hmcts.reform.pcs.ccd.view.TenancyLicenceView;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;
import uk.gov.hmcts.reform.pcs.exception.DraftNotFoundException;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.respondPossessionClaim;

@ExtendWith(MockitoExtension.class)
class CitizenStartEventStrategyTest {

    private static final long CASE_REFERENCE = 1234567890L;

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private DefendantAccessValidator accessValidator;
    @Mock
    private PossessionClaimResponseMapper responseMapper;
    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private PossessionClaimMerger possessionClaimMerger;
    @Mock
    private PossessionClaimDraftBuilder possessionClaimDraftBuilder;
    @Mock
    private DefendantOnlyDraftBuilder defendantOnlyDraftBuilder;
    @Mock
    private DefendantResponseRepository defendantResponseRepository;
    @Mock
    private CaseDetailsTabView caseDetailsTabView;
    @Mock
    private TenancyLicenceView tenancyLicenceView;
    @Mock
    private NoticeOfPossessionView noticeOfPossessionView;
    @Mock
    private RentDetailsView rentDetailsView;

    @Mock
    private RentArrearsView rentArrearsView;

    private CitizenStartEventStrategy underTest;

    @BeforeEach
    void setUp() {
        underTest = new CitizenStartEventStrategy(
            pcsCaseService,
            securityContextService,
            accessValidator,
            responseMapper,
            draftCaseDataService,
            possessionClaimMerger,
            possessionClaimDraftBuilder,
            defendantOnlyDraftBuilder,
            defendantResponseRepository,
            caseDetailsTabView,
            new ClaimantProvidedCaseFieldsHydrator(
            tenancyLicenceView, noticeOfPossessionView, rentDetailsView, rentArrearsView)
        );

        lenient().when(caseDetailsTabView.buildCaseDetailsTab(any(PCSCase.class), any(PcsCaseEntity.class), 
            any(Boolean.class))).thenReturn(CaseDetailsTab.builder().build());
    }

    @Test
    void shouldBuildInitialResponseAndInitializeDraftWhenNoDraftExists() {
        // Given
        String defendantUserId = UUID.randomUUID().toString();
        PCSCase caseData = PCSCase.builder().build();
        List<ListValue<Document>> tenancyDocuments = List.of(
            ListValue.<Document>builder()
                .id("9cd980f2-236b-4dc6-bd37-c01e5140e6d5")
                .value(Document.builder().filename("tenancy-agreement.pdf").build())
                .build()
        );
        List<ListValue<Document>> rentStatements = List.of(
            ListValue.<Document>builder()
                .id("9fd92024-e946-4ef1-80ce-1bab7b3a4f15")
                .value(Document.builder().filename("rent-statement.pdf").build())
                .build()
        );
        TenancyLicenceTabDetails tenancyLicenceDetails = TenancyLicenceTabDetails.builder()
            .typeOfTenancyLicence("Assured shorthold")
            .tenancyLicenceDocuments(tenancyDocuments)
            .build();
        RentArrearsTabDetails rentArrearsDetails = RentArrearsTabDetails.builder()
            .rentAmount("1200")
            .rentStatement(rentStatements)
            .build();
        NoticeTabDetails noticeDetails = NoticeTabDetails.builder()
            .noticeServed("Yes")
            .noticeMethod("By email")
            .noticeDate("11 May 2026, 5:02:00PM")
            .build();
        CaseDetailsTab builtCaseDetailsTab = CaseDetailsTab.builder()
            .tenancyLicenceDetails(tenancyLicenceDetails)
            .rentArrearsDetails(rentArrearsDetails)
            .noticeDetails(noticeDetails)
            .build();

        PartyEntity defendantEntity = PartyEntity.builder()
            .idamId(defendantUserId)
            .firstName("John")
            .lastName("Doe")
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();

        PossessionClaimResponse initialResponse = PossessionClaimResponse.builder()
            .defendantContactDetails(null).defendantResponses(null)
            .build();

        when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim)).thenReturn(false);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId)).thenReturn(defendantEntity);
        when(responseMapper.mapFrom(any(PCSCase.class), eq(defendantEntity))).thenReturn(initialResponse);
        when(caseDetailsTabView.buildCaseDetailsTab(any(PCSCase.class), eq(pcsCaseEntity), eq(false)))
            .thenReturn(builtCaseDetailsTab);

        // When
        PCSCase result = underTest.loadDraft(CASE_REFERENCE, caseData);

        // Then
        assertThat(result).isNotNull();
        assertThat(result.getPossessionClaimResponse()).isEqualTo(initialResponse);
        assertThat(result.getCaseDetailsTab()).isNotNull();
        assertThat(result.getCaseDetailsTab().getTenancyLicenceDetails()).isEqualTo(tenancyLicenceDetails);
        assertThat(result.getCaseDetailsTab().getRentArrearsDetails()).isEqualTo(rentArrearsDetails);
        assertThat(result.getCaseDetailsTab().getNoticeDetails()).isEqualTo(noticeDetails);
        assertThat(result.getCaseDetailsTab().getTenancyLicenceDetails().getTenancyLicenceDocuments())
            .isEqualTo(tenancyDocuments);
        assertThat(result.getCaseDetailsTab().getRentArrearsDetails().getRentStatement())
            .isEqualTo(rentStatements);
        verify(pcsCaseService).loadCase(CASE_REFERENCE);
        verify(accessValidator).validateAndGetDefendant(pcsCaseEntity, defendantUserId);
        verify(responseMapper).mapFrom(any(PCSCase.class), eq(defendantEntity));
        verify(tenancyLicenceView).setCaseFields(result, pcsCaseEntity);
        verify(rentArrearsView).setCaseFields(result, pcsCaseEntity);
        verify(caseDetailsTabView).buildCaseDetailsTab(result, pcsCaseEntity, false);
        verify(draftCaseDataService).patchUnsubmittedEventData(
            eq(CASE_REFERENCE), any(PCSCase.class), eq(respondPossessionClaim)
        );
    }

    @Test
    void shouldReturnNoticeDocumentInCaseDetailsTab() {
        String defendantUserId = UUID.randomUUID().toString();
        PCSCase caseData = PCSCase.builder().build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();
        PartyEntity defendantEntity = PartyEntity.builder().idamId(defendantUserId).build();
        List<ListValue<Document>> noticeDocuments = List.of(
            ListValue.<Document>builder()
                .id(UUID.randomUUID().toString())
                .value(Document.builder().filename("notice.pdf").build())
                .build()
        );
        NoticeTabDetails noticeDetails = NoticeTabDetails.builder()
            .noticeDocuments(noticeDocuments)
            .build();
        CaseDetailsTab builtCaseDetailsTab = CaseDetailsTab.builder()
            .noticeDetails(noticeDetails)
            .build();

        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId)).thenReturn(defendantEntity);
        when(defendantResponseRepository.existsByClaimPcsCaseCaseReferenceAndPartyIdamId(
            CASE_REFERENCE, defendantUserId
        )).thenReturn(true);
        when(caseDetailsTabView.buildCaseDetailsTab(any(PCSCase.class), eq(pcsCaseEntity), eq(false)))
            .thenReturn(builtCaseDetailsTab);

        PCSCase result = underTest.loadDraft(CASE_REFERENCE, caseData);

        assertThat(result.getCaseDetailsTab().getNoticeDetails().getNoticeDocuments())
            .containsExactlyElementsOf(noticeDocuments);
    }

    @Test
    void shouldLoadExistingDraftWhenDraftAlreadyExists() {
        // Given
        String defendantUserId = UUID.randomUUID().toString();
        UUID defendantId = UUID.randomUUID();
        PCSCase caseData = PCSCase.builder().build();

        List<ListValue<Document>> tenancyDocuments = List.of(
            ListValue.<Document>builder()
                .id("9cd980f2-236b-4dc6-bd37-c01e5140e6d5")
                .value(Document.builder().filename("licence-agreement.pdf").build())
                .build()
        );
        List<ListValue<Document>> rentStatements = List.of(
            ListValue.<Document>builder()
                .id("9fd92024-e946-4ef1-80ce-1bab7b3a4f15")
                .value(Document.builder().filename("arrears-statement.pdf").build())
                .build()
        );
        TenancyLicenceTabDetails tenancyLicenceDetails = TenancyLicenceTabDetails.builder()
            .typeOfTenancyLicence("Licence")
            .tenancyLicenceDocuments(tenancyDocuments)
            .build();
        RentArrearsTabDetails rentArrearsDetails = RentArrearsTabDetails.builder()
            .rentAmount("800")
            .rentStatement(rentStatements)
            .build();
        NoticeTabDetails noticeDetails = NoticeTabDetails.builder()
            .noticeServed("Yes")
            .noticeMethod("First class post")
            .noticeDate("10 May 2026")
            .build();
        CaseDetailsTab builtCaseDetailsTab = CaseDetailsTab.builder()
            .tenancyLicenceDetails(tenancyLicenceDetails)
            .rentArrearsDetails(rentArrearsDetails)
            .noticeDetails(noticeDetails)
            .build();

        PossessionClaimResponse draftResponse = PossessionClaimResponse.builder()
            .defendantContactDetails(null)
            .defendantResponses(null)
            .build();

        PCSCase savedDraft = PCSCase.builder()
            .possessionClaimResponse(draftResponse)
            .hasUnsubmittedCaseData(YesOrNo.YES)
            .build();

        PartyEntity defendant = PartyEntity.builder()
            .id(defendantId)
            .build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        lenient().when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId)).thenReturn(defendant);
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim)).thenReturn(true);
        when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim))
            .thenReturn(Optional.of(savedDraft));
        when(possessionClaimMerger.mergeLatestCaseData(caseData, draftResponse, defendantId))
            .thenReturn(draftResponse);
        when(possessionClaimDraftBuilder.buildCaseWithDraft(caseData, draftResponse))
            .thenReturn(PCSCase.builder()
                            .possessionClaimResponse(draftResponse)
                            .build());
        when(caseDetailsTabView.buildCaseDetailsTab(any(PCSCase.class), eq(pcsCaseEntity), eq(false)))
            .thenReturn(builtCaseDetailsTab);

        // When
        PCSCase result = underTest.loadDraft(CASE_REFERENCE, caseData);

        // Then
        assertThat(result).isNotNull();
        assertThat(result.getCaseDetailsTab()).isNotNull();
        assertThat(result.getCaseDetailsTab().getTenancyLicenceDetails()).isEqualTo(tenancyLicenceDetails);
        assertThat(result.getCaseDetailsTab().getRentArrearsDetails()).isEqualTo(rentArrearsDetails);
        assertThat(result.getCaseDetailsTab().getNoticeDetails()).isEqualTo(noticeDetails);
        assertThat(result.getCaseDetailsTab().getTenancyLicenceDetails().getTenancyLicenceDocuments())
            .isEqualTo(tenancyDocuments);
        assertThat(result.getCaseDetailsTab().getRentArrearsDetails().getRentStatement())
            .isEqualTo(rentStatements);
        verify(draftCaseDataService).getUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim);
        verify(possessionClaimDraftBuilder).buildCaseWithDraft(caseData, draftResponse);
        verify(tenancyLicenceView).setCaseFields(result, pcsCaseEntity);
        verify(rentArrearsView).setCaseFields(result, pcsCaseEntity);
        verify(caseDetailsTabView).buildCaseDetailsTab(result, pcsCaseEntity, false);
    }

    @Test
    void shouldUsePropertyAddressWhenAddressSameAsPropertyIsYes() {
        // Given
        String defendantUserId = UUID.randomUUID().toString();

        PartyEntity defendantEntity = PartyEntity.builder()
            .idamId(defendantUserId)
            .firstName("Jane")
            .lastName("Smith")
            .addressSameAsProperty(VerticalYesNo.YES)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();

        PossessionClaimResponse initialResponse = PossessionClaimResponse.builder().build();

        when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim)).thenReturn(false);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId)).thenReturn(defendantEntity);
        when(responseMapper.mapFrom(any(PCSCase.class), eq(defendantEntity))).thenReturn(initialResponse);
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.loadDraft(CASE_REFERENCE, caseData);

        // Then
        verify(responseMapper).mapFrom(any(PCSCase.class), eq(defendantEntity));
    }

    @Test
    void shouldUseDefendantAddressWhenAddressSameAsPropertyIsNotYes() {
        // Given
        String defendantUserId = UUID.randomUUID().toString();

        PartyEntity defendantEntity = PartyEntity.builder()
            .idamId(defendantUserId)
            .firstName("Bob")
            .lastName("Johnson")
            .addressSameAsProperty(VerticalYesNo.NO)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();

        PossessionClaimResponse initialResponse = PossessionClaimResponse.builder().build();

        when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim)).thenReturn(false);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId)).thenReturn(defendantEntity);
        when(responseMapper.mapFrom(any(PCSCase.class), eq(defendantEntity))).thenReturn(initialResponse);
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.loadDraft(CASE_REFERENCE, caseData);

        // Then
        verify(responseMapper).mapFrom(any(PCSCase.class), eq(defendantEntity));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("caseAccessExceptionScenarios")
    void shouldThrowCaseAccessExceptionForInvalidAccess(String scenario, String exceptionMessage) {
        // Given
        String defendantUserId = UUID.randomUUID().toString();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();
        PCSCase caseData = PCSCase.builder().build();

        when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId))
            .thenThrow(new CaseAccessException(exceptionMessage));

        // When / Then
        assertThatThrownBy(() -> underTest.loadDraft(CASE_REFERENCE, caseData))
            .isInstanceOf(CaseAccessException.class)
            .hasMessage(exceptionMessage);
    }

    private static Stream<Arguments> caseAccessExceptionScenarios() {
        return Stream.of(
            Arguments.of("No claim found", "No claim found for this case"),
            Arguments.of("No defendants found", "No defendants associated with this case"),
            Arguments.of("User not defendant", "User is not linked as a defendant on this case")
        );
    }

    @Test
    void shouldCreatePartyWithNullFieldsWhenDefendantDataIsNull() {
        // Given
        String defendantUserId = UUID.randomUUID().toString();

        PartyEntity defendantEntity = PartyEntity.builder()
            .idamId(defendantUserId)
            .firstName(null)
            .lastName(null)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();

        PossessionClaimResponse initialResponse = PossessionClaimResponse.builder().build();

        when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim)).thenReturn(false);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId)).thenReturn(defendantEntity);
        when(responseMapper.mapFrom(any(PCSCase.class), eq(defendantEntity))).thenReturn(initialResponse);
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.loadDraft(CASE_REFERENCE, caseData);

        // Then
        verify(responseMapper).mapFrom(any(PCSCase.class), eq(defendantEntity));
    }

    @ParameterizedTest(name = "phoneNumberProvided={0}, phoneNumber={1}")
    @MethodSource("phoneNumberScenarios")
    void shouldMapDefendantWithVariousPhoneNumberProvided(
        VerticalYesNo phoneNumberProvided,
        String phoneNumber,
        String firstName,
        String lastName
    ) {
        // Given
        String defendantUserId = UUID.randomUUID().toString();

        PartyEntity defendantEntity = PartyEntity.builder()
            .idamId(defendantUserId)
            .firstName(firstName)
            .lastName(lastName)
            .phoneNumberProvided(phoneNumberProvided)
            .phoneNumber(phoneNumber)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();

        PossessionClaimResponse initialResponse = PossessionClaimResponse.builder().build();

        when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim)).thenReturn(false);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId)).thenReturn(defendantEntity);
        when(responseMapper.mapFrom(any(PCSCase.class), eq(defendantEntity))).thenReturn(initialResponse);
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.loadDraft(CASE_REFERENCE, caseData);

        // Then
        verify(responseMapper).mapFrom(any(PCSCase.class), eq(defendantEntity));
    }

    private static Stream<Arguments> phoneNumberScenarios() {
        return Stream.of(
            Arguments.of(VerticalYesNo.YES, "07700900123", "John", "Doe"),
            Arguments.of(VerticalYesNo.NO, null, "Jane", "Smith"),
            Arguments.of(null, null, "Bob", "Johnson")
        );
    }

    @Test
    void shouldPopulateClaimantEnteredDefendantDetailsWhenDraftExists() {
        // Given
        String orgName = "org";
        UUID claimantPartyId = UUID.randomUUID();
        String defendantUserId = UUID.randomUUID().toString();
        UUID defendantId = UUID.randomUUID();
        Party claimantParty = Party.builder().orgName(orgName).build();
        ListValue<Party> claimantPartyListValue = ListValue.<Party>builder().id(claimantPartyId.toString())
            .value(claimantParty).build();
        PCSCase caseData = PCSCase.builder().allClaimants(List.of(claimantPartyListValue)).build();

        // Draft has defendant edits
        PossessionClaimResponse draftResponse = PossessionClaimResponse.builder()
            .defendantContactDetails(DefendantContactDetails.builder()
                                         .party(Party.builder()
                                                    .firstName("Lax")
                                                    .lastName("lax")
                                                    .build())
                                         .build())
            .build();

        PCSCase savedDraft = PCSCase.builder()
            .possessionClaimResponse(draftResponse)
            .build();

        // Original party data from party table
        PartyEntity matchedDefendant = PartyEntity.builder()
            .idamId(defendantUserId)
            .id(defendantId)
            .firstName("Arun")
            .lastName("Kumar")
            .nameKnown(VerticalYesNo.YES)
            .addressKnown(VerticalYesNo.NO)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();

        Party originalParty = Party.builder()
            .firstName("Arun")
            .lastName("Kumar")
            .nameKnown(VerticalYesNo.YES)
            .addressKnown(VerticalYesNo.NO)
            .build();

        when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim)).thenReturn(true);
        when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim))
            .thenReturn(Optional.of(savedDraft));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId)).thenReturn(matchedDefendant);
        when(responseMapper.buildPartyFromEntity(eq(matchedDefendant), any(PCSCase.class))).thenReturn(originalParty);
        when(possessionClaimMerger.mergeLatestCaseData(caseData, draftResponse, defendantId)).thenReturn(draftResponse);
        when(possessionClaimDraftBuilder.buildCaseWithDraft(eq(caseData), any(PossessionClaimResponse.class)))
            .thenReturn(PCSCase.builder()
                            .possessionClaimResponse(draftResponse)
                            .build());

        // When
        underTest.loadDraft(CASE_REFERENCE, caseData);

        // Then
        verify(pcsCaseService).loadCase(CASE_REFERENCE);
        verify(accessValidator).validateAndGetDefendant(pcsCaseEntity, defendantUserId);
        verify(responseMapper).buildPartyFromEntity(eq(matchedDefendant), any(PCSCase.class));
        verify(possessionClaimDraftBuilder).buildCaseWithDraft(eq(caseData), any(PossessionClaimResponse.class));
    }

    @Test
    void shouldThrowExceptionWhenNoDraft() {
        // Given
        String defendantUserId = UUID.randomUUID().toString();
        PCSCase caseData = PCSCase.builder().build();

        PossessionClaimResponse draftResponse = PossessionClaimResponse.builder()
            .defendantContactDetails(null).defendantResponses(null)
            .build();

        lenient().when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim)).thenReturn(true);

        // When
        assertThatThrownBy(() -> underTest.loadDraft(CASE_REFERENCE, caseData))
            .isInstanceOf(DraftNotFoundException.class);

        // Then
        verify(draftCaseDataService).getUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim);
        verify(possessionClaimDraftBuilder, never()).buildCaseWithDraft(eq(caseData),
                                                                        any(PossessionClaimResponse.class));
        verify(possessionClaimMerger, never()).mergeLatestCaseData(any(), any(), any());
    }

    @Test
    void shouldMarkTheResponseCaseAsPrivateLandlordFromTheClaimBeforeBuildingTheTabs() {
        assertThat(caseBuiltForTabs(ClaimantType.PRIVATE_LANDLORD).isPrivateLandlordCase()).isTrue();
    }

    @Test
    void shouldLoadTheClaimantsAnswersFromTheClaimBeforeBuildingTheTabs() {
        PCSCase built = caseBuiltForTabs(ClaimantType.PRIVATE_LANDLORD);

        InOrder inOrder = inOrder(noticeOfPossessionView, tenancyLicenceView, rentArrearsView, caseDetailsTabView);
        inOrder.verify(tenancyLicenceView).setCaseFields(eq(built), any(PcsCaseEntity.class));
        inOrder.verify(noticeOfPossessionView).setCaseFields(eq(built), any(PcsCaseEntity.class));
        inOrder.verify(rentArrearsView).setCaseFields(eq(built), any(PcsCaseEntity.class));
        inOrder.verify(caseDetailsTabView).buildCaseDetailsTab(eq(built), any(PcsCaseEntity.class), eq(false));
    }

    @Test
    void shouldNotMarkTheResponseCaseAsPrivateLandlordForASocialLandlordClaim() {
        assertThat(caseBuiltForTabs(ClaimantType.PROVIDER_OF_SOCIAL_HOUSING).isPrivateLandlordCase()).isFalse();
    }

    private PCSCase caseBuiltForTabs(ClaimantType claimantType) {
        String defendantUserId = UUID.randomUUID().toString();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();
        pcsCaseEntity.setClaims(new ArrayList<>(List.of(ClaimEntity.builder().claimantType(claimantType).build())));

        when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(defendantResponseRepository.existsByClaimPcsCaseCaseReferenceAndPartyIdamId(
            CASE_REFERENCE, defendantUserId)).thenReturn(true);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId))
            .thenReturn(PartyEntity.builder().idamId(defendantUserId).build());

        underTest.loadDraft(CASE_REFERENCE, PCSCase.builder().build());

        ArgumentCaptor<PCSCase> built = ArgumentCaptor.forClass(PCSCase.class);
        verify(caseDetailsTabView).buildCaseDetailsTab(built.capture(), eq(pcsCaseEntity), eq(false));
        return built.getValue();
    }

    @Test
    void shouldReturnSubmittedStatusWhenResponseAlreadySubmitted() {
        // Given
        String defendantUserId = UUID.randomUUID().toString();
        PartyEntity defendantEntity = PartyEntity.builder().idamId(defendantUserId).build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();

        when(securityContextService.getCurrentUserId()).thenReturn(defendantUserId);
        when(defendantResponseRepository.existsByClaimPcsCaseCaseReferenceAndPartyIdamId(
            CASE_REFERENCE, defendantUserId))
            .thenReturn(true);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, defendantUserId)).thenReturn(defendantEntity);

        // When
        PCSCase result = underTest.loadDraft(CASE_REFERENCE, PCSCase.builder().build());

        // Then
        assertThat(result.getPossessionClaimResponse().getDefendantResponses().getStatus())
            .isEqualTo(DefendantResponseStatus.SUBMITTED);
    }

    @Test
    void shouldNotTreatResponseAsSubmittedWhenCurrentUserIdIsNull() {
        // Given
        PartyEntity defendantEntity = PartyEntity.builder().build();
        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().build();

        when(securityContextService.getCurrentUserId()).thenReturn(null);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(accessValidator.validateAndGetDefendant(pcsCaseEntity, null)).thenReturn(defendantEntity);
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, respondPossessionClaim)).thenReturn(false);
        when(responseMapper.mapFrom(any(PCSCase.class), eq(defendantEntity)))
            .thenReturn(PossessionClaimResponse.builder().build());

        // When
        PCSCase result = underTest.loadDraft(CASE_REFERENCE, PCSCase.builder().build());

        // Then
        assertThat(result.getPossessionClaimResponse().getDefendantResponses()).isNull();
    }

    @Test
    void supports_WithCitizenUser_ReturnsTrue() {
        // when / then
        assertThat(underTest.supports(List.of(UserRole.CITIZEN.getRole()))).isTrue();
    }

    @Test
    void supports_WithNonCitizenUser_ReturnsFalse() {
        // when / then
        assertThat(underTest.supports(List.of(UserRole.DEFENDANT_SOLICITOR.getRole()))).isFalse();
    }
}
