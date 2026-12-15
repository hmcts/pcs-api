package uk.gov.hmcts.reform.pcs.ccd;

import lombok.AllArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.CaseView;
import uk.gov.hmcts.ccd.sdk.CaseViewRequest;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.UnlistedDocument;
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
import uk.gov.hmcts.reform.pcs.ccd.view.AlternativesToPossessionView;
import uk.gov.hmcts.reform.pcs.ccd.view.AsbProhibitedConductView;
import uk.gov.hmcts.reform.pcs.ccd.view.BreathingSpaceSummaryView;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseBundlesView;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseFlagsView;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseLinkView;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseListView;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseNoteView;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseTabView;
import uk.gov.hmcts.reform.pcs.ccd.view.CitizenPossessionClaimView;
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
import uk.gov.hmcts.reform.pcs.ccd.view.OrdersView;
import uk.gov.hmcts.reform.pcs.ccd.view.PartiesView;
import uk.gov.hmcts.reform.pcs.ccd.view.RentArrearsView;
import uk.gov.hmcts.reform.pcs.ccd.view.RentDetailsView;
import uk.gov.hmcts.reform.pcs.ccd.view.StatementOfTruthView;
import uk.gov.hmcts.reform.pcs.ccd.view.TenancyLicenceView;
import uk.gov.hmcts.reform.pcs.ccd.view.globalsearch.CaseFieldsView;
import uk.gov.hmcts.reform.pcs.ccd.view.globalsearch.SearchCriteriaIndexer;
import uk.gov.hmcts.reform.pcs.exception.CaseNotFoundException;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.startPossessionClaimAgain;
import static uk.gov.hmcts.reform.pcs.ccd.util.CaseAccessGroupsUtil.deriveCaseAccessGroups;
import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

/**
 * Invoked by CCD to load PCS cases under the decentralised model.
 */
@Component
@AllArgsConstructor
public class PCSCaseView implements CaseView<PCSCase, State> {

    private final PcsCaseRepository pcsCaseRepository;
    private final SecurityContextService securityContextService;
    private final ModelMapper modelMapper;
    private final DraftCaseDataService draftCaseDataService;
    private final CaseTitleService caseTitleService;
    private final ClaimView claimView;
    private final DocumentsView documentsView;
    private final CaseBundlesView caseBundlesView;
    private final TenancyLicenceView tenancyLicenceView;
    private final ClaimGroundsView claimGroundsView;
    private final RentDetailsView rentDetailsView;
    private final AlternativesToPossessionView alternativesToPossessionView;
    private final AsbProhibitedConductView asbProhibitedConductView;
    private final RentArrearsView rentArrearsView;
    private final NoticeOfPossessionView noticeOfPossessionView;
    private final StatementOfTruthView statementOfTruthView;
    private final CaseFieldsView caseFieldsView;
    private final SearchCriteriaIndexer searchCriteriaIndexer;
    private final CaseListView caseListView;
    private final CaseLinkView caseLinkView;
    private final EnforcementOrderMediator enforcementOrderMediator;
    private final CaseNoteView caseNoteView;
    private final OrdersView ordersView;
    private final CaseTabView caseTabView;
    private final PartiesView partiesView;
    private final GenAppsView genAppsView;
    private final CaseFlagsView flagsView;
    private final DefendantResponseView defendantResponseView;
    private final DraftResponseView draftResponseView;
    private final FeatureFlagView featureFlagView;
    private final CaseFileDocumentDeduplicationService caseFileDocumentDeduplicationService;
    private final HearingView hearingView;
    private final LegalRepresentativeSummaryService legalRepresentativeSummaryService;
    private final OrganisationService organisationService;
    private final MessagesView messagesView;
    private final NotificationsView notificationsView;
    private final JudicialNoteView judicialNoteView;
    private final EnforcementOrderView enforcementOrderView;
    private final CitizenPossessionClaimView citizenPossessionClaimView;
    private final BreathingSpaceSummaryView breathingSpaceSummaryView;
    private final TaskListRegistry taskListRegistry;
    private final DraftProgressService draftProgressService;

