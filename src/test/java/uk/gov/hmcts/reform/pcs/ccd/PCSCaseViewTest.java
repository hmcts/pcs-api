package uk.gov.hmcts.reform.pcs.ccd;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import uk.gov.hmcts.ccd.sdk.CaseViewRequest;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.SearchCriteria;
import uk.gov.hmcts.reform.pcs.ccd.domain.UnlistedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimTaskListFields;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.event.ClaimTaskListSections;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.enforcementorder.EnforcementOrderMediator;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseTitleService;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.CaseFileDocumentDeduplicationService;
import uk.gov.hmcts.reform.pcs.ccd.service.legalrepresentative.LegalRepresentativeSummaryService;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.DraftProgressService;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskList;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskListRegistry;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskListSection;
import uk.gov.hmcts.reform.pcs.ccd.view.AlternativesToPossessionView;
import uk.gov.hmcts.reform.pcs.ccd.view.AsbProhibitedConductView;
import uk.gov.hmcts.reform.pcs.ccd.view.BreathingSpaceSummaryView;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseBundlesView;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseFlagsView;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseLinkView;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseListView;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseNoteView;
import uk.gov.hmcts.reform.pcs.ccd.view.EnforcementEventShowConditionsView;
import uk.gov.hmcts.reform.pcs.ccd.view.OrdersView;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseTabView;
import uk.gov.hmcts.reform.pcs.ccd.view.ClaimFeeView;
import uk.gov.hmcts.reform.pcs.ccd.view.ClaimGroundsView;
import uk.gov.hmcts.reform.pcs.ccd.view.ClaimView;
import uk.gov.hmcts.reform.pcs.ccd.view.DefendantResponseView;
import uk.gov.hmcts.reform.pcs.ccd.view.DocumentsView;
import uk.gov.hmcts.reform.pcs.ccd.view.DraftResponseView;
import uk.gov.hmcts.reform.pcs.ccd.view.EnforcementOrderView;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.ccd.view.GenAppsView;
import uk.gov.hmcts.reform.pcs.ccd.view.HearingView;
import uk.gov.hmcts.reform.pcs.ccd.view.JudicialNoteView;
import uk.gov.hmcts.reform.pcs.ccd.view.MessagesView;
import uk.gov.hmcts.reform.pcs.ccd.view.NotificationsView;
import uk.gov.hmcts.reform.pcs.ccd.view.NoticeOfPossessionView;
import uk.gov.hmcts.reform.pcs.ccd.view.PartiesView;
import uk.gov.hmcts.reform.pcs.ccd.view.RentArrearsView;
import uk.gov.hmcts.reform.pcs.ccd.view.RentDetailsView;
import uk.gov.hmcts.reform.pcs.ccd.view.StatementOfTruthView;
import uk.gov.hmcts.reform.pcs.ccd.view.TenancyLicenceView;
import uk.gov.hmcts.reform.pcs.ccd.view.globalsearch.CaseFieldsView;
import uk.gov.hmcts.reform.pcs.ccd.view.globalsearch.SearchCriteriaIndexer;
import uk.gov.hmcts.reform.pcs.exception.CaseNotFoundException;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mock.Strictness.LENIENT;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;

