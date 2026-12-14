package uk.gov.hmcts.reform.pcs.ccd.page.respondpossessionclaim.page;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.Flags;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.PossessionClaimResponse;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.LegalRepPartySelectionService;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.RespondToClaimCallbackError;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PartyFlagDuplicateValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.exception.DraftVersionConflictException;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.respondPossessionClaim;

@Component
@AllArgsConstructor
@Slf4j
public class RespondToPossessionDraftSavePage implements CcdPageConfiguration {

    public static final String PAGE_ID = "respondToPossessionDraftSavePage";

    private final DraftCaseDataService draftCaseDataService;
    private final SecurityContextService securityContextService;
    private final LegalRepPartySelectionService legalRepPartySelectionService;
    private final OrganisationService organisationService;
    private final PartyFlagDuplicateValidator partyFlagDuplicateValidator;
    private final PartyService partyService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder.page(PAGE_ID, this::midEvent)
            .pageLabel("Respond To Claim Event Page")
            .label(PAGE_ID + "-info",
                   "Placeholder page to save draft data via mid event");
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        final long caseRef = details.getId();
        PossessionClaimResponse response = caseData.getPossessionClaimResponse();

        PossessionClaimResponse defendantAnswersOnly = PossessionClaimResponse.builder()
            .defendantContactDetails(response.getDefendantContactDetails())
            .defendantResponses(response.getDefendantResponses())
            .defendantFlags(response.getDefendantFlags())
            .build();

        PCSCase partialUpdate = PCSCase.builder()
            .possessionClaimResponse(defendantAnswersOnly)
            .build();

        Long expectedVersion = response.getDraftVersion();

        try {
            Long savedVersion;
            if (securityContextService.getCurrentUserDetails().getRoles().contains(UserRole.CITIZEN.getRole())) {
                List<String> flagErrors = duplicateFlagErrors(response.getDefendantFlags(), () ->
                    partyService.getPartyEntityByIdamId(securityContextService.getCurrentUserId(), caseRef));
                if (!flagErrors.isEmpty()) {
                    return error(flagErrors);
                }

                savedVersion = draftCaseDataService.saveUnsubmittedEventData(
                    caseRef, partialUpdate, respondPossessionClaim, expectedVersion);
            } else {
                String organisationId = organisationService.getOrganisationIdForCurrentUser();

                Optional<UUID> selectedPartyId =
                    legalRepPartySelectionService.getRespondingPartyId(caseRef, organisationId);
                if (selectedPartyId.isEmpty()) {
                    return error(List.of("No selected responding party id for respond to claim"));
                }
                UUID representedPartyId = selectedPartyId.get();

                List<String> flagErrors = duplicateFlagErrors(response.getDefendantFlags(), () ->
                    partyService.getPartyEntityById(representedPartyId, caseRef));
                if (!flagErrors.isEmpty()) {
                    return error(flagErrors);
                }

                savedVersion = draftCaseDataService.saveUnsubmittedEventData(
                    caseRef,
                    partialUpdate,
                    respondPossessionClaim,
                    representedPartyId,
                    organisationId,
                    expectedVersion
                );
            }
            if (expectedVersion != null) {
                defendantAnswersOnly.setDraftVersion(savedVersion);
            }
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .data(partialUpdate)
                .build();
        } catch (DraftVersionConflictException e) {
            log.warn("Rejecting draft save for case {}: {}", caseRef, e.getMessage());
            return error(List.of(RespondToClaimCallbackError.DRAFT_CHANGED));
        } catch (Exception e) {
            log.error("Failed to save draft for case {}", caseRef, e);
            return error(List.of("We couldn't save your response. Please try again or contact support."));
        }

    }

    /**
     * Checks the defendant's flags against the flags already saved on their party, so a flag a caseworker
     * added cannot be requested again. The party is only loaded when the save carries flags.
     */
    private List<String> duplicateFlagErrors(Flags defendantFlags, Supplier<PartyEntity> defendantParty) {
        if (defendantFlags == null || defendantFlags.getDetails() == null || defendantFlags.getDetails().isEmpty()) {
            return List.of();
        }
        return partyFlagDuplicateValidator.validateAgainstStoredFlags(defendantParty.get(), defendantFlags);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> error(List<String> errorMessages) {
        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .errors(errorMessages)
            .build();
    }
}
