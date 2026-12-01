package uk.gov.hmcts.reform.pcs.ccd.event.baliff.addnote;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalEventId;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalRejection;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalStartRequest;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalStartResponse;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalSubmitRequest;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.AddBailiffNoteRequest;
import uk.gov.hmcts.reform.pcs.ccd.service.BailiffNoteService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.BailiffRoles.BAILIFF_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventStates.addBailiffNoteStates;

@Component
@RequiredArgsConstructor
public class AddBailiffNote implements CCDConfig<PCSCase, State, UserRole> {

    private static final ExternalEventId<Void, AddBailiffNoteRequest> ADD_BAILIFF_NOTE =
        ExternalEventId.of("ext:addBailiffNote", Void.class, AddBailiffNoteRequest.class);
    private static final int MAX_NOTE_LENGTH = 6800;

    private final BailiffNoteService bailiffNoteService;
    private final FeatureToggleService featureToggleService;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {

        configBuilder
            .externalEvent(ADD_BAILIFF_NOTE, this::submit)
            .forStates(addBailiffNoteStates())
            .name("Add a bailiff note")
            .showCondition(ShowConditions.and(
                ShowConditions.featureFlagsEnabled(FeatureFlag.ASSESS_RISK_LEVEL),
                ShowConditions.fieldEquals("enfShowConditions.addBailiffNote", YesOrNo.YES)
            ))
            .grant(Permission.CRU, CASEWORKER_ROLES)
            .grant(Permission.CRU, BAILIFF_ROLES)
            .grant(Set.of(Permission.R), JUDICIAL_HISTORY_ROLES) // For viewing the history
            .onStart(this::start);
    }

    private ExternalStartResponse<Void> start(ExternalStartRequest externalStartRequest) {
        requireAddBailiffNote();

        return ExternalStartResponse.started(null);
    }

    private ExternalSubmitResponse<State> submit(ExternalSubmitRequest<AddBailiffNoteRequest> submitRequest) {
        requireAddBailiffNote();

        long caseReference = submitRequest.caseReference();
        AddBailiffNoteRequest addBailiffNoteRequest = submitRequest.payload();

        validateRequest(addBailiffNoteRequest);

        bailiffNoteService.addBailiffNote(caseReference, addBailiffNoteRequest);

        return ExternalSubmitResponse.accepted(
            "Bailiff note added", "Added a bailiff note to the risk assessment");
    }

    void requireAddBailiffNote() {
        if (!featureToggleService.isEnabled(FeatureFlag.ASSESS_RISK_LEVEL)) {
            throw ExternalRejection.because("Adding a bailiff note is not available");
        }
    }

    private static void validateRequest(AddBailiffNoteRequest addBailiffNoteRequest) {
        String noteContent = addBailiffNoteRequest.getNoteContent();
        if (noteContent == null || noteContent.isBlank()) {
            throw ExternalRejection.because("Note content must not be null or blank");
        } else if (noteContent.length() > MAX_NOTE_LENGTH) {
            throw ExternalRejection
                .because("Note content must not be longer than %d characters".formatted(MAX_NOTE_LENGTH));
        }
    }

}
