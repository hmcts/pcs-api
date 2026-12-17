package uk.gov.hmcts.reform.pcs.ccd.event.genapp;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.callback.Submit;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.payments.response.PaymentServiceResponse;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.MakeAnApplicationResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.XuiGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.GenAppRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.OrganisationRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppDocumentGenerator;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppFeeCalculator;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppService;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppVisibilityService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.exception.PartyNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeesAndPayTaskData;
import uk.gov.hmcts.reform.pcs.feesandpay.service.PaymentService;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState.GEN_APP_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState.PENDING_GEN_APP_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.CASE_ACCESS_DENIED;
import static uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType.GEN_APP_ISSUE;
import static uk.gov.hmcts.reform.pcs.feesandpay.task.FeesAndPayTaskComponent.FEES_AND_PAY_TASK_DESCRIPTOR;

@Component("genAppSubmitEventHandler")
@RequiredArgsConstructor
public class SubmitEventHandler implements Submit<PCSCase, State> {

    // Manage Case shows a submit error exactly as returned, so a legal rep needs words, not the code that
    // pcs-frontend translates for citizens
    static final String NOT_REPRESENTING_APPLICANT =
        "You can only make an application for a party your organisation represents on this case";

    private final PcsCaseService pcsCaseService;
    private final PartyService partyService;
    private final SecurityContextService securityContextService;
    private final GenAppService genAppService;
    private final GenAppRepository genAppRepository;
    private final GenAppDocumentGenerator genAppDocumentGenerator;
    private final GenAppFeeCalculator genAppFeeCalculator;
    private final OrganisationRepository organisationRepository;
    private final ConfirmationScreenFactory confirmationScreenFactory;
    private final PaymentService paymentService;
    private final SchedulerClient schedulerClient;
    private final NotificationService notificationService;
    private final GenAppWaTaskService genAppWaTaskService;
    private final ObjectMapper objectMapper;
    private final OrganisationService organisationService;
    private final GenAppVisibilityService genAppVisibilityService;

    @Override
    public SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        long caseReference = eventPayload.caseReference();
        PCSCase caseData = eventPayload.caseData();

        GenAppRequest createGenAppRequest = getGenAppRequest(caseData);

        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        if (isCitizenNamingAnotherParty(pcsCaseEntity, createGenAppRequest)) {
            return errorResponse(CASE_ACCESS_DENIED);
        }
        PartyEntity applicantParty;
        if (isLegalRepNamingTheApplicant(createGenAppRequest)) {
            Optional<PartyEntity> representedApplicant = findApplicantTheirOrganisationRepresents(
                pcsCaseEntity, createGenAppRequest);
            if (representedApplicant.isEmpty()) {
                return errorResponse(NOT_REPRESENTING_APPLICANT);
            }
            applicantParty = representedApplicant.get();
        } else {
            applicantParty = getApplicantParty(caseReference, caseData, createGenAppRequest);
        }

        if (isDuplicateRequest(createGenAppRequest, pcsCaseEntity)) {
            return errorResponse("Application already exists for client reference");
        }

        FeeDetails feeDetails = genAppFeeCalculator.getApplicationFeeDetails(createGenAppRequest)
            .orElse(null);

        boolean paymentRequired = feeDetails != null;

        GenAppState initialState = paymentRequired ? PENDING_GEN_APP_ISSUED : GEN_APP_ISSUED;

        GenAppEntity genAppEntity = genAppService
            .createGenAppEntity(createGenAppRequest, pcsCaseEntity, applicantParty, initialState);