    /**
     * Invoked by CCD to load PCS cases by reference.
     * @param request encapsulates the CCD case reference and state
     */
    @Override
    @Transactional(readOnly = true)
    public PCSCase getCase(CaseViewRequest<State> request) {
        long caseReference = request.caseRef();
        State state = request.state();
        SubmittedCase submittedCase = getSubmittedCase(caseReference, state);
        PCSCase pcsCase = submittedCase.pcsCase();
        boolean hasUnsubmittedCaseData = caseHasUnsubmittedData(caseReference, state);
        PcsCaseEntity pcsCaseEntity = submittedCase.pcsCaseEntity();

        Optional<PCSCase> draft = hasUnsubmittedCaseData
            ? draftCaseDataService.getUnsubmittedCaseData(caseReference, resumePossessionClaim)
            : Optional.empty();
        draft.ifPresentOrElse(
            draftAnswers -> caseTabView.setDraftCaseTabFields(pcsCase, draftAnswers, pcsCaseEntity),
            () -> caseTabView.setCaseTabFields(pcsCase, pcsCaseEntity)
        );
        breathingSpaceSummaryView.setCaseFields(pcsCase, caseReference);

        caseFileDocumentDeduplicationService.removeDocumentsAlreadyPresentInOtherCaseFields(pcsCase);

        setMarkdownFields(pcsCase, caseReference, hasUnsubmittedCaseData, state, draft);
        enforcementOrderMediator.handleEnforcementRequirements(submittedCase.pcsCaseEntity(), pcsCase);

        enforcementOrderView.setCaseFields(pcsCase, caseReference, state);
        setDraftUploads(pcsCase, caseReference);

        caseFieldsView.setCaseFields(pcsCase);

        pcsCase.setCaseAccessGroups(
            deriveCaseAccessGroups(submittedCase.pcsCaseEntity().getParties(), pcsCase.getAllDefendants())
        );

        if (!CaseType.isSuffixedCaseType()) {
            pcsCase.setSearchCriteria(searchCriteriaIndexer.buildSearchCriteria(pcsCase));
        }

        return pcsCase;
    }

    private boolean caseHasUnsubmittedData(long caseReference, State state) {
        if (State.AWAITING_SUBMISSION_TO_HMCTS == state) {
            return draftCaseDataService.hasUnsubmittedCaseData(caseReference, resumePossessionClaim);
        }

        return false;
    }

    private SubmittedCase getSubmittedCase(long caseReference, State state) {
        PcsCaseEntity pcsCaseEntity = loadCaseData(caseReference);

        PCSCase pcsCase = PCSCase.builder()
            .propertyAddress(convertAddress(pcsCaseEntity.getPropertyAddress()))
            .legislativeCountry(pcsCaseEntity.getLegislativeCountry())
            .caseManagementLocationNumber(pcsCaseEntity.getBaseLocation())
            .regionId(pcsCaseEntity.getRegionId())
            .dateSubmitted(getClaimSubmittedDate(pcsCaseEntity))
            .dateIssued(getClaimIssuedDate(pcsCaseEntity))
            .claimIssueDate(getClaimIssueDateLocal(pcsCaseEntity))
            .build();

        setDerivedProperties(pcsCase, pcsCaseEntity);

        String organisationIdForCurrentUser = organisationService.getOrganisationIdForCurrentUser();

        partiesView.setCaseFields(pcsCase, pcsCaseEntity);
        claimView.setCaseFields(pcsCase, pcsCaseEntity);
        documentsView.setCaseFields(pcsCase, pcsCaseEntity, organisationIdForCurrentUser);
        caseBundlesView.setCaseFields(pcsCase, pcsCaseEntity);
        tenancyLicenceView.setCaseFields(pcsCase, pcsCaseEntity);
        claimGroundsView.setCaseFields(pcsCase, pcsCaseEntity);
        rentDetailsView.setCaseFields(pcsCase, pcsCaseEntity);
        alternativesToPossessionView.setCaseFields(pcsCase, pcsCaseEntity);
        asbProhibitedConductView.setCaseFields(pcsCase, pcsCaseEntity);

        rentArrearsView.setCaseFields(pcsCase, pcsCaseEntity);
        noticeOfPossessionView.setCaseFields(pcsCase, pcsCaseEntity);
        statementOfTruthView.setCaseFields(pcsCase, pcsCaseEntity);
        genAppsView.setCaseFields(pcsCase, pcsCaseEntity, organisationIdForCurrentUser);
        caseLinkView.setCaseFields(pcsCase, pcsCaseEntity);
        caseNoteView.setCaseFields(pcsCase, pcsCaseEntity);
        ordersView.setCaseFields(pcsCase, pcsCaseEntity);
        flagsView.setCaseFields(pcsCase, pcsCaseEntity);
        caseListView.setCaseFields(pcsCase);
        defendantResponseView.setCaseFields(pcsCase, pcsCaseEntity);
        featureFlagView.setCaseFields(pcsCase);
        hearingView.setCaseFields(pcsCase, pcsCaseEntity);
        messagesView.setCaseFields(pcsCase, pcsCaseEntity);
        notificationsView.setCaseFields(pcsCase, pcsCaseEntity);
        judicialNoteView.setCaseFields(pcsCase, pcsCaseEntity);
        legalRepresentativeSummaryService
            .handleLegalRepresentativeSummary(pcsCase, pcsCaseEntity, state, organisationIdForCurrentUser);
        draftResponseView.setCaseFields(pcsCase, pcsCaseEntity, state, organisationIdForCurrentUser);
        citizenPossessionClaimView.setCaseFields(pcsCase, pcsCaseEntity);
        return new SubmittedCase(pcsCase, pcsCaseEntity);
    }

