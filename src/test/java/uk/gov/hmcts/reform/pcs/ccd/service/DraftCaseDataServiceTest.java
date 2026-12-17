package uk.gov.hmcts.reform.pcs.ccd.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.DraftCaseDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantResponses;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.PossessionClaimResponse;
import uk.gov.hmcts.reform.pcs.exception.DraftVersionConflictException;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.exception.OrganisationDetailsException;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.DraftCaseDataRepository;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.exception.UnsubmittedDataException;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DraftCaseDataServiceTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final String USER_ID = UUID.randomUUID().toString();
    private static final String OWNER_ORGANISATION_ID = "QKLHPMU";
    private static final EventId PARTY_OWNED_EVENT = EventId.resumePossessionClaim;

    @Mock
    private DraftCaseDataRepository draftCaseDataRepository;
    @Mock
    private OrganisationService organisationService;
    @Mock
    private ObjectMapper objectMapper;
    @Mock
    private DraftCaseJsonMerger draftCaseJsonMerger;
    @Mock
    private SecurityContextService securityContextService;
    @Captor
    private ArgumentCaptor<DraftCaseDataEntity> unsubmittedCaseDataEntityCaptor;

    /** A user-owned journey: these tests cover lookup mechanics rather than who owns the draft. */
    private final EventId eventId = EventId.respondPossessionClaim;

    private DraftCaseDataService underTest;

    @BeforeEach
    void setUp() {
        underTest = new DraftCaseDataService(
            draftCaseDataRepository,
            organisationService,
            objectMapper,
            draftCaseJsonMerger,
            securityContextService,
            new TransactionTemplate(mock(PlatformTransactionManager.class))
        );
    }

    @Test
    void shouldReturnEachDocumentUrlOnceFromTheDraftsTheUserOrTheirOrganisationOwns() throws JsonProcessingException {
        // Given
        String claimDraft = """
            {"first": {"document_url": "http://dm-store/documents/abc"},
             "tab": {"copy": {"document_url": "http://dm-store/documents/abc"}}}""";
        String responseDraft = """
            {"second": [{"value": {"document": {"document_url": "http://dm-store/documents/def"}}}]}""";
        when(securityContextService.getCurrentUserId()).thenReturn(USER_ID);
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn("ORG1");
        when(draftCaseDataRepository.findCaseDataOwnedBy(CASE_REFERENCE, USER_ID, "ORG1"))
            .thenReturn(List.of(claimDraft, responseDraft));
        when(objectMapper.readTree(claimDraft)).thenReturn(new ObjectMapper().readTree(claimDraft));
        when(objectMapper.readTree(responseDraft)).thenReturn(new ObjectMapper().readTree(responseDraft));

        // When
        List<String> urls = underTest.getOwnDraftDocumentUrls(CASE_REFERENCE);

        // Then
        assertThat(urls).containsExactly("http://dm-store/documents/abc", "http://dm-store/documents/def");
    }

    @Test
    void shouldReturnTheDraftDocumentUrlsOfALegacyUserWithANumericIdamId() throws JsonProcessingException {
        // Given
        String legacyUserId = "123456";
        String draft = """
            {"first": {"document_url": "http://dm-store/documents/abc"}}""";
        when(securityContextService.getCurrentUserId()).thenReturn(legacyUserId);
        when(draftCaseDataRepository.findCaseDataOwnedBy(CASE_REFERENCE, legacyUserId, null))
            .thenReturn(List.of(draft));
        when(objectMapper.readTree(draft)).thenReturn(new ObjectMapper().readTree(draft));

        // When
        List<String> urls = underTest.getOwnDraftDocumentUrls(CASE_REFERENCE);

        // Then
        assertThat(urls).containsExactly("http://dm-store/documents/abc");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void shouldReturnNoDraftDocumentUrlsForACallerWithoutAnIdamUserId(String userId) {
        // Given
        when(securityContextService.getCurrentUserId()).thenReturn(userId);

        // When
        List<String> urls = underTest.getOwnDraftDocumentUrls(CASE_REFERENCE);

        // Then
        assertThat(urls).isEmpty();
        verifyNoInteractions(draftCaseDataRepository);
    }

    @Test
    void shouldGetUnsubmittedCaseData() throws JsonProcessingException {
        // Given
        String unsubmittedCaseDataJson = "case data json";
        DraftCaseDataEntity draftCaseDataEntity = mock(DraftCaseDataEntity.class);
        PCSCase expectedUnsubmittedCaseData = mock(PCSCase.class);

        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID))
            .thenReturn(Optional.of(draftCaseDataEntity));
        when(draftCaseDataEntity.getCaseData()).thenReturn(unsubmittedCaseDataJson);
        when(objectMapper.readValue(unsubmittedCaseDataJson, PCSCase.class)).thenReturn(expectedUnsubmittedCaseData);
        UserInfo userInfo = UserInfo.builder()
            .uid(USER_ID)
            .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // When
        Optional<PCSCase> unsubmittedCaseData = underTest.getUnsubmittedCaseData(CASE_REFERENCE, eventId);

        // Then
        assertThat(unsubmittedCaseData).contains(expectedUnsubmittedCaseData);
        verify(expectedUnsubmittedCaseData).setHasUnsubmittedCaseData(YesOrNo.YES);
    }

    @Test
    void shouldReturnEmptyWhenNoUnsubmittedCaseData() {
        // Given
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID))
            .thenReturn(Optional.empty());
        UserInfo userInfo = UserInfo.builder()
            .uid(USER_ID)
            .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // When
        Optional<PCSCase> unsubmittedCaseData = underTest.getUnsubmittedCaseData(CASE_REFERENCE, eventId);

        // Then
        assertThat(unsubmittedCaseData).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldReturnWhetherUnsubmittedCaseDataExists(boolean repositoryDataExists) {
        // Given
        when(draftCaseDataRepository
                 .existsByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                     CASE_REFERENCE, eventId, USER_ID))
            .thenReturn(repositoryDataExists);
        UserInfo userInfo = UserInfo.builder()
            .uid(USER_ID)
            .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // When
        boolean hasUnsubmittedCaseData = underTest.hasUnsubmittedCaseData(CASE_REFERENCE, eventId);

        // Then
        assertThat(hasUnsubmittedCaseData).isEqualTo(repositoryDataExists);
    }

    @Test
    void shouldFindUnsubmittedCaseDataForNonUuidIdamUid() {
        // Given
        when(draftCaseDataRepository
                 .existsByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                CASE_REFERENCE, eventId, "7667"))
            .thenReturn(true);
        UserInfo userInfo = UserInfo.builder()
            .uid("7667")
            .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.toUserId("7667")).thenReturn("7667");

        // When
        boolean hasUnsubmittedCaseData = underTest.hasUnsubmittedCaseData(CASE_REFERENCE, eventId);

        // Then
        assertThat(hasUnsubmittedCaseData).isTrue();
    }

    @Test
    void shouldSaveNewUnsubmittedCaseData() throws JsonProcessingException {
        // Given
        String caseDataJson = "case data json";
        PCSCase caseData = mock(PCSCase.class);
        when(objectMapper.writeValueAsString(caseData)).thenReturn(caseDataJson);
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID))
            .thenReturn(Optional.empty());
        when(draftCaseDataRepository.save(any(DraftCaseDataEntity.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        UserInfo userInfo = UserInfo.builder()
            .uid(USER_ID)
            .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // When
        underTest.patchUnsubmittedEventData(CASE_REFERENCE, caseData, eventId);

        // Then
        verify(draftCaseDataRepository).save(unsubmittedCaseDataEntityCaptor.capture());
        DraftCaseDataEntity savedEntity = unsubmittedCaseDataEntityCaptor.getValue();

        assertThat(savedEntity.getCaseReference()).isEqualTo(CASE_REFERENCE);
        assertThat(savedEntity.getCaseData()).isEqualTo(caseDataJson);
        assertThat(savedEntity.getIdamUserId()).isEqualTo(USER_ID);
    }

    @Test
    void shouldPatchUnsubmittedCaseDataWithJson() {
        // Given
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID))
            .thenReturn(Optional.empty());
        when(draftCaseDataRepository.save(any(DraftCaseDataEntity.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        UserInfo userInfo = UserInfo.builder()
            .uid(USER_ID)
            .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        String caseDataJson = "case data json";
        // When
        underTest.patchUnsubmittedCaseData(CASE_REFERENCE, eventId, caseDataJson);

        // Then
        verify(draftCaseDataRepository).save(unsubmittedCaseDataEntityCaptor.capture());
        DraftCaseDataEntity savedEntity = unsubmittedCaseDataEntityCaptor.getValue();

        assertThat(savedEntity.getCaseReference()).isEqualTo(CASE_REFERENCE);
        assertThat(savedEntity.getCaseData()).isEqualTo(caseDataJson);
    }

    @Test
    void shouldUpdateExistingUnsubmittedCaseData() throws JsonProcessingException {
        // Given
        String existingCaseDataJson = "existing case data json";
        String newCaseDataJson = "new case data json";
        String mergedCaseDataJson = "merged case data JSON";

        PCSCase newCaseData = mock(PCSCase.class);
        when(objectMapper.writeValueAsString(newCaseData)).thenReturn(newCaseDataJson);

        DraftCaseDataEntity draftCaseDataEntity = mock(DraftCaseDataEntity.class);
        when(draftCaseDataEntity.getCaseData()).thenReturn(existingCaseDataJson);

        when(draftCaseJsonMerger.mergeJson(existingCaseDataJson, newCaseDataJson)).thenReturn(mergedCaseDataJson);

        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID))
            .thenReturn(Optional.of(draftCaseDataEntity));
        when(draftCaseDataRepository.save(any(DraftCaseDataEntity.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        UserInfo userInfo = UserInfo.builder()
            .uid(USER_ID)
            .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // When
        underTest.patchUnsubmittedEventData(CASE_REFERENCE, newCaseData, eventId);

        // Then
        verify(draftCaseDataRepository).save(unsubmittedCaseDataEntityCaptor.capture());
        DraftCaseDataEntity savedEntity = unsubmittedCaseDataEntityCaptor.getValue();

        assertThat(savedEntity).isSameAs(draftCaseDataEntity);
        verify(draftCaseDataEntity).setCaseData(mergedCaseDataJson);
    }

    @Test
    void shouldThrowWhenNoDraftExistsForSave() throws JsonProcessingException {
        // Given
        PCSCase caseData = mock(PCSCase.class);
        UserInfo userInfo = UserInfo.builder()
            .uid(USER_ID)
            .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        when(objectMapper.writeValueAsString(caseData)).thenReturn("case data json");
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID))
            .thenReturn(Optional.empty());

        // When / Then
        assertThatThrownBy(() -> underTest.saveUnsubmittedEventData(CASE_REFERENCE, caseData, eventId))
            .isInstanceOf(UnsubmittedDataException.class)
            .hasMessageContaining("No draft found");

        verify(draftCaseDataRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldReplaceExistingUnsubmittedEventData() throws JsonProcessingException {
        // Given
        String newCaseDataJson = "new case data json";
        PCSCase newCaseData = mock(PCSCase.class);
        when(objectMapper.writeValueAsString(newCaseData)).thenReturn(newCaseDataJson);

        DraftCaseDataEntity draftCaseDataEntity = mock(DraftCaseDataEntity.class);

        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID))
            .thenReturn(Optional.of(draftCaseDataEntity));
        when(draftCaseDataRepository.saveAndFlush(any(DraftCaseDataEntity.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        UserInfo userInfo = UserInfo.builder()
            .uid(USER_ID)
            .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // When
        underTest.saveUnsubmittedEventData(CASE_REFERENCE, newCaseData, eventId);

        // Then
        verify(draftCaseDataRepository).saveAndFlush(unsubmittedCaseDataEntityCaptor.capture());
        DraftCaseDataEntity savedEntity = unsubmittedCaseDataEntityCaptor.getValue();

        assertThat(savedEntity).isSameAs(draftCaseDataEntity);
        verify(draftCaseDataEntity).setCaseData(newCaseDataJson);
    }

    @Test
    void shouldDeleteUnsubmittedDataByCaseReference() {
        // given
        UserInfo userInfo = UserInfo.builder()
            .uid(USER_ID)
            .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // When
        underTest.deleteUnsubmittedCaseData(CASE_REFERENCE, eventId);

        // Then
        verify(draftCaseDataRepository)
            .deleteByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                CASE_REFERENCE, eventId, USER_ID);
    }

    @Test
    void shouldDeleteUnsubmittedDataWhenInitiatedBySystemUser() {
        // Given
        DraftCaseDataEntity draftCaseDataEntity =
                mock(DraftCaseDataEntity.class);
        when(draftCaseDataRepository.findByCaseReferenceAndEventId(CASE_REFERENCE, eventId))
            .thenReturn(List.of(draftCaseDataEntity));
        // When
        underTest.deleteUnsubmittedCaseDataBySystemUser(CASE_REFERENCE, eventId);

        // Then
        verify(draftCaseDataRepository).delete(draftCaseDataEntity);
    }

    @Test
    void shouldDeleteUnsubmittedDataByCaseReferenceAndPartyId() {
        // given
        UUID partyId = UUID.randomUUID();
        String orgId = UUID.randomUUID().toString();

        // When
        underTest.deleteUnsubmittedCaseData(CASE_REFERENCE, eventId, partyId, orgId);

        // Then
        verify(draftCaseDataRepository)
            .deleteByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(CASE_REFERENCE, eventId,
                                                                        orgId, partyId);
    }

    @Test
    void shouldThrowExceptionForJsonExceptionWhenReading() throws JsonProcessingException {
        // Given
        String unsubmittedCaseDataJson = "case data json";
        DraftCaseDataEntity draftCaseDataEntity = mock(DraftCaseDataEntity.class);

        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID))
            .thenReturn(Optional.of(draftCaseDataEntity));
        when(draftCaseDataEntity.getCaseData()).thenReturn(unsubmittedCaseDataJson);

        JsonProcessingException jsonProcessingException = mock(JsonProcessingException.class);
        when(objectMapper.readValue(unsubmittedCaseDataJson, PCSCase.class)).thenThrow(jsonProcessingException);
        UserInfo userInfo = UserInfo.builder()
            .uid(USER_ID)
            .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // Then
        assertThatThrownBy(() -> underTest.getUnsubmittedCaseData(CASE_REFERENCE, eventId))
            .isInstanceOf(UnsubmittedDataException.class)
            .hasMessage("Failed to read saved answers")
            .hasCause(jsonProcessingException);
    }

    @Test
    void shouldThrowExceptionForJsonExceptionWhenSaving() throws JsonProcessingException {
        // Given
        PCSCase caseData = mock(PCSCase.class);
        JsonProcessingException jsonProcessingException = mock(JsonProcessingException.class);
        when(objectMapper.writeValueAsString(caseData)).thenThrow(jsonProcessingException);
        UserInfo userInfo = UserInfo.builder()
            .uid(USER_ID)
            .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // Then
        assertThatThrownBy(() -> underTest.patchUnsubmittedEventData(CASE_REFERENCE, caseData, eventId))
           .isInstanceOf(UnsubmittedDataException.class)
            .hasMessage("Failed to save answers")
            .hasCause(jsonProcessingException);

    }

    @Test
    void shouldGetUnsubmittedCaseDataForPartyId() throws JsonProcessingException {
        // Given
        String unsubmittedCaseDataJson = "case data json";
        DraftCaseDataEntity draftCaseDataEntity = mock(DraftCaseDataEntity.class);
        PCSCase expectedUnsubmittedCaseData = mock(PCSCase.class);
        UUID partyId = UUID.randomUUID();
        String organisationId = UUID.randomUUID().toString();

        when(draftCaseDataRepository
                 .findByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(CASE_REFERENCE, eventId,
                                                                           organisationId, partyId))
            .thenReturn(Optional.of(draftCaseDataEntity));
        when(draftCaseDataEntity.getCaseData()).thenReturn(unsubmittedCaseDataJson);
        when(objectMapper.readValue(unsubmittedCaseDataJson, PCSCase.class)).thenReturn(expectedUnsubmittedCaseData);

        // When
        Optional<PCSCase> unsubmittedCaseData = underTest.getUnsubmittedCaseData(CASE_REFERENCE, eventId, partyId,
                                                                                 organisationId);

        // Then
        assertThat(unsubmittedCaseData).contains(expectedUnsubmittedCaseData);
        verify(expectedUnsubmittedCaseData).setHasUnsubmittedCaseData(YesOrNo.YES);
    }

    @Test
    void shouldReturnEmptyWhenNoUnsubmittedCaseDataForPartyId() {
        // Given
        UUID partyId = UUID.randomUUID();
        String organisationId = UUID.randomUUID().toString();
        when(draftCaseDataRepository
                 .findByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(CASE_REFERENCE, eventId,
                                                                           organisationId, partyId))
            .thenReturn(Optional.empty());

        // When
        Optional<PCSCase> unsubmittedCaseData = underTest.getUnsubmittedCaseData(CASE_REFERENCE, eventId, partyId,
                                                                                 organisationId);

        // Then
        assertThat(unsubmittedCaseData).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldReturnWhetherUnsubmittedCaseDataExistsForPartyId(boolean repositoryDataExists) {
        // Given
        UUID partyId = UUID.randomUUID();
        String organisationId = UUID.randomUUID().toString();
        when(draftCaseDataRepository
                 .existsByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(CASE_REFERENCE, eventId,
                                                                             organisationId, partyId))
            .thenReturn(repositoryDataExists);

        // When
        boolean hasUnsubmittedCaseData = underTest.hasUnsubmittedCaseData(CASE_REFERENCE, eventId, partyId,
                                                                          organisationId);

        // Then
        assertThat(hasUnsubmittedCaseData).isEqualTo(repositoryDataExists);
    }

    @Test
    void shouldSaveNewUnsubmittedCaseData_WithPartyId() throws JsonProcessingException {
        // Given
        String caseDataJson = "case data json";
        PCSCase caseData = mock(PCSCase.class);
        UUID partyId = UUID.randomUUID();
        String organisationId = UUID.randomUUID().toString();
        when(objectMapper.writeValueAsString(caseData)).thenReturn(caseDataJson);
        when(draftCaseDataRepository
                 .findByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(CASE_REFERENCE, eventId,
                                                                           organisationId, partyId))
            .thenReturn(Optional.empty());
        when(draftCaseDataRepository.save(any(DraftCaseDataEntity.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        UserInfo userInfo = UserInfo.builder()
            .uid(USER_ID)
            .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // When
        underTest.patchUnsubmittedEventData(CASE_REFERENCE, caseData, eventId, partyId, organisationId);

        // Then
        verify(draftCaseDataRepository).save(unsubmittedCaseDataEntityCaptor.capture());
        DraftCaseDataEntity savedEntity = unsubmittedCaseDataEntityCaptor.getValue();

        assertThat(savedEntity.getCaseReference()).isEqualTo(CASE_REFERENCE);
        assertThat(savedEntity.getCaseData()).isEqualTo(caseDataJson);
        assertThat(savedEntity.getOrganisationId()).isEqualTo(organisationId);
        assertThat(savedEntity.getPartyId()).isEqualTo(partyId);
    }

    @Test
    void shouldUpdateExistingUnsubmittedCaseDataWithPartId() throws JsonProcessingException {
        // Given
        String existingCaseDataJson = "existing case data json";
        String newCaseDataJson = "new case data json";
        String mergedCaseDataJson = "merged case data JSON";
        UUID partyId = UUID.randomUUID();
        String organisationId = UUID.randomUUID().toString();
        PCSCase newCaseData = mock(PCSCase.class);
        when(objectMapper.writeValueAsString(newCaseData)).thenReturn(newCaseDataJson);

        DraftCaseDataEntity draftCaseDataEntity = mock(DraftCaseDataEntity.class);
        when(draftCaseDataEntity.getCaseData()).thenReturn(existingCaseDataJson);

        when(draftCaseJsonMerger.mergeJson(existingCaseDataJson, newCaseDataJson)).thenReturn(mergedCaseDataJson);

        when(draftCaseDataRepository
                 .findByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(CASE_REFERENCE, eventId,
                                                                           organisationId, partyId))
            .thenReturn(Optional.of(draftCaseDataEntity));
        when(draftCaseDataRepository.save(any(DraftCaseDataEntity.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
        UserInfo userInfo = UserInfo.builder()
            .uid(USER_ID)
            .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // When
        underTest.patchUnsubmittedEventData(CASE_REFERENCE, newCaseData, eventId, partyId, organisationId);

        // Then
        verify(draftCaseDataRepository).save(unsubmittedCaseDataEntityCaptor.capture());
        DraftCaseDataEntity savedEntity = unsubmittedCaseDataEntityCaptor.getValue();

        assertThat(savedEntity).isSameAs(draftCaseDataEntity);
        verify(draftCaseDataEntity).setCaseData(mergedCaseDataJson);
    }

    @Test
    void shouldThrowExceptionForJsonExceptionWhenSaving_WithPartyId() throws JsonProcessingException {
        // Given
        PCSCase caseData = mock(PCSCase.class);
        JsonProcessingException jsonProcessingException = mock(JsonProcessingException.class);
        when(objectMapper.writeValueAsString(caseData)).thenThrow(jsonProcessingException);
        UUID partyId = UUID.randomUUID();
        String organisationId = UUID.randomUUID().toString();

        // Then
        assertThatThrownBy(() -> underTest.patchUnsubmittedEventData(CASE_REFERENCE, caseData, eventId, partyId,
                                                                     organisationId))
            .isInstanceOf(UnsubmittedDataException.class)
            .hasMessage("Failed to save answers")
            .hasCause(jsonProcessingException);
    }

    @Test
    void shouldPatchUnsubmittedCaseData_WithPartyId() {
        // Given
        String existingJson = "existing json";
        UUID partyId = UUID.randomUUID();
        String organisationId = UUID.randomUUID().toString();
        DraftCaseDataEntity draftCaseDataEntity = mock(DraftCaseDataEntity.class);

        when(draftCaseDataEntity.getCaseData()).thenReturn(existingJson);

        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(
            CASE_REFERENCE, eventId, organisationId, partyId))
            .thenReturn(Optional.of(draftCaseDataEntity));
        String patchJson = "patch json";
        UserInfo userInfo = UserInfo.builder()
            .uid(USER_ID)
            .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // When
        underTest.patchUnsubmittedEventData(CASE_REFERENCE, patchJson, eventId, partyId, organisationId);

        // Then
        verify(draftCaseDataEntity).getCaseData();
        verify(draftCaseDataEntity).setCaseData(any()); // safer than strict match here
        verify(draftCaseDataRepository).save(draftCaseDataEntity);
    }

    @Test
    void shouldThrowWhenNoDraftExistsForSave_WithPartyId() throws JsonProcessingException {
        // Given
        PCSCase caseData = mock(PCSCase.class);
        UUID partyId = UUID.randomUUID();
        String organisationId = UUID.randomUUID().toString();
        when(objectMapper.writeValueAsString(caseData)).thenReturn("case data json");

        when(draftCaseDataRepository
                 .findByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(CASE_REFERENCE, eventId,
                                                                           organisationId, partyId))
            .thenReturn(Optional.empty());

        // When / Then
        assertThatThrownBy(() -> underTest.saveUnsubmittedEventData(CASE_REFERENCE, caseData, eventId, partyId,
                                                                    organisationId))
            .isInstanceOf(UnsubmittedDataException.class)
            .hasMessageContaining("No draft found");

        verify(draftCaseDataRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldReplaceExistingUnsubmittedEventData_WithPartyId() throws JsonProcessingException {

        // Given
        String newCaseDataJson = "new case data json";
        UUID partyId = UUID.randomUUID();
        String organisationId = UUID.randomUUID().toString();

        PCSCase newCaseData = mock(PCSCase.class);

        when(objectMapper.writeValueAsString(newCaseData)).thenReturn(newCaseDataJson);

        DraftCaseDataEntity draftCaseDataEntity = mock(DraftCaseDataEntity.class);

        when(draftCaseDataRepository
                 .findByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(CASE_REFERENCE, eventId,
                                                                           organisationId, partyId))
            .thenReturn(Optional.of(draftCaseDataEntity));

        when(draftCaseDataRepository.saveAndFlush(any(DraftCaseDataEntity.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        // When
        underTest.saveUnsubmittedEventData(CASE_REFERENCE, newCaseData, eventId, partyId, organisationId);

        // Then
        verify(draftCaseDataRepository).saveAndFlush(unsubmittedCaseDataEntityCaptor.capture());

        DraftCaseDataEntity savedEntity = unsubmittedCaseDataEntityCaptor.getValue();

        assertThat(savedEntity).isSameAs(draftCaseDataEntity);

        verify(draftCaseDataEntity).setCaseData(newCaseDataJson);
    }

    @Test
    void shouldFindDraftByOwningOrganisationForClaimJourney() throws JsonProcessingException {
        // Given
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        String draftJson = "colleague draft json";
        DraftCaseDataEntity colleagueDraft = mock(DraftCaseDataEntity.class);
        PCSCase expected = mock(PCSCase.class);

        when(organisationService.requireOrganisationIdForCurrentUser()).thenReturn(OWNER_ORGANISATION_ID);
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(
            CASE_REFERENCE, PARTY_OWNED_EVENT, OWNER_ORGANISATION_ID)).thenReturn(Optional.of(colleagueDraft));
        when(colleagueDraft.getCaseData()).thenReturn(draftJson);
        when(objectMapper.readValue(draftJson, PCSCase.class)).thenReturn(expected);

        // When
        Optional<PCSCase> unsubmittedCaseData = underTest.getUnsubmittedCaseData(CASE_REFERENCE, PARTY_OWNED_EVENT);

        // Then
        assertThat(unsubmittedCaseData).contains(expected);
    }

    @Test
    void shouldReportNoMeaningfulRespondDraftForPartyWhenNoDraftExists() {
        // Given
        UUID partyId = UUID.randomUUID();
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(
            CASE_REFERENCE, eventId, OWNER_ORGANISATION_ID, partyId)).thenReturn(Optional.empty());

        // When
        boolean hasMeaningfulRespondDraft =
            underTest.hasMeaningfulRespondDraft(CASE_REFERENCE, eventId, partyId, OWNER_ORGANISATION_ID);

        // Then
        assertThat(hasMeaningfulRespondDraft).isFalse();
    }

    @Test
    void shouldReportMeaningfulRespondDraftForPartyWhenDraftHasDefendantResponses() throws JsonProcessingException {
        // Given
        UUID partyId = UUID.randomUUID();
        String draftJson = "draft json";
        DraftCaseDataEntity draftCaseDataEntity = mock(DraftCaseDataEntity.class);
        PCSCase draftCaseData = mock(PCSCase.class);
        PossessionClaimResponse possessionClaimResponse = mock(PossessionClaimResponse.class);

        DefendantResponses defendantResponses = mock(DefendantResponses.class);

        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(
            CASE_REFERENCE, eventId, OWNER_ORGANISATION_ID, partyId)).thenReturn(Optional.of(draftCaseDataEntity));
        when(draftCaseDataEntity.getCaseData()).thenReturn(draftJson);
        when(objectMapper.readValue(draftJson, PCSCase.class)).thenReturn(draftCaseData);
        when(draftCaseData.getPossessionClaimResponse()).thenReturn(possessionClaimResponse);
        when(possessionClaimResponse.getDefendantResponses()).thenReturn(defendantResponses);

        // When
        boolean hasMeaningfulRespondDraft =
            underTest.hasMeaningfulRespondDraft(CASE_REFERENCE, eventId, partyId, OWNER_ORGANISATION_ID);

        // Then
        assertThat(hasMeaningfulRespondDraft).isTrue();
    }

    @Test
    void shouldReportNoMeaningfulRespondDraftForPartyWhenDraftHasNoDefendantResponses()
        throws JsonProcessingException {

        // Given
        UUID partyId = UUID.randomUUID();
        String draftJson = "draft json";
        DraftCaseDataEntity draftCaseDataEntity = mock(DraftCaseDataEntity.class);
        PCSCase draftCaseData = mock(PCSCase.class);
        PossessionClaimResponse possessionClaimResponse = mock(PossessionClaimResponse.class);

        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(
            CASE_REFERENCE, eventId, OWNER_ORGANISATION_ID, partyId)).thenReturn(Optional.of(draftCaseDataEntity));
        when(draftCaseDataEntity.getCaseData()).thenReturn(draftJson);
        when(objectMapper.readValue(draftJson, PCSCase.class)).thenReturn(draftCaseData);
        when(draftCaseData.getPossessionClaimResponse()).thenReturn(possessionClaimResponse);
        when(possessionClaimResponse.getDefendantResponses()).thenReturn(null);

        // When
        boolean hasMeaningfulRespondDraft =
            underTest.hasMeaningfulRespondDraft(CASE_REFERENCE, eventId, partyId, OWNER_ORGANISATION_ID);

        // Then
        assertThat(hasMeaningfulRespondDraft).isFalse();
    }

    @Test
    void shouldReportUnsubmittedDataExistsForAnyMemberOfTheOwningFirm() {
        // Given
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        when(organisationService.requireOrganisationIdForCurrentUser()).thenReturn(OWNER_ORGANISATION_ID);
        when(draftCaseDataRepository.existsByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(
            CASE_REFERENCE, PARTY_OWNED_EVENT, OWNER_ORGANISATION_ID)).thenReturn(true);

        // When / Then
        assertThat(underTest.hasUnsubmittedCaseData(CASE_REFERENCE, PARTY_OWNED_EVENT)).isTrue();
    }

    @Test
    void shouldStampOwningOrganisationOnNewClaimDraft() {
        // Given
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        when(organisationService.requireOrganisationIdForCurrentUser()).thenReturn(OWNER_ORGANISATION_ID);
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(
            CASE_REFERENCE, PARTY_OWNED_EVENT, OWNER_ORGANISATION_ID)).thenReturn(Optional.empty());
        when(draftCaseDataRepository.save(any(DraftCaseDataEntity.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        // When
        underTest.patchUnsubmittedCaseData(CASE_REFERENCE, PARTY_OWNED_EVENT, "case data json");

        // Then
        verify(draftCaseDataRepository).save(unsubmittedCaseDataEntityCaptor.capture());
        DraftCaseDataEntity savedEntity = unsubmittedCaseDataEntityCaptor.getValue();

        assertThat(savedEntity.getOrganisationId()).isEqualTo(OWNER_ORGANISATION_ID);
        assertThat(savedEntity.getIdamUserId()).isEqualTo(USER_ID);
    }

    @Test
    void shouldDeleteClaimDraftByOwningOrganisation() {
        // Given
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        when(organisationService.requireOrganisationIdForCurrentUser()).thenReturn(OWNER_ORGANISATION_ID);

        // When
        underTest.deleteUnsubmittedCaseData(CASE_REFERENCE, PARTY_OWNED_EVENT);

        // Then
        verify(draftCaseDataRepository)
            .deleteByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(
                CASE_REFERENCE, PARTY_OWNED_EVENT, OWNER_ORGANISATION_ID);
    }

    @Test
    void shouldKeepDraftPrivateToTheUserWhenTheyHaveNoOrganisation() {
        // Given a citizen, who belongs to no organisation
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        when(organisationService.requireOrganisationIdForCurrentUser()).thenReturn(null);
        when(draftCaseDataRepository
            .existsByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, PARTY_OWNED_EVENT, USER_ID)).thenReturn(true);

        // When / Then
        assertThat(underTest.hasUnsubmittedCaseData(CASE_REFERENCE, PARTY_OWNED_EVENT)).isTrue();
        verify(draftCaseDataRepository, never())
            .existsByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(anyLong(), any(), any());
    }

    /**
     * The legal representative journey writes drafts for the same case, event and organisation but
     * with a party. The claim journey must not pick those up: it would surface a defendant's answers
     * on the claimant side, and a firm representing two defendants would make the lookup non-unique.
     */
    @Test
    void shouldNotReadALegalRepresentativePartyDraftFromTheClaimJourney() {
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        when(organisationService.requireOrganisationIdForCurrentUser()).thenReturn(OWNER_ORGANISATION_ID);
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(
            CASE_REFERENCE, PARTY_OWNED_EVENT, OWNER_ORGANISATION_ID)).thenReturn(Optional.empty());

        assertThat(underTest.getUnsubmittedCaseData(CASE_REFERENCE, PARTY_OWNED_EVENT)).isEmpty();

        verify(draftCaseDataRepository)
            .existsByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                CASE_REFERENCE, PARTY_OWNED_EVENT, USER_ID);
    }

    @Test
    void shouldFailRatherThanSilentlyKeepTheDraftToOneUserWhenTheOrganisationCannotBeResolved() {
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        when(organisationService.requireOrganisationIdForCurrentUser())
            .thenThrow(new OrganisationDetailsException("rd-professional unavailable", new RuntimeException()));

        assertThatThrownBy(() -> underTest.getUnsubmittedCaseData(CASE_REFERENCE, PARTY_OWNED_EVENT))
            .isInstanceOf(UnsubmittedDataException.class);

        verifyNoInteractions(draftCaseDataRepository);
    }

    @Test
    void shouldKeepTheDraftUserKeyedWhenAProfessionalGenuinelyHasNoOrganisation() {
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        when(organisationService.requireOrganisationIdForCurrentUser()).thenReturn(null);
        when(draftCaseDataRepository
            .existsByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, PARTY_OWNED_EVENT, USER_ID)).thenReturn(true);

        assertThat(underTest.hasUnsubmittedCaseData(CASE_REFERENCE, PARTY_OWNED_EVENT)).isTrue();
    }

    /**
     * "A draft exists" and "here is the draft" must agree. They read the same rows or a caller can
     * be told a draft is there and then handed nothing - which is what a party-scoped draft matching
     * the party-less existence check would do.
     */
    @Test
    void shouldNotReportADraftExistsThatTheLookupWouldRefuseToReturn() {
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        when(organisationService.requireOrganisationIdForCurrentUser()).thenReturn(null);

        assertThat(underTest.hasUnsubmittedCaseData(CASE_REFERENCE, PARTY_OWNED_EVENT)).isFalse();

        verify(draftCaseDataRepository)
            .existsByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                CASE_REFERENCE, PARTY_OWNED_EVENT, USER_ID);
    }

    @Test
    void shouldNotAskRdProfessionalForACitizen() {
        when(securityContextService.getCurrentUserDetails()).thenReturn(
            UserInfo.builder().uid(USER_ID).roles(List.of(UserRole.CITIZEN.getRole())).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        when(draftCaseDataRepository
            .existsByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, PARTY_OWNED_EVENT, USER_ID)).thenReturn(true);

        assertThat(underTest.hasUnsubmittedCaseData(CASE_REFERENCE, PARTY_OWNED_EVENT)).isTrue();

        verify(organisationService, never()).getOrganisationIdForCurrentUser();
    }

    @Test
    void shouldAdoptADraftSavedBeforeOrganisationKeying() throws JsonProcessingException {
        // Given a draft written when drafts were keyed on the user alone
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        String draftJson = "pre-existing draft json";
        DraftCaseDataEntity legacyDraft = new DraftCaseDataEntity();
        legacyDraft.setCaseData(draftJson);
        PCSCase expected = mock(PCSCase.class);

        when(organisationService.requireOrganisationIdForCurrentUser()).thenReturn(OWNER_ORGANISATION_ID);
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(
            CASE_REFERENCE, PARTY_OWNED_EVENT, OWNER_ORGANISATION_ID)).thenReturn(Optional.empty());
        when(draftCaseDataRepository
            .existsByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                CASE_REFERENCE, PARTY_OWNED_EVENT, USER_ID)).thenReturn(true);
        when(draftCaseDataRepository
            .findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, PARTY_OWNED_EVENT, USER_ID)).thenReturn(Optional.of(legacyDraft));
        when(draftCaseDataRepository.saveAndFlush(legacyDraft)).thenReturn(legacyDraft);
        when(objectMapper.readValue(draftJson, PCSCase.class)).thenReturn(expected);

        // When
        Optional<PCSCase> unsubmittedCaseData = underTest.getUnsubmittedCaseData(CASE_REFERENCE, PARTY_OWNED_EVENT);

        // Then the answers survive, now owned by the organisation
        assertThat(unsubmittedCaseData).contains(expected);
        assertThat(legacyDraft.getOrganisationId()).isEqualTo(OWNER_ORGANISATION_ID);
    }


    @Test
    void shouldNotOpenAnAdoptionTransactionWhenThereIsNoLegacyDraft() {
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        when(organisationService.requireOrganisationIdForCurrentUser()).thenReturn(OWNER_ORGANISATION_ID);
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(
            CASE_REFERENCE, PARTY_OWNED_EVENT, OWNER_ORGANISATION_ID)).thenReturn(Optional.empty());

        assertThat(underTest.getUnsubmittedCaseData(CASE_REFERENCE, PARTY_OWNED_EVENT)).isEmpty();

        verify(draftCaseDataRepository, never()).saveAndFlush(any());
        verify(draftCaseDataRepository, never())
            .findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                anyLong(), any(), any());
    }

    @Test
    void shouldReReadTheOrganisationsDraftWhenAnotherTabAdoptedTheLegacyDraftFirst()
        throws JsonProcessingException {
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        when(organisationService.requireOrganisationIdForCurrentUser()).thenReturn(OWNER_ORGANISATION_ID);
        DraftCaseDataEntity adoptedByOtherTab = new DraftCaseDataEntity();
        adoptedByOtherTab.setCaseData("adopted json");
        PCSCase expected = mock(PCSCase.class);
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(
            CASE_REFERENCE, PARTY_OWNED_EVENT, OWNER_ORGANISATION_ID))
            .thenReturn(Optional.empty())
            .thenReturn(Optional.of(adoptedByOtherTab));
        when(draftCaseDataRepository
            .existsByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                CASE_REFERENCE, PARTY_OWNED_EVENT, USER_ID)).thenReturn(true);
        when(draftCaseDataRepository
            .findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                CASE_REFERENCE, PARTY_OWNED_EVENT, USER_ID)).thenReturn(Optional.empty());
        when(objectMapper.readValue("adopted json", PCSCase.class)).thenReturn(expected);

        assertThat(underTest.getUnsubmittedCaseData(CASE_REFERENCE, PARTY_OWNED_EVENT)).contains(expected);

        verify(draftCaseDataRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldReReadTheOrganisationsDraftWhenTheLegacyDraftIsAlreadyGone() throws JsonProcessingException {
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        when(organisationService.requireOrganisationIdForCurrentUser()).thenReturn(OWNER_ORGANISATION_ID);
        DraftCaseDataEntity organisationDraft = new DraftCaseDataEntity();
        organisationDraft.setCaseData("organisation json");
        PCSCase expected = mock(PCSCase.class);
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(
            CASE_REFERENCE, PARTY_OWNED_EVENT, OWNER_ORGANISATION_ID))
            .thenReturn(Optional.empty())
            .thenReturn(Optional.of(organisationDraft));
        when(objectMapper.readValue("organisation json", PCSCase.class)).thenReturn(expected);

        assertThat(underTest.getUnsubmittedCaseData(CASE_REFERENCE, PARTY_OWNED_EVENT)).contains(expected);
    }

    static Stream<Arguments> adoptionConflicts() {
        return Stream.of(
            Arguments.of("optimistic locking failure",
                         new ObjectOptimisticLockingFailureException(DraftCaseDataEntity.class, 1)),
            Arguments.of("JPA optimistic lock", new OptimisticLockException("stale")),
            Arguments.of("integrity violation", new DataIntegrityViolationException("draft_case_data_organisation_key"))
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("adoptionConflicts")
    void shouldUseTheOrganisationsDraftAndDropTheLegacyOneWhenAdoptionLosesARace(String name, RuntimeException conflict)
        throws JsonProcessingException {
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        when(organisationService.requireOrganisationIdForCurrentUser()).thenReturn(OWNER_ORGANISATION_ID);
        DraftCaseDataEntity organisationDraft = new DraftCaseDataEntity();
        organisationDraft.setCaseData("organisation draft json");
        PCSCase expected = mock(PCSCase.class);
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(
            CASE_REFERENCE, PARTY_OWNED_EVENT, OWNER_ORGANISATION_ID))
            .thenReturn(Optional.empty())
            .thenReturn(Optional.of(organisationDraft));
        when(draftCaseDataRepository
            .existsByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                CASE_REFERENCE, PARTY_OWNED_EVENT, USER_ID)).thenReturn(true);
        DraftCaseDataEntity legacyDraft = new DraftCaseDataEntity();
        when(draftCaseDataRepository
            .findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                CASE_REFERENCE, PARTY_OWNED_EVENT, USER_ID)).thenReturn(Optional.of(legacyDraft));
        when(draftCaseDataRepository.saveAndFlush(legacyDraft)).thenThrow(conflict);
        when(objectMapper.readValue("organisation draft json", PCSCase.class)).thenReturn(expected);

        Optional<PCSCase> unsubmittedCaseData = underTest.getUnsubmittedCaseData(CASE_REFERENCE, PARTY_OWNED_EVENT);

        assertThat(unsubmittedCaseData).contains(expected);
        verify(draftCaseDataRepository)
            .deleteByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                CASE_REFERENCE, PARTY_OWNED_EVENT, USER_ID);
    }

    // ----- HDPI-8866 W05: draft version binding -----

    @Test
    void shouldStampDraftVersionOnResponseWhenReading() throws JsonProcessingException {
        // Given
        String json = "case data json";
        DraftCaseDataEntity entity = mock(DraftCaseDataEntity.class);
        PCSCase parsed = PCSCase.builder()
            .possessionClaimResponse(PossessionClaimResponse.builder().build())
            .build();
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID)).thenReturn(Optional.of(entity));
        when(entity.getCaseData()).thenReturn(json);
        when(entity.getVersion()).thenReturn(7L);
        when(objectMapper.readValue(json, PCSCase.class)).thenReturn(parsed);
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // When
        Optional<PCSCase> result = underTest.getUnsubmittedCaseData(CASE_REFERENCE, eventId);

        // Then
        assertThat(result).isPresent();
        assertThat(result.get().getPossessionClaimResponse().getDraftVersion()).isEqualTo(7L);
    }

    @Test
    void shouldStampDraftVersionOnCitizenPossessionClaimWhenReading() throws JsonProcessingException {
        String json = "case data json";
        DraftCaseDataEntity entity = mock(DraftCaseDataEntity.class);
        PCSCase parsed = PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaim.builder().build())
            .build();
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID)).thenReturn(Optional.of(entity));
        when(entity.getCaseData()).thenReturn(json);
        when(entity.getVersion()).thenReturn(7L);
        when(objectMapper.readValue(json, PCSCase.class)).thenReturn(parsed);
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        Optional<PCSCase> result = underTest.getUnsubmittedCaseData(CASE_REFERENCE, eventId);

        assertThat(result).isPresent();
        assertThat(result.get().getCitizenPossessionClaim().getDraftVersion()).isEqualTo(7L);
    }

    @Test
    void shouldSaveAndReturnNewVersionWhenExpectedVersionMatches() throws JsonProcessingException {
        // Given
        PCSCase newCaseData = mock(PCSCase.class);
        when(objectMapper.writeValueAsString(newCaseData)).thenReturn("new json");
        DraftCaseDataEntity entity = mock(DraftCaseDataEntity.class);
        when(entity.getVersion()).thenReturn(3L, 4L); // 3 at the check, 4 after the flush bumps it
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID)).thenReturn(Optional.of(entity));
        when(draftCaseDataRepository.saveAndFlush(entity)).thenReturn(entity);
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // When
        Long newVersion = underTest.saveUnsubmittedEventData(CASE_REFERENCE, newCaseData, eventId, 3L);

        // Then
        assertThat(newVersion).isEqualTo(4L);
        verify(entity).setCaseData("new json");
        verify(draftCaseDataRepository).saveAndFlush(entity);
    }

    @Test
    void shouldRejectSaveWhenExpectedVersionDiffers() throws JsonProcessingException {
        // Given - another tab saved since this caller read the draft
        PCSCase newCaseData = mock(PCSCase.class);
        when(objectMapper.writeValueAsString(newCaseData)).thenReturn("new json");
        DraftCaseDataEntity entity = mock(DraftCaseDataEntity.class);
        when(entity.getVersion()).thenReturn(5L);
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID)).thenReturn(Optional.of(entity));
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // When / Then
        assertThatThrownBy(() -> underTest.saveUnsubmittedEventData(CASE_REFERENCE, newCaseData, eventId, 3L))
            .isInstanceOf(DraftVersionConflictException.class)
            .hasMessageContaining("expected version 3 but found 5");
        verify(entity, never()).setCaseData(any());
        verify(draftCaseDataRepository, never()).save(any());
        verify(draftCaseDataRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldMapOptimisticLockFailureToConflict() throws JsonProcessingException {
        // Given - a concurrent writer beat us between the version check and the flush
        PCSCase newCaseData = mock(PCSCase.class);
        when(objectMapper.writeValueAsString(newCaseData)).thenReturn("new json");
        DraftCaseDataEntity entity = mock(DraftCaseDataEntity.class);
        when(entity.getVersion()).thenReturn(3L);
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID)).thenReturn(Optional.of(entity));
        when(draftCaseDataRepository.saveAndFlush(entity))
            .thenThrow(new ObjectOptimisticLockingFailureException(DraftCaseDataEntity.class, 1));
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // When / Then
        assertThatThrownBy(() -> underTest.saveUnsubmittedEventData(CASE_REFERENCE, newCaseData, eventId, 3L))
            .isInstanceOf(DraftVersionConflictException.class);
    }

    @Test
    void shouldFlushAndReturnTheStoredVersionWhenNoneExpected() throws JsonProcessingException {
        // Given - ordinary step saves post no version: last write wins, but the caller still learns the new version
        PCSCase newCaseData = mock(PCSCase.class);
        when(objectMapper.writeValueAsString(newCaseData)).thenReturn("new json");
        DraftCaseDataEntity entity = mock(DraftCaseDataEntity.class);
        when(entity.getVersion()).thenReturn(4L);
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID)).thenReturn(Optional.of(entity));
        when(draftCaseDataRepository.saveAndFlush(entity)).thenReturn(entity);
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        // When
        Long savedVersion = underTest.saveUnsubmittedEventData(CASE_REFERENCE, newCaseData, eventId, null);

        // Then
        assertThat(savedVersion).isEqualTo(4L);
        verify(draftCaseDataRepository).saveAndFlush(entity);
        verify(draftCaseDataRepository, never()).save(any());
    }

    @Test
    void shouldRetryUnversionedSaveWhenConcurrentWriteBumpsTheVersion() throws JsonProcessingException {
        EventId eventId = EventId.respondPossessionClaim;
        PCSCase newCaseData = PCSCase.builder().build();
        when(objectMapper.writeValueAsString(newCaseData)).thenReturn("{}");
        DraftCaseDataEntity draftCaseDataEntity = mock(DraftCaseDataEntity.class);
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID))
            .thenReturn(Optional.of(draftCaseDataEntity));
        when(draftCaseDataRepository.saveAndFlush(any(DraftCaseDataEntity.class)))
            .thenThrow(new ObjectOptimisticLockingFailureException(DraftCaseDataEntity.class, "draft"))
            .thenAnswer(invocation -> invocation.getArgument(0));
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        underTest.saveUnsubmittedEventData(CASE_REFERENCE, newCaseData, eventId);

        verify(draftCaseDataRepository, times(2)).saveAndFlush(draftCaseDataEntity);
        verify(draftCaseDataRepository, times(2))
            .findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                CASE_REFERENCE, eventId, USER_ID);
    }

    @Test
    void shouldRetryStepSaveThatPostsNoVersionThroughTheVersionedOverload() throws JsonProcessingException {
        EventId eventId = EventId.respondPossessionClaim;
        PCSCase newCaseData = PCSCase.builder().build();
        when(objectMapper.writeValueAsString(newCaseData)).thenReturn("{}");
        DraftCaseDataEntity draftCaseDataEntity = mock(DraftCaseDataEntity.class);
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID))
            .thenReturn(Optional.of(draftCaseDataEntity));
        when(draftCaseDataRepository.saveAndFlush(any(DraftCaseDataEntity.class)))
            .thenThrow(new ObjectOptimisticLockingFailureException(DraftCaseDataEntity.class, "draft"))
            .thenAnswer(invocation -> invocation.getArgument(0));
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        underTest.saveUnsubmittedEventData(CASE_REFERENCE, newCaseData, eventId, (Long) null);

        verify(draftCaseDataRepository, times(2)).saveAndFlush(draftCaseDataEntity);
    }

    @Test
    void shouldRetryPatchWhenConcurrentWriteBumpsTheVersion() {
        EventId eventId = EventId.respondPossessionClaim;
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID))
            .thenReturn(Optional.empty());
        when(draftCaseDataRepository.save(any(DraftCaseDataEntity.class)))
            .thenThrow(new ObjectOptimisticLockingFailureException(DraftCaseDataEntity.class, "draft"))
            .thenAnswer(invocation -> invocation.getArgument(0));
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        underTest.patchUnsubmittedCaseData(CASE_REFERENCE, eventId, "case data json");

        verify(draftCaseDataRepository, times(2)).save(any(DraftCaseDataEntity.class));
    }

    @Test
    void shouldGiveUpUnversionedSaveAfterRepeatedConcurrentWrites() throws JsonProcessingException {
        EventId eventId = EventId.respondPossessionClaim;
        PCSCase newCaseData = PCSCase.builder().build();
        when(objectMapper.writeValueAsString(newCaseData)).thenReturn("{}");
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, eventId, USER_ID))
            .thenReturn(Optional.of(mock(DraftCaseDataEntity.class)));
        when(draftCaseDataRepository.saveAndFlush(any(DraftCaseDataEntity.class)))
            .thenThrow(new ObjectOptimisticLockingFailureException(DraftCaseDataEntity.class, "draft"));
        when(securityContextService.getCurrentUserDetails())
            .thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);

        assertThatThrownBy(() -> underTest.saveUnsubmittedEventData(CASE_REFERENCE, newCaseData, eventId))
            .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        verify(draftCaseDataRepository, times(3)).saveAndFlush(any(DraftCaseDataEntity.class));
    }
}