@ExtendWith(MockitoExtension.class)
class PCSCaseViewTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final State DEFAULT_STATE = State.CASE_ISSUED;

    @Mock
    private PcsCaseRepository pcsCaseRepository;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private ModelMapper modelMapper;
    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private CaseTitleService caseTitleService;
    @Mock
    private ClaimView claimView;
    @Mock
    private DocumentsView documentsView;
    @Mock
    private CaseBundlesView caseBundlesView;
    @Mock
    private TenancyLicenceView tenancyLicenceView;
    @Mock
    private ClaimGroundsView claimGroundsView;
    @Mock
    private RentDetailsView rentDetailsView;
    @Mock
    private AlternativesToPossessionView alternativesToPossessionView;
    @Mock
    private AsbProhibitedConductView asbProhibitedConductView;
    @Mock
    private RentArrearsView rentArrearsView;
    @Mock
    private NoticeOfPossessionView noticeOfPossessionView;
    @Mock
    private StatementOfTruthView statementOfTruthView;
    @Mock
    private GenAppsView genAppsView;

    @Mock(strictness = LENIENT)
    private PcsCaseEntity pcsCaseEntity;
    @Mock
    private ClaimEntity claimEntity;
    @Mock
    private CaseFieldsView caseFieldsView;
    @Mock
    private SearchCriteriaIndexer searchCriteriaIndexer;
    @Mock
    private CaseListView caseListView;
    @Mock
    private CaseLinkView caseLinkView;
    @Mock
    private EnforcementOrderMediator enforcementOrderMediator;
    @Mock
    private CaseNoteView caseNoteView;
    @Mock
    private OrdersView ordersView;
    @Mock
    private CaseTabView caseTabView;
    @Mock
    private PartiesView partiesView;
    @Mock
    private CaseFlagsView caseFlagsView;
    @Mock
    private DefendantResponseView defendantResponseView;
    @Mock
    private DraftResponseView draftResponseView;
    @Mock
    private FeatureFlagView featureFlagView;
    @Mock
    private CaseFileDocumentDeduplicationService caseFileDocumentDeduplicationService;
    @Mock
    private HearingView hearingView;
    @Mock
    private EnforcementOrderView enforcementOrderView;
    @Mock
    private ClaimFeeView claimFeeView;

    @Mock
    private LegalRepresentativeSummaryService legalRepresentativeSummaryService;

    @Mock
    private OrganisationService organisationService;

    @Mock
    private MessagesView messagesView;

    @Mock
    private NotificationsView notificationsView;

    @Mock
    private JudicialNoteView judicialNoteView;

    @Mock
    private BreathingSpaceSummaryView breathingSpaceSummaryView;
    @Mock
    private TaskListRegistry taskListRegistry;
    @Mock
    private DraftProgressService draftProgressService;

    @Mock
    private EnforcementEventShowConditionsView enforcementEventShowConditionsView;

    private PCSCaseView underTest;

    @BeforeEach
    void setUp() {
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(pcsCaseEntity));
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(claimEntity));

        underTest = new PCSCaseView(pcsCaseRepository, securityContextService, modelMapper, draftCaseDataService,
                                    caseTitleService, claimView, documentsView, caseBundlesView, tenancyLicenceView,
                                    claimGroundsView,
                                    rentDetailsView, alternativesToPossessionView, asbProhibitedConductView,
                                    rentArrearsView, noticeOfPossessionView,
                                    statementOfTruthView, caseFieldsView, searchCriteriaIndexer, caseListView,
                                    caseLinkView, enforcementOrderMediator,
                                    caseNoteView, ordersView, caseTabView, partiesView, genAppsView, caseFlagsView,
                                    defendantResponseView, draftResponseView, featureFlagView,
                                    caseFileDocumentDeduplicationService,
                                    hearingView, legalRepresentativeSummaryService, organisationService,
                                    messagesView, notificationsView, judicialNoteView, enforcementOrderView,
                                    claimFeeView, breathingSpaceSummaryView, enforcementEventShowConditionsView,
                                    taskListRegistry, draftProgressService
        );
    }

    @Test
    void shouldThrowExceptionForUnknownCaseReference() {
        // Given
        when(pcsCaseRepository.findByCaseReference(CASE_REFERENCE)).thenReturn(Optional.empty());

        // When
        CaseViewRequest<State> request = request(CASE_REFERENCE, DEFAULT_STATE);

        // Then
        assertThatThrownBy(() -> underTest.getCase(request))
            .isInstanceOf(CaseNotFoundException.class)
            .hasMessage("No case found with reference %s", CASE_REFERENCE);
    }

    @Test
    void shouldReturnCaseWithNoPropertyAddress() {
        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        assertThat(pcsCase.getPropertyAddress()).isNull();
    }

    @Test
    void shouldSetCaseTitleMarkdown() {
        // Given
        AddressEntity addressEntity = mock(AddressEntity.class);
        when(pcsCaseEntity.getPropertyAddress()).thenReturn(addressEntity);
        AddressUK addressUK = stubAddressEntityModelMapper(addressEntity);

        String expectedCaseTitle = "expected case title";
        when(caseTitleService.buildCaseTitle(any(PCSCase.class), eq(CASE_REFERENCE))).thenReturn(expectedCaseTitle);

        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        assertThat(pcsCase.getCaseTitleMarkdown()).isEqualTo(expectedCaseTitle);

        ArgumentCaptor<PCSCase> pcsCaseCaptor = ArgumentCaptor.forClass(PCSCase.class);
        verify(caseTitleService).buildCaseTitle(pcsCaseCaptor.capture(), eq(CASE_REFERENCE));
        assertThat(pcsCaseCaptor.getValue().getPropertyAddress()).isEqualTo(addressUK);
    }

    @Test
    void shouldMapPropertyAddress() {
        // Given
        AddressEntity addressEntity = mock(AddressEntity.class);
        when(pcsCaseEntity.getPropertyAddress()).thenReturn(addressEntity);
        AddressUK addressUK = stubAddressEntityModelMapper(addressEntity);

        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        assertThat(pcsCase.getPropertyAddress()).isEqualTo(addressUK);
    }

    @Test
    void shouldSetSearchCriteriaFromIndexer() {
        // Given
        SearchCriteria searchCriteria = SearchCriteria.builder().build();
        when(searchCriteriaIndexer.buildSearchCriteria(any(PCSCase.class))).thenReturn(searchCriteria);

        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then - indexing is delegated to the indexer and its result is set on the case
        verify(searchCriteriaIndexer).buildSearchCriteria(pcsCase);
        assertThat(pcsCase.getSearchCriteria()).isSameAs(searchCriteria);
    }

    @Test
    void shouldNotSetSearchCriteriaForSuffixedCaseType() {
        // Given a suffixed (non-canonical) case type, e.g. PCS-STAGING or a PR preview type
        try (MockedStatic<CaseType> caseTypeMock = mockStatic(CaseType.class)) {
            caseTypeMock.when(CaseType::isSuffixedCaseType).thenReturn(true);

            // When
            PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

            // Then - the indexer is never invoked and SearchCriteria is left null, so the
            // decentralised indexer won't write a global_search document for this case type
            verify(searchCriteriaIndexer, never()).buildSearchCriteria(any(PCSCase.class));
            assertThat(pcsCase.getSearchCriteria()).isNull();
        }
    }

    @Test
    void shouldMapPartyEntity() {
        // Given
        PartyEntity partyEntity = mock(PartyEntity.class);
        when(pcsCaseEntity.getParties()).thenReturn(Set.of(partyEntity));

        Party party = mock(Party.class);

        when(modelMapper.map(partyEntity, Party.class)).thenReturn(party);

        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        List<ListValue<Party>> mappedParties = pcsCase.getParties();
        assertThat(mappedParties).hasSize(1);
        assertThat(mappedParties.getFirst().getValue()).isSameAs(party);
    }

    /**
     * The collection item id has to be the party's own id: the flag view matches a projected party back
     * to its entity by it, and the support review write-back resolves the reviewed party from it.
     */
    @Test
    void shouldSetCollectionItemIdFromPartyId() {
        // Given
        PartyEntity partyEntity = mock(PartyEntity.class);
        when(pcsCaseEntity.getParties()).thenReturn(Set.of(partyEntity));

        String partyId = UUID.randomUUID().toString();
        Party party = mock(Party.class);
        when(party.getId()).thenReturn(partyId);
        when(modelMapper.map(partyEntity, Party.class)).thenReturn(party);

        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        assertThat(pcsCase.getParties().getFirst().getId()).isEqualTo(partyId);
    }

    @Test
    void shouldDeriveCaseAccessGroupsFromTheClaimantOrganisation() {
        // Given
        PartyEntity claimant = PartyEntity.builder()
            .organisationId("J1XJ9VJ")
            .organisationProfileId("SOLICITOR_PROFILE")
            .claimCreator(true)
            .build();
        when(pcsCaseEntity.getParties()).thenReturn(Set.of(claimant));
        when(modelMapper.map(claimant, Party.class)).thenReturn(mock(Party.class));

        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        assertThat(pcsCase.getCaseAccessGroups())
            .extracting(group -> group.getValue().getCaseAccessGroupId())
            .containsExactly("PCS:PCS:solicitor-org-claimant-access:claimant-solicitor:J1XJ9VJ");
    }

    @Test
    void shouldSetCaseAccessGroupsEmptyWhenNoPartyCarriesAnOrganisation() {
        // Given
        PartyEntity party = PartyEntity.builder().build();
        when(pcsCaseEntity.getParties()).thenReturn(Set.of(party));
        when(modelMapper.map(party, Party.class)).thenReturn(mock(Party.class));

        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        assertThat(pcsCase.getCaseAccessGroups()).isEmpty();
    }

    @Test
    void shouldMapLegislativeCountry() {
        // Given
        LegislativeCountry expectedLegislativeCountry = LegislativeCountry.SCOTLAND;
        when(pcsCaseEntity.getLegislativeCountry()).thenReturn(expectedLegislativeCountry);

        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        assertThat(pcsCase.getLegislativeCountry()).isEqualTo(expectedLegislativeCountry);
    }

    @Test
    void shouldMapDateSubmittedFromClaimSubmittedDate() {
        // Given
        LocalDateTime claimSubmittedDate = LocalDateTime.of(2026, 5, 12, 14, 30);
        when(claimEntity.getClaimSubmittedDate()).thenReturn(claimSubmittedDate);

        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        assertThat(pcsCase.getDateSubmitted()).isEqualTo(claimSubmittedDate);
    }

    @Test
    void shouldMapDateIssuedFromClaimIssuedDate() {
        // Given
        LocalDateTime claimIssuedDate = LocalDateTime.of(2026, 5, 12, 14, 30);
        when(claimEntity.getClaimIssuedDate()).thenReturn(claimIssuedDate);

        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        assertThat(pcsCase.getDateIssued()).isEqualTo(claimIssuedDate);
    }

    @Test
    void shouldSetCaseFieldsInViewHelpers() {
        // Given
        String orgId = "org";
        when(organisationService.getOrganisationIdForCurrentUser()).thenReturn(orgId);
        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        verify(partiesView).setCaseFields(pcsCase, pcsCaseEntity);
        verify(claimView).setCaseFields(pcsCase, pcsCaseEntity);
        verify(documentsView).setCaseFields(pcsCase, pcsCaseEntity, orgId);
        verify(tenancyLicenceView).setCaseFields(pcsCase, pcsCaseEntity);
        verify(claimGroundsView).setCaseFields(pcsCase, pcsCaseEntity);
        verify(rentDetailsView).setCaseFields(pcsCase, pcsCaseEntity);
        verify(alternativesToPossessionView).setCaseFields(pcsCase, pcsCaseEntity);
        verify(asbProhibitedConductView).setCaseFields(pcsCase, pcsCaseEntity);
        verify(rentArrearsView).setCaseFields(pcsCase, pcsCaseEntity);
        verify(noticeOfPossessionView).setCaseFields(pcsCase, pcsCaseEntity);
        verify(statementOfTruthView).setCaseFields(pcsCase, pcsCaseEntity);
        verify(caseLinkView).setCaseFields(pcsCase, pcsCaseEntity);
        verify(caseFlagsView).setCaseFields(pcsCase, pcsCaseEntity);
        verify(defendantResponseView).setCaseFields(pcsCase, pcsCaseEntity);
        verify(caseListView).setCaseFields(pcsCase);
        verify(genAppsView).setCaseFields(pcsCase, pcsCaseEntity, orgId);
        verify(featureFlagView).setCaseFields(pcsCase);
        verify(hearingView).setCaseFields(pcsCase, pcsCaseEntity);
        verify(judicialNoteView).setCaseFields(pcsCase, pcsCaseEntity);
        verify(legalRepresentativeSummaryService)
            .handleLegalRepresentativeSummary(pcsCase, pcsCaseEntity, DEFAULT_STATE, orgId);
        verify(draftResponseView).setCaseFields(pcsCase, pcsCaseEntity, DEFAULT_STATE, orgId);
        verify(breathingSpaceSummaryView).setCaseFields(pcsCase, CASE_REFERENCE);
        verify(enforcementEventShowConditionsView).setCaseFields(pcsCaseEntity, pcsCase);
    }

    @Test
    void shouldSetCaseFields() {
        // When
        doNothing().when(caseFieldsView).setCaseFields(any(PCSCase.class));

        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        verify(caseFieldsView).setCaseFields(pcsCase);
    }

    @Test
    void shouldDeduplicateCaseFileDocumentsAfterSettingCaseTabs() {
        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        verify(caseTabView).setCaseTabFields(pcsCase, pcsCaseEntity);
        verify(caseFileDocumentDeduplicationService).removeDocumentsAlreadyPresentInOtherCaseFields(pcsCase);
    }

    @Test
    void shouldSetDraftCaseTabFieldsWhenUnsubmittedCaseDataExists() {
        // Given
        PCSCase draftCaseData = PCSCase.builder().build();
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim))
            .thenReturn(true);
        when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim))
            .thenReturn(Optional.of(draftCaseData));

        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, State.AWAITING_SUBMISSION_TO_HMCTS));

        // Then
        verify(draftCaseDataService).hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim);
        verify(draftCaseDataService).getUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim);
        verify(caseTabView).setDraftCaseTabFields(pcsCase, draftCaseData, pcsCaseEntity);
        verify(caseTabView, never()).setCaseTabFields(any(PCSCase.class), any(PcsCaseEntity.class));
        assertThat(pcsCase.getNextStepsMarkdown()).contains("Resume claim");
    }

    @Test
    void shouldSetSubmittedCaseTabFieldsWhenUnsubmittedCaseDataIsExpectedButDraftIsMissing() {
        // Given
        when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim))
            .thenReturn(true);
        when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim))
            .thenReturn(Optional.empty());

        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, State.AWAITING_SUBMISSION_TO_HMCTS));

        // Then
        verify(draftCaseDataService).hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim);
        verify(draftCaseDataService).getUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim);
        verify(caseTabView, never()).setDraftCaseTabFields(any(PCSCase.class), any(PCSCase.class),
            any(PcsCaseEntity.class));
        verify(caseTabView).setCaseTabFields(pcsCase, pcsCaseEntity);
        assertThat(pcsCase.getNextStepsMarkdown()).contains("Resume claim");
    }

    @Test
    void shouldReturnTheDocumentsInTheUsersDraftsSoTheDataStoreCanFindTheirDocumentUrl() {
        // Given
        when(draftCaseDataService.getOwnDraftDocumentUrls(CASE_REFERENCE))
            .thenReturn(List.of("http://dm-store/documents/abc", "http://dm-store/documents/def"));

        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        assertThat(pcsCase.getDraftUploads())
            .extracting(ListValue::getValue)
            .containsExactly(new UnlistedDocument("http://dm-store/documents/abc"),
                             new UnlistedDocument("http://dm-store/documents/def"));
    }

    @Test
    void shouldLeaveDraftUploadsNullWhenTheUserHasNoDraftDocuments() {
        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        assertThat(pcsCase.getDraftUploads()).isNull();
    }

    @Test
    void shouldNotFetchUnsubmittedCaseDataWhenNoUnsubmittedCaseDataExists() {
        // When
        underTest.getCase(request(CASE_REFERENCE, State.AWAITING_SUBMISSION_TO_HMCTS));

        // Then
        verify(draftCaseDataService).hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim);
        verify(draftCaseDataService, never()).getUnsubmittedCaseData(any(Long.class), any());
        verify(caseTabView, never()).setDraftCaseTabFields(any(PCSCase.class), any(PCSCase.class),
            any(PcsCaseEntity.class));
        verify(caseTabView).setCaseTabFields(any(PCSCase.class), any(PcsCaseEntity.class));
    }

    @Test
    void shouldNotLoadUnsubmittedCaseDataWhenCaseIsNotAwaitingSubmission() {
        // When
        underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        verify(draftCaseDataService, never()).getUnsubmittedCaseData(any(Long.class), any());
    }

    @Test
    void shouldCallEnforcementOrderMediator() {
        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        verify(enforcementOrderMediator).handleEnforcementRequirements(pcsCaseEntity, pcsCase);
    }

    @Test
    void shouldCallEnforcementOrderView() {
        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, DEFAULT_STATE));

        // Then
        verify(enforcementOrderView).setCaseFields(pcsCase, CASE_REFERENCE, DEFAULT_STATE);
    }

    @Test
    void shouldPopulateBreathingSpaceSummaryWhenLoadingCase() {
        // When
        PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, State.BREATHING_SPACE));

        // Then
        verify(caseTabView).setCaseTabFields(pcsCase, pcsCaseEntity);

        verify(breathingSpaceSummaryView).setCaseFields(pcsCase, CASE_REFERENCE);
    }

    @Nested
    class TaskListMarkdown {

        private static final String SECTION_TITLE = "About the defendants";

        private TaskList<PCSCase> taskList;

        @BeforeEach
        void setUpTaskList() {
            taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
            TaskListSection<PCSCase> section = TaskListSection.<PCSCase>builder("defendants", SECTION_TITLE, "Group")
                .terminalPages("defendantsDetails")
                .build();
            taskList.addSection(section);
            section.addPage("defendantsDetails");
            lenient().when(taskListRegistry.find(resumePossessionClaim)).thenReturn(Optional.of(taskList));
        }

        private void givenDraftProgress(Set<String> savedPages, TaskList.QuestionProgress progress) {
            when(draftProgressService.sectionStatuses(
                eq(CASE_REFERENCE), eq(resumePossessionClaim), any(PCSCase.class)))
                .thenAnswer(invocation -> taskList.statuses(
                    invocation.getArgument(2), savedPages, section -> progress));
        }

        @Test
        void shouldGateSectionsOnAboutYouWhenThereIsNoDraft() {
            // Given
            taskList = ClaimTaskListSections.taskList();
            taskList.getSections().forEach(section -> section.addPage("page-" + section.getId()));
            lenient().when(taskListRegistry.find(resumePossessionClaim)).thenReturn(Optional.of(taskList));
            givenDraftProgress(Set.of(), new TaskList.QuestionProgress(1, 0));

            // When
            PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, State.AWAITING_SUBMISSION_TO_HMCTS));

            // Then
            ClaimTaskListFields fields = pcsCase.getClaimDraftDetails().getTaskList();
            assertThat(fields.getAboutYouStatus()).isEqualTo("AVAILABLE");
            assertThat(fields.getDefendantsStatus()).isEqualTo("NOT_AVAILABLE_YET");
            assertThat(fields.getCheckAndSubmitStatus()).isEqualTo("NOT_AVAILABLE_YET");
        }

        @Test
        void shouldSetTheTaskListFieldsAndNoMarkdownWhenThereIsNoDraft() {
            // Given
            givenDraftProgress(Set.of(), new TaskList.QuestionProgress(1, 0));

            // When
            PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, State.AWAITING_SUBMISSION_TO_HMCTS));

            // Then
            ClaimTaskListFields fields = pcsCase.getClaimDraftDetails().getTaskList();
            assertThat(fields.getClaimTaskListShown()).isEqualTo(YesOrNo.YES);
            assertThat(fields.getClaimTaskListResuming()).isEqualTo(YesOrNo.NO);
            assertThat(fields.getDefendantsStatus()).isEqualTo("AVAILABLE");
            assertThat(fields.getDefendantsEntryPage()).isEqualTo("defendantsDetails");
            assertThat(pcsCase.getNextStepsMarkdown()).isNull();
        }

        @Test
        void shouldSetSectionStatusFromTheDraftProgressWhenDraftExists() {
            // Given
            when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim))
                .thenReturn(true);
            when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim))
                .thenReturn(Optional.of(PCSCase.builder().build()));
            givenDraftProgress(Set.of("defendantsDetails"), new TaskList.QuestionProgress(1, 1));

            // When
            PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, State.AWAITING_SUBMISSION_TO_HMCTS));

            // Then
            ClaimTaskListFields fields = pcsCase.getClaimDraftDetails().getTaskList();
            assertThat(fields.getClaimTaskListShown()).isEqualTo(YesOrNo.YES);
            assertThat(fields.getClaimTaskListResuming()).isEqualTo(YesOrNo.YES);
            assertThat(fields.getDefendantsStatus()).isEqualTo("DONE");
        }

        @Test
        void shouldWorkSectionStatusesOutFromTheDraftBeforeTheCaseTabViewFillsInViewOnlyValues() {
            // Given
            PCSCase draft = PCSCase.builder().build();
            when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim))
                .thenReturn(true);
            when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim))
                .thenReturn(Optional.of(draft));
            doAnswer(invocation -> {
                draft.setClaimGroundSummaries(List.of());
                return null;
            }).when(caseTabView).setDraftCaseTabFields(any(PCSCase.class), eq(draft), any(PcsCaseEntity.class));
            AtomicReference<List<?>> groundSummariesSeen = new AtomicReference<>();
            when(draftProgressService.sectionStatuses(
                eq(CASE_REFERENCE), eq(resumePossessionClaim), any(PCSCase.class)))
                .thenAnswer(invocation -> {
                    groundSummariesSeen.set(((PCSCase) invocation.getArgument(2)).getClaimGroundSummaries());
                    return taskList.statuses(
                        invocation.getArgument(2), Set.of(), section -> new TaskList.QuestionProgress(0, 0));
                });

            // When
            underTest.getCase(request(CASE_REFERENCE, State.AWAITING_SUBMISSION_TO_HMCTS));

            // Then
            assertThat(groundSummariesSeen.get()).isNull();
            assertThat(draft.getClaimGroundSummaries()).isNotNull();
        }

        @Test
        void shouldTreatADraftWithNothingAnsweredAsNoDraft() {
            // Given
            when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim))
                .thenReturn(true);
            when(draftCaseDataService.getUnsubmittedCaseData(CASE_REFERENCE, resumePossessionClaim))
                .thenReturn(Optional.of(PCSCase.builder().build()));
            givenDraftProgress(Set.of(), TaskList.QuestionProgress.NONE);

            // When
            PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, State.AWAITING_SUBMISSION_TO_HMCTS));

            // Then
            ClaimTaskListFields fields = pcsCase.getClaimDraftDetails().getTaskList();
            assertThat(fields.getClaimTaskListResuming()).isEqualTo(YesOrNo.NO);
            assertThat(fields.getDefendantsStatus()).isEqualTo("AVAILABLE");
        }

        @Test
        void shouldKeepContinueButtonForCitizens() {
            // Given
            when(securityContextService.isCitizen()).thenReturn(true);

            // When
            PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, State.AWAITING_SUBMISSION_TO_HMCTS));

            // Then
            assertThat(pcsCase.getNextStepsMarkdown())
                .contains("govuk-button")
                .doesNotContain("govuk-task-list");
            assertThat(pcsCase.getClaimDraftDetails()).isNull();
        }

        @Test
        void shouldKeepContinueButtonInOtherStates() {
            // When
            PCSCase pcsCase = underTest.getCase(request(CASE_REFERENCE, State.CASE_ISSUED));

            // Then
            assertThat(pcsCase.getNextStepsMarkdown())
                .contains("govuk-button")
                .doesNotContain("govuk-task-list");
            assertThat(pcsCase.getClaimDraftDetails()).isNull();
        }
    }


    private AddressUK stubAddressEntityModelMapper(AddressEntity addressEntity) {
        AddressUK addressUK = mock(AddressUK.class);
        when(modelMapper.map(addressEntity, AddressUK.class)).thenReturn(addressUK);
        return addressUK;
    }

    @SuppressWarnings("SameParameterValue")
    private static CaseViewRequest<State> request(long caseReference, State state) {
        return new CaseViewRequest<>(caseReference, state);
    }

}