    private LocalDateTime getClaimSubmittedDate(PcsCaseEntity pcsCaseEntity) {
        return pcsCaseEntity.getClaims().stream()
            .findFirst()
            .map(ClaimEntity::getClaimSubmittedDate)
            .orElse(null);
    }

    private LocalDateTime getClaimIssuedDate(PcsCaseEntity pcsCaseEntity) {
        return pcsCaseEntity.getClaims().stream()
            .findFirst()
            .map(ClaimEntity::getClaimIssuedDate)
            .orElse(null);
    }

    private LocalDate getClaimIssueDateLocal(PcsCaseEntity pcsCaseEntity) {
        return pcsCaseEntity.getClaims().stream()
            .findFirst()
            .map(ClaimEntity::getClaimIssuedDate)
            .map(issued -> issued.atZone(ZoneOffset.UTC)
                .withZoneSameInstant(UK_ZONE_ID)
                .toLocalDate())
            .orElse(null);
    }

    // Once a draft upload is attached to the case, CDAM asks the data store whether the user can see it, and the
    // data store looks for its document_url anywhere in the case data. Without this, every draft upload 404s.
    private void setDraftUploads(PCSCase pcsCase, long caseReference) {
        List<ListValue<UnlistedDocument>> uploads = draftCaseDataService.getOwnDraftDocumentUrls(caseReference).stream()
            .map(url -> ListValue.<UnlistedDocument>builder().value(new UnlistedDocument(url)).build())
            .toList();
        pcsCase.setDraftUploads(uploads.isEmpty() ? null : uploads);
    }

    private void setDerivedProperties(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        boolean pcqIdSet = findPartyForCurrentUser(pcsCaseEntity)
            .map(party -> party.getPcqId() != null)
            .orElse(false);

        pcsCase.setUserPcqIdSet(YesOrNo.from(pcqIdSet));

        pcsCase.setParties(mapAndWrapParties(pcsCaseEntity.getParties()));
    }

    private void setMarkdownFields(PCSCase pcsCase, long caseReference, boolean hasUnsubmittedCaseData,
                                   State state, Optional<PCSCase> draft) {
        pcsCase.setCaseTitleMarkdown(caseTitleService.buildCaseTitle(pcsCase, caseReference));

        boolean showTaskList = State.AWAITING_SUBMISSION_TO_HMCTS == state && !securityContextService.isCitizen();
        Optional<TaskList<PCSCase>> taskList = showTaskList
            ? taskListRegistry.find(resumePossessionClaim)
            : Optional.empty();
        if (taskList.isPresent()) {
            pcsCase.setNextStepsMarkdown(
                getTaskListMarkdown(taskList.get(), pcsCase, caseReference, hasUnsubmittedCaseData, draft));
            return;
        }

        if (hasUnsubmittedCaseData) {
            pcsCase.setNextStepsMarkdown("""
                                             <h2 class="govuk-heading-m">Resume claim</h2>
                                             You've already answered some questions about this claim.
                                             <br>
                                             <br>
                                             <a href="/cases/case-details/${[CASE_REFERENCE]}/trigger/%s"
                                                role="button"
                                                class="govuk-button">
                                               Continue
                                             </a>
                                             <p class="govuk-body govuk-!-font-size-19">
                                             <span><a class="govuk-link--no-visited-state" href="/cases">Cancel</a></span>
                                             </p>
                                             """.formatted(resumePossessionClaim));
        } else {
            pcsCase.setNextStepsMarkdown("""
                                             <h2 class="govuk-heading-m">Provide more details about your claim</h2>
                                             Your answers will be saved from this point so you can return to your draft
                                             later.
                                             <br>
                                             <br>
                                             <a href="/cases/case-details/${[CASE_REFERENCE]}/trigger/%s"
                                                role="button"
                                                class="govuk-button">
                                               Continue
                                             </a>
                                             <p class="govuk-body govuk-!-font-size-19">
                                             <span><a class="govuk-link--no-visited-state" href="/cases">Cancel</a></span>
                                             </p>
                                             """.formatted(resumePossessionClaim));
        }
    }