        if (isXuiJourney(createGenAppRequest)) {
            return handleXuiSubmit(paymentRequired, caseReference, createGenAppRequest, genAppEntity, feeDetails);
        } else {
            return handleCuiSubmit(paymentRequired, caseReference, genAppEntity, initialState, feeDetails);
        }
    }

    private SubmitResponse<State> handleXuiSubmit(boolean paymentRequired,
                                                  long caseReference,
                                                  GenAppRequest genAppRequest,
                                                  GenAppEntity genAppEntity,
                                                  FeeDetails feeDetails) {

        if (!paymentRequired) {
            genAppDocumentGenerator.createSubmissionDocument(caseReference, genAppEntity);
            genAppWaTaskService.createReviewGenAppTask(caseReference, genAppEntity);
            genAppWaTaskService.createTranslationTaskForGenApp(genAppEntity);
        } else {
            schedulePaymentServiceRequest(genAppEntity, caseReference, feeDetails);
        }

        return confirmationScreenFactory
            .buildConfirmationScreenResponse(genAppRequest, caseReference, feeDetails);
    }

    private SubmitResponse<State> handleCuiSubmit(boolean paymentRequired,
                                                  long caseReference,
                                                  GenAppEntity genAppEntity,
                                                  GenAppState initialState,
                                                  FeeDetails feeDetails) {
        if (!paymentRequired) {
            genAppDocumentGenerator.createSubmissionDocument(caseReference, genAppEntity);
            notificationService.sendGenAppReceivedEmail(genAppEntity);
            genAppWaTaskService.createReviewGenAppTask(caseReference, genAppEntity);
            genAppWaTaskService.createTranslationTaskForGenApp(genAppEntity);

            MakeAnApplicationResponse response = MakeAnApplicationResponse.builder()
                .state(initialState)
                .build();

            return SubmitResponse.<State>builder()
                .confirmationBody(toJson(response))
                .build();

        } else {

            String serviceRequestReference = createPaymentServiceRequest(genAppEntity, caseReference, feeDetails);

            MakeAnApplicationResponse response = MakeAnApplicationResponse.builder()
                .state(initialState)
                .serviceRequestReference(serviceRequestReference)
                .feeAmount(feeDetails.getFeeAmount())
                .build();

            return SubmitResponse.<State>builder()
                .confirmationBody(toJson(response))
                .build();
        }
    }

    private void schedulePaymentServiceRequest(GenAppEntity genAppEntity, long caseReference, FeeDetails feeDetails) {
        FeesAndPayTaskData taskData = createFeesAndPayTaskData(genAppEntity, caseReference, feeDetails);

        schedulerClient.scheduleIfNotExists(
            FEES_AND_PAY_TASK_DESCRIPTOR
                .instance(UUID.randomUUID().toString())
                .data(taskData)
                .scheduledTo(Instant.now())
        );
    }

    private String createPaymentServiceRequest(GenAppEntity genAppEntity, long caseReference, FeeDetails feeDetails) {
        FeesAndPayTaskData taskData = createFeesAndPayTaskData(genAppEntity, caseReference, feeDetails);

        PaymentServiceResponse paymentServiceResponse = paymentService.createServiceRequest(taskData);
        return paymentServiceResponse.getServiceRequestReference();
    }

    private FeesAndPayTaskData createFeesAndPayTaskData(GenAppEntity genAppEntity,
                                                        long caseReference,
                                                        FeeDetails feeDetails) {

        UserInfo currentUserDetails = securityContextService.getCurrentUserDetails();

        return FeesAndPayTaskData.builder()
            .feeDetails(feeDetails)
            .ccdCaseNumber(String.valueOf(caseReference))
            .caseReference(caseReference)
            .responsiblePartyName(currentUserDetails.getName())
            .paymentCallbackHandlerType(GEN_APP_ISSUE)
            .relatedEntityId(genAppEntity.getId())
            .build();
    }

    private PartyEntity getApplicantParty(long caseReference, PCSCase caseData, GenAppRequest genAppRequest) {
        if (genAppRequest.getApplicantPartyId() != null) {
            UUID applicantPartyId = UUID.fromString(genAppRequest.getApplicantPartyId());
            return partyService.getPartyEntityById(applicantPartyId, caseReference);
        }

        if (caseData.getCurrentRepresentedPartyId() != null) {
            UUID representedPartyId = UUID.fromString(caseData.getCurrentRepresentedPartyId());
            validateCurrentUserIsLegalRepForParty(organisationService.requireOrganisationIdForCurrentUser(),
                                                  representedPartyId);
            return partyService.getPartyEntityByEntityId(representedPartyId, caseReference);
        } else {
            return partyService.getPartyEntityByIdamId(securityContextService.getCurrentUserId(), caseReference);
        }
    }

    private boolean isCitizenNamingAnotherParty(PcsCaseEntity pcsCaseEntity, GenAppRequest genAppRequest) {
        if (genAppRequest.getApplicantPartyId() == null || !isCitizen()) {
            return false;
        }
        String currentUserId = securityContextService.getCurrentUserId();
        return pcsCaseEntity.getParties().stream()
            .noneMatch(party -> party.getId().toString().equals(genAppRequest.getApplicantPartyId())
                && !party.isRemoved()
                && currentUserId != null
                && currentUserId.equals(party.getIdamId()));
    }

    private boolean isLegalRepNamingTheApplicant(GenAppRequest genAppRequest) {
        return genAppRequest.getApplicantPartyId() != null && !isCitizen();
    }

    /**
     * A legal representative may name only a party their organisation represents as the applicant.
     *
     * @return The named party, or empty if it is not on the case, has been removed, or their organisation does not
     *     represent it
     */
    private Optional<PartyEntity> findApplicantTheirOrganisationRepresents(PcsCaseEntity pcsCaseEntity,
                                                                          GenAppRequest genAppRequest) {
        // An rd-professional failure is raised, not read as "this user has no organisation", so an outage
        // doesn't look like a refusal
        String organisationId = organisationService.requireOrganisationIdForCurrentUser();
        if (organisationId == null || organisationId.isBlank()) {
            return Optional.empty();
        }
        return pcsCaseEntity.getParties().stream()
            .filter(party -> party.getId().toString().equals(genAppRequest.getApplicantPartyId())
                && !party.isRemoved())
            .filter(party -> genAppVisibilityService.isPartyRepresentedByOrganisation(organisationId, party))
            .findFirst();
    }

    private boolean isCitizen() {
        UserInfo userInfo = securityContextService.getCurrentUserDetails();
        return userInfo != null && userInfo.getRoles() != null
            && userInfo.getRoles().contains(UserRole.CITIZEN.getRole());
    }

    private void validateCurrentUserIsLegalRepForParty(String organisationIdForCurrentUser, UUID representedPartyId) {
        boolean isLegalRepForParty = organisationRepository
            .isOrganisationLinkedToPartyAndActive(organisationIdForCurrentUser, representedPartyId);

        if (!isLegalRepForParty) {
            throw new PartyNotFoundException("No matching party found represented by current user");
        }
    }

    // This event can handle requests from ExUI and pcs_frontend, so return the one that
    // was used for the current invocation
    private static GenAppRequest getGenAppRequest(PCSCase caseData) {
        return Optional.ofNullable((GenAppRequest) caseData.getXuiGenAppRequest())
            .filter(xuiGenAppRequest -> xuiGenAppRequest.getApplicationType() != null)
            .orElseGet(caseData::getCitizenGenAppRequest);
    }

    private boolean isDuplicateRequest(GenAppRequest genAppRequest, PcsCaseEntity pcsCaseEntity) {
        String clientReference = genAppRequest.getClientReference();
        return clientReference != null
            && genAppRepository.existsByPcsCaseAndClientReference(pcsCaseEntity, clientReference);
    }

    private static SubmitResponse<State> errorResponse(String errorMessage) {
        return SubmitResponse.<State>builder()
            .errors(List.of(errorMessage))
            .build();
    }

    private static boolean isXuiJourney(GenAppRequest genAppRequest) {
        return genAppRequest instanceof XuiGenAppRequest;
    }

    private String toJson(MakeAnApplicationResponse makeAnApplicationResponse) {
        try {
            return objectMapper.writeValueAsString(makeAnApplicationResponse);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialise JSON", e);
        }
    }

}
