package uk.gov.hmcts.reform.pcs.noc;

import static java.util.Optional.of;
import static org.apache.commons.lang3.StringUtils.isNotBlank;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.GroupAccessType.SOLICITOR_ORG_CLAIMANT_ACCESS;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.DEFENDANT_SOLICITOR;
import static uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo.YES;

import static java.util.Objects.isNull;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.ChallengeQuestion;
import uk.gov.hmcts.ccd.sdk.api.ConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.NoticeOfChange;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.noc.NocAnswer;
import uk.gov.hmcts.ccd.sdk.api.noc.NocAnswersRequest;
import uk.gov.hmcts.ccd.sdk.api.noc.NocAnswersResponse;
import uk.gov.hmcts.ccd.sdk.api.noc.NocOrganisation;
import uk.gov.hmcts.ccd.sdk.api.noc.NocSubmissionResponse;
import uk.gov.hmcts.ccd.sdk.api.noc.NocSubmitContext;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.idam.IdamUserIds;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.model.NocAccessChangeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.OrganisationRepository;
import uk.gov.hmcts.reform.pcs.ccd.task.NocAccessChangeTaskComponent;
import uk.gov.hmcts.reform.pcs.exception.CaseNotFoundException;
import uk.gov.hmcts.reform.pcs.exception.PartyNotFoundException;
import uk.gov.hmcts.reform.pcs.reference.dto.OrganisationDetailsResponse;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class PcsNoticeOfChange implements CCDConfig<PCSCase, State, UserRole> {

    static final String FIRST_NAME_QUESTION_ID = "pcs-defendant-first-name";
    static final String LAST_NAME_QUESTION_ID = "pcs-defendant-last-name";
    static final String CHALLENGE_ID = "NoCChallenge";

    static final int EXPECTED_ANSWER_COUNT = 2;

    static final String DUPLICATE_DEFENDANT_NAME_CODE = "duplicateDefendantName";

    static final String DUPLICATE_DEFENDANT_NAME_MESSAGE = "A notice of change cannot be completed for this "
        + "defendant as there is more than one defendant with the same name on this case."
        + " Contact the issuing court for help.";

    static final String ORG_ALREADY_REPRESENTS_PARTY_MESSAGE =
        "Your organisation already has access to this case. "
        + "You or a colleague are already representing this client on this case. Return to case list.";

    static final String ORG_ALREADY_REPRESENTS_PARTY_CODE = "organisationAlreadyRepresents";
    static final String ORG_NOT_FOUND_CODE = "organisationNotFound";
    static final String ORG_NOT_FOUND_MESSAGE = "No organisation was found for the current user.";
    static final String INVALID_ORG_TYPE_CODE = "invalidOrganisationType";
    static final String INVALID_ORG_TYPE_MESSAGE =
        "Only a Solicitor Organisation can become a legal representative for a party in a case";
    static final String CONFLICT_OF_INTEREST_CODE = "conflictOfInterest";
    static final String CONFLICT_OF_INTEREST_MESSAGE =
        "Organisation cannot represent both claimant and defendant in the same case";
    static final String FEATURE_FLAG_DISABLED_CODE = "feature-disabled";

    static final String FEATURE_FLAG_DISABLED_MESSAGE = "The Notice of change feature is "
        + "currently disabled";


    private final PcsCaseRepository pcsCaseRepository;
    private final OrganisationService organisationService;
    private final SchedulerClient schedulerClient;
    private final FeatureToggleService featureToggleService;
    private final OrganisationRepository organisationRepository;

    @Override
    public void configure(ConfigBuilder<PCSCase, State, UserRole> builder) {

        NoticeOfChange.NoticeOfChangeBuilder<PCSCase, UserRole> noticeOfChange = builder.noticeOfChange()
            .validate(this::validate)
            .submit(this::submit);

        ChallengeQuestion.ChallengeBuilder<PCSCase, UserRole> challenge = noticeOfChange.challenge(CHALLENGE_ID);
        challenge
            .question(FIRST_NAME_QUESTION_ID, "Enter client first name")
            .answer(DEFENDANT_SOLICITOR)
            .complex(PCSCase::getDefendant1)
            .field(DefendantDetails::getFirstName)
            .done()
            .question(LAST_NAME_QUESTION_ID, "Enter client last name")
            .answer(DEFENDANT_SOLICITOR)
            .complex(PCSCase::getDefendant1)
            .field(DefendantDetails::getLastName);

        builder.event(NocAccessChangeTaskComponent.NOTICE_OF_CHANGE_APPLIED_EVENT_ID)
            .forAllStates()
            .name(NocAccessChangeTaskComponent.NOTICE_OF_CHANGE_APPLIED_EVENT_NAME)
            .showCondition(ShowConditions.NEVER_SHOW)
            .grant(Permission.CRU, UserRole.SYSTEM_USER)
            .grantHistoryOnly(JUDICIAL_HISTORY_ROLES)
            .grantHistoryOnly(CASEWORKER_ROLES);
    }

    public NocAnswersResponse validate(NocSubmitContext context, NocAnswersRequest request) {
        if (isFeatureDisabled()) {
            return NocAnswersResponse.invalid(FEATURE_FLAG_DISABLED_CODE, FEATURE_FLAG_DISABLED_MESSAGE);
        }

        Optional<NocAnswersResponse> validationError = validateRequest(request);
        if (validationError.isPresent()) {
            return validationError.get();
        }

        PcsCaseEntity pcsCase = loadCase(request.caseId());
        List<PartyEntity> matches = matchingDefendants(pcsCase, request);
        validationError = validateMatches(matches);
        if (validationError.isPresent()) {
            return validationError.get();
        }

        PartyEntity matchedParty = matches.getFirst();
        OrganisationDetailsResponse organisation = organisationService.getOrganisationDetails(context.userId());
        if (isNull(organisation)) {
            return NocAnswersResponse.invalid(ORG_NOT_FOUND_CODE, ORG_NOT_FOUND_MESSAGE);
        }

        if (organisationRepository
            .isOrganisationLinkedToPartyAndActive(organisation.getOrganisationIdentifier(), matchedParty.getId())) {
            return NocAnswersResponse.invalid(ORG_ALREADY_REPRESENTS_PARTY_CODE, ORG_ALREADY_REPRESENTS_PARTY_MESSAGE);
        }

        return checkConflictOfInterest(pcsCase, organisation)
            .orElseGet(() -> NocAnswersResponse.verified(
                new NocOrganisation(organisation.getOrganisationIdentifier(), organisation.getName())
            ));
    }

    public NocSubmissionResponse submit(NocSubmitContext context, NocAnswersRequest request) {
        PcsCaseEntity pcsCase = loadCase(request.caseId());
        PartyEntity matchedParty = matchingDefendants(pcsCase, request).getFirst();
        String currentUserId = currentUserId(context);
        OrganisationDetailsResponse organisationDetails =
            organisationService.getOrganisationDetails(currentUserId);

        if (isNull(organisationDetails)) {
            return NocSubmissionResponse.invalid(ORG_NOT_FOUND_CODE, ORG_NOT_FOUND_MESSAGE);
        }

        NocAccessChangePlan accessChangePlan = planAccessChanges(
            pcsCase,
            matchedParty,
            context,
            organisationDetails
        );

        scheduleAccessChanges(accessChangePlan);

        return NocSubmissionResponse.approved(DEFENDANT_SOLICITOR.getRole());
    }

    private NocAccessChangePlan planAccessChanges(
        PcsCaseEntity pcsCase,
        PartyEntity matchedParty,
        NocSubmitContext context,
        OrganisationDetailsResponse organisationDetailsResponse
    ) {
        List<NocAccessChangeTaskData> changes = new ArrayList<>();
        changes.add(accessChange(pcsCase.getCaseReference(), context, organisationDetailsResponse,
                                 matchedParty.getId()));
        return new NocAccessChangePlan(changes);
    }

    private NocAccessChangeTaskData accessChange(
        long caseReference,
        NocSubmitContext context,
        OrganisationDetailsResponse organisationDetailsResponse,
        UUID partyId
    ) {
        return NocAccessChangeTaskData.builder()
            .caseReference(String.valueOf(caseReference))
            .organisationDetailsResponse(organisationDetailsResponse)
            .userId(context.userId())
            .email(context.email())
            .firstName(context.givenName())
            .lastName(context.familyName())
            .partyId(partyId.toString())
            .eventIdempotencyKey(UUID.randomUUID())
            .build();
    }

    private void scheduleAccessChanges(NocAccessChangePlan accessChangePlan) {
        accessChangePlan.changes().forEach(change -> schedulerClient.scheduleIfNotExists(
            NocAccessChangeTaskComponent.NOC_ACCESS_CHANGE_TASK_DESCRIPTOR
                .instance(taskId(change))
                .data(change)
                .scheduledTo(Instant.now())
        ));
    }

    private String taskId(NocAccessChangeTaskData change) {
        return "noc-%s-%s-%s".formatted(
            change.getCaseReference(),
            change.getUserId(),
            change.getPartyId()
        );
    }

    private Optional<NocAnswersResponse> validateRequest(NocAnswersRequest request) {
        if (request == null || request.answers() == null || request.answers().isEmpty()) {
            return of(NocAnswersResponse.answersEmpty());
        }

        if (request.answers().size() != EXPECTED_ANSWER_COUNT) {
            return of(NocAnswersResponse.answersMismatchQuestions(
                EXPECTED_ANSWER_COUNT,
                request.answers().size()
            ));
        }

        if (request.answers().stream().noneMatch(answer -> FIRST_NAME_QUESTION_ID.equals(answer.questionId()))) {
            return of(NocAnswersResponse.noAnswerProvidedForQuestion(FIRST_NAME_QUESTION_ID));
        }

        if (request.answers().stream().noneMatch(answer -> LAST_NAME_QUESTION_ID.equals(answer.questionId()))) {
            return of(NocAnswersResponse.noAnswerProvidedForQuestion(LAST_NAME_QUESTION_ID));
        }

        return Optional.empty();
    }

    private PcsCaseEntity loadCase(long caseReference) {
        return pcsCaseRepository.findByCaseReference(caseReference)
            .orElseThrow(() -> new CaseNotFoundException(caseReference));
    }

    private List<PartyEntity> matchingDefendants(PcsCaseEntity pcsCase, NocAnswersRequest request) {
        Map<String, String> answersById = Map.of(
            FIRST_NAME_QUESTION_ID, getAnswer(request, FIRST_NAME_QUESTION_ID),
            LAST_NAME_QUESTION_ID, getAnswer(request, LAST_NAME_QUESTION_ID)
        );

        return pcsCase.getParties().stream()
            .filter(Objects::nonNull)
            .filter(this::isDefendant)
            .filter(partyEntity -> partyEntity.getNameKnown() == YES
                && isNotBlank(partyEntity.getFirstName()) && isNotBlank(partyEntity.getLastName()))
            .filter(party -> namesMatch(party, answersById))
            .toList();
    }

    private Optional<NocAnswersResponse> validateMatches(List<PartyEntity> matches) {
        if (matches.isEmpty()) {
            return of(NocAnswersResponse.answersNotMatchedAnyLitigant());
        }
        if (matches.size() > 1) {
            return of(NocAnswersResponse.invalid(DUPLICATE_DEFENDANT_NAME_CODE, DUPLICATE_DEFENDANT_NAME_MESSAGE));
        }
        return Optional.empty();
    }

    private Optional<NocAnswersResponse> checkConflictOfInterest(PcsCaseEntity caseEntity,
                                                                 OrganisationDetailsResponse orgDetails) {
        if (!SOLICITOR_ORG_CLAIMANT_ACCESS.getOrganisationProfileId().equals(orgDetails.getOrgProfileId())) {
            return of(NocAnswersResponse.invalid(INVALID_ORG_TYPE_CODE, INVALID_ORG_TYPE_MESSAGE));
        }
        PartyEntity claimant = caseEntity.getParties().stream()
            .filter(PartyEntity::isClaimCreator)
            .findFirst().orElseThrow(() -> {
                log.error("Unable to find claimant Party");
                return new PartyNotFoundException("Unable to find claimant Party");
            });

        if (orgDetails.getOrganisationIdentifier().equals(claimant.getOrganisationId())) {
            return of(NocAnswersResponse.invalid(CONFLICT_OF_INTEREST_CODE, CONFLICT_OF_INTEREST_MESSAGE));
        }
        return Optional.empty();
    }

    private boolean isDefendant(PartyEntity party) {
        return party.getClaimParties().stream()
            .anyMatch(claimParty -> claimParty.getRole() == PartyRole.DEFENDANT);
    }

    private String getAnswer(NocAnswersRequest request, String questionId) {
        return request.answers().stream()
            .filter(answer -> questionId.equals(answer.questionId()))
            .findFirst()
            .map(NocAnswer::value)
            .orElse("");
    }

    private boolean namesMatch(PartyEntity party, Map<String, String> answersById) {
        return normalise(party.getFirstName()).equals(normalise(answersById.get(FIRST_NAME_QUESTION_ID)))
            && normalise(party.getLastName()).equals(normalise(answersById.get(LAST_NAME_QUESTION_ID)));
    }

    private String normalise(String value) {
        return value.trim().replaceAll("\\s+", " ").toLowerCase();
    }

    private String currentUserId(NocSubmitContext context) {
        return IdamUserIds.normalise(context.userId());
    }

    private record NocAccessChangePlan(List<NocAccessChangeTaskData> changes) {
    }

    private boolean isFeatureDisabled() {
        return !this.featureToggleService.isEnabled(FeatureFlag.CUI_RESPOND_TO_CLAIM_LR);

    }
}