    private String getTaskListMarkdown(TaskList<PCSCase> taskList, PCSCase pcsCase, long caseReference,
                                       boolean hasUnsubmittedCaseData, Optional<PCSCase> draft) {
        PCSCase answers = draft
            .map(draftAnswers -> draftAnswers.toBuilder()
                .legislativeCountry(pcsCase.getLegislativeCountry())
                .featureFlags(pcsCase.getFeatureFlags())
                .build())
            .orElse(pcsCase);
        Set<String> savedPageIds = hasUnsubmittedCaseData
            ? draftProgressService.savedVisiblePageIds(caseReference, resumePossessionClaim, answers)
            : Set.of();

        Set<String> everSavedPageIds = hasUnsubmittedCaseData
            ? draftProgressService.everSavedVisiblePageIds(caseReference, resumePossessionClaim, answers)
            : Set.of();

        boolean hasProgress = !savedPageIds.isEmpty() || !everSavedPageIds.isEmpty();
        String heading = hasProgress ? "Resume claim" : "Provide more details about your claim";
        String introduction = hasProgress
            ? "You've already answered some questions about this claim."
            : "Your answers will be saved from this point so you can return to your draft later.";

        String startAgain = hasProgress
            ? """
            <p class="govuk-body govuk-!-font-size-19">
            <span><a class="govuk-link--no-visited-state" href="%s">Start again</a></span>
            </p>
            """.formatted(taskList.triggerPath(startPossessionClaimAgain.name()))
            : "";

        return """
            <h2 class="govuk-heading-m">%s</h2>
            <p class="govuk-body">%s</p>
            %s%s<p class="govuk-body govuk-!-font-size-19">
            <span><a class="govuk-link--no-visited-state" href="/cases">Cancel</a></span>
            </p>
            """.formatted(heading, introduction, taskList.render(answers, savedPageIds, everSavedPageIds),
                          startAgain);
    }

    private Optional<PartyEntity> findPartyForCurrentUser(PcsCaseEntity pcsCaseEntity) {
        if (securityContextService.isSystemUser()) {
            return Optional.empty();
        }

        String userId = securityContextService.getCurrentUserId();

        if (userId != null) {
            return pcsCaseEntity.getParties().stream()
                .filter(party -> userId.equals(party.getIdamId()))
                .filter(this::isActive)
                .findFirst();
        } else {
            return Optional.empty();
        }
    }

    private AddressUK convertAddress(AddressEntity address) {
        if (address == null) {
            return null;
        }

        return modelMapper.map(address, AddressUK.class);
    }

    private PcsCaseEntity loadCaseData(long caseRef) {
        return pcsCaseRepository.findByCaseReference(caseRef)
            .orElseThrow(() -> new CaseNotFoundException(caseRef));
    }

    private List<ListValue<Party>> mapAndWrapParties(Set<PartyEntity> partyEntities) {
        return partyEntities.stream()
            .filter(this::isActive)
            .map(entity -> modelMapper.map(entity, Party.class))
            .map(party -> ListValue.<Party>builder().id(party.getId()).value(party).build())
            .toList();
    }

    private boolean isActive(PartyEntity partyEntity) {
        return !partyEntity.isRemoved();
    }

    private record SubmittedCase(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
    }

}
