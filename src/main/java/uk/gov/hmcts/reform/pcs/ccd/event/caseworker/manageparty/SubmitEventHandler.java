package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.manageparty;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.callback.Submit;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.DynamicList;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.AddPartyDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.ManagePartyOptions;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.UpdatePartyDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.caseworker.manageparty.AddPartyService;
import uk.gov.hmcts.reform.pcs.ccd.service.caseworker.manageparty.RemovePartyService;
import uk.gov.hmcts.reform.pcs.ccd.service.caseworker.manageparty.UpdatePartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.ConfirmationPanelBuilder;

import java.util.UUID;

@Component("managePartySubmitEventHandler")
@RequiredArgsConstructor
@Slf4j
public class SubmitEventHandler implements Submit<PCSCase, State> {

    private final PcsCaseService pcsCaseService;
    private final AddPartyService addPartyService;
    private final UpdatePartyService updatePartyService;
    private final RemovePartyService removePartyService;
    private final ConfirmationPanelBuilder confirmationPanelBuilder;

    @Override
    public SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {

        PCSCase caseData = eventPayload.caseData();
        AddPartyDetails partyDetails = caseData.getAddPartyDetails();

        if (partyDetails.getManagePartyOptions() == ManagePartyOptions.UPDATE) {
            UpdatePartyDetails updatePartyDetails = caseData.getUpdatePartyDetails();
            try {
                updatePartyService.updateParty(updatePartyDetails, eventPayload.caseReference());
            } catch (OptimisticLockingFailureException exception) {
                log.warn("Party {} changed since the form was opened for case {}",
                         updatePartyDetails.getPartyToUpdate().getValueCode(), eventPayload.caseReference());
                throw new ResponseStatusException(HttpStatus.CONFLICT, null, exception);
            }

            return SubmitResponse.<State>builder()
                .confirmationBody(buildUpdateConfirmationMarkdown(caseData, eventPayload.caseReference()))
                .build();
        } else if (partyDetails.getManagePartyOptions() == ManagePartyOptions.ADD_PARTY) {
            PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(eventPayload.caseReference());
            ClaimEntity mainClaim = pcsCaseEntity.getClaims().getFirst();
            DynamicList partyRadioList = partyDetails.getPartyRadioList();
            UUID actingForPartyId = partyRadioList != null ? partyRadioList.getValueCode() : null;
            addPartyService.addParty(partyDetails, pcsCaseEntity, mainClaim, actingForPartyId);

            return SubmitResponse.<State>builder()
                .confirmationBody(buildAddConfirmationMarkdown(caseData, eventPayload.caseReference()))
                .build();
        } else if (isRemovePartyJourneyEnabled(caseData)) {
            RemovePartyService.RemovedParty removedParty = removePartyService.removeParty(
                caseData.getRemovePartyDetails(), eventPayload.caseReference());

            return SubmitResponse.<State>builder()
                .confirmationBody(buildRemoveConfirmationMarkdown(
                    caseData, eventPayload.caseReference(), removedParty))
                .build();
        }

        return SubmitResponse.<State>builder()
            .build();
    }

    private boolean isRemovePartyJourneyEnabled(PCSCase caseData) {
        FeatureFlags featureFlags = caseData.getFeatureFlags();
        return caseData.getAddPartyDetails().getManagePartyOptions() == ManagePartyOptions.REMOVE_PARTY
            && featureFlags != null
            && featureFlags.getRelease1dot4Enabled() == VerticalYesNo.YES;
    }

    private String buildAddConfirmationMarkdown(PCSCase pcsCase, long caseReference) {
        AddPartyDetails partyDetails = pcsCase.getAddPartyDetails();

        String partyDescription = switch (partyDetails.getAddPartyType()) {
            case CLAIMANT -> "Claimant %s".formatted(
                joinFirstAndLastName(partyDetails.getClaimantFirstName(), partyDetails.getClaimantLastName()));
            case DEFENDANT -> "Defendant %s".formatted(
                joinFirstAndLastName(partyDetails.getFirstName(), partyDetails.getLastName()));
            case LITIGATION_FRIEND -> "Litigation friend %s".formatted(joinFirstAndLastName(
                partyDetails.getLitigationFriendFirstName(), partyDetails.getLitigationFriendLastName()));
        };

        return buildConfirmationMarkdown(partyDescription + " added", caseReference, pcsCase);
    }

    private String buildUpdateConfirmationMarkdown(PCSCase pcsCase, long caseReference) {
        UpdatePartyDetails updatePartyDetails = pcsCase.getUpdatePartyDetails();

        String partyDescription = switch (updatePartyDetails.getPartyType()) {
            case CLAIMANT -> "Claimant's";
            case DEFENDANT -> "Defendant's";
            case LITIGATION_FRIEND -> "Litigation friend's";
        };

        return buildConfirmationMarkdown(partyDescription + " details updated", caseReference, pcsCase);
    }

    private String buildRemoveConfirmationMarkdown(PCSCase pcsCase, long caseReference,
                                                   RemovePartyService.RemovedParty removedParty) {
        String partyDescription = removedParty.partyRole() == PartyRole.CLAIMANT
            ? "Claimant %s".formatted(removedParty.partyName())
            : "Defendant %s".formatted(removedParty.partyName());

        return buildConfirmationMarkdown(partyDescription + " removed", caseReference, pcsCase);
    }

    private String joinFirstAndLastName(String firstName, String lastName) {
        return firstName + " " + lastName;
    }

    private String buildConfirmationMarkdown(String title, long caseReference, PCSCase caseData) {

        String confirmationPanel = confirmationPanelBuilder
            .buildStandardConfirmationPanel(title, caseData, caseReference);

        return """
            ---
            %s

            <h3 class="govuk-heading-s">What happens next</h3>
            <p class="govuk-body govuk-!-margin-bottom-6">The case record will be updated.</p>
            """.formatted(confirmationPanel);
    }

}
