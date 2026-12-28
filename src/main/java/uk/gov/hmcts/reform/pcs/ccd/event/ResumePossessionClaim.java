package uk.gov.hmcts.reform.pcs.ccd.event;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.FieldCollection.FieldCollectionBuilder;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.callback.MidEvent;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.ClaimTaskListHooks;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeesAndPayTaskData;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeService;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.reference.dto.OrganisationDetailsResponse;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static java.util.Optional.ofNullable;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.domain.CompletionNextStep.SUBMIT_AND_PAY_NOW;
import static uk.gov.hmcts.reform.pcs.ccd.domain.State.AWAITING_SUBMISSION_TO_HMCTS;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;
import static uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter.BR_DELIMITER;
import static uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType.CLAIM;
import static uk.gov.hmcts.reform.pcs.feesandpay.task.FeesAndPayTaskComponent.FEES_AND_PAY_TASK_DESCRIPTOR;

@Slf4j
@Component
@AllArgsConstructor
public class ResumePossessionClaim implements CCDConfig<PCSCase, State, UserRole> {

    static final String SUMMARY_PAGE_ID = "claimSummary";

    static final String SUMMARY_UNAVAILABLE = "<p class=\"govuk-body\">Your answers cannot be shown here. "
        + "Check them in the case tabs before you continue.</p>";

    public static final String TASK_LIST_NOT_COMPLETE =
        "You must complete every section of the task list before you submit your claim";

    private final PcsCaseService pcsCaseService;
    private final PartyService partyService;
    private final SecurityContextService securityContextService;
    private final OrganisationService organisationService;
    private final SchedulerClient schedulerClient;
    private final DraftCaseDataService draftCaseDataService;
    private final AddressFormatter addressFormatter;
    private final FeeService feeService;
    private final MoneyFormatter moneyFormatter;
    private final ResumePossessionClaimConfigurer resumePossessionClaimConfigurer;
    private final NotificationService notificationService;
    private final FeatureFlagView featureFlagView;
    private final ClaimTaskListHooks taskListHooks;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        EventBuilder<PCSCase, UserRole, State> eventBuilder =
            configBuilder
                .decentralisedEvent(resumePossessionClaim.name(), this::submit, this::start)
                .forStates(EventStates.resumePossessionClaim())
                .name("Make a claim")
                .showCondition(ShowConditions.NEVER_SHOW)
                .grant(Permission.CRUD, UserRole.PCS_SOLICITOR)
                .grant(Permission.CRUD, UserRole.GA_CLAIMANT_SOLICITOR)
                .grant(Permission.CRUD, UserRole.CLAIMANT)
                .grantHistoryOnly(JUDICIAL_HISTORY_ROLES)
                .showSummary()
                .endButtonLabel("${endButtonLabel}")
                .taskList(taskList -> taskList
                    .tab(ClaimTaskListSections.TAB_ID)
                    .submitSection(ClaimTaskListSections.CHECK_AND_SUBMIT)
                    .incompleteMessage(TASK_LIST_NOT_COMPLETE)
                    .summaryPage(SUMMARY_PAGE_ID, "Check your answers",
                        "Check your answers before you continue to the statement of truth.")
                    .summaryUnavailable(SUMMARY_UNAVAILABLE)
                    .startAgain("Start again", "Start your claim again",
                        "If you start again, all the answers you have given so far will be deleted. "
                            + "You cannot undo this.",
                        "Do you want to delete your answers and start again?", "Continue")
                    .startAgainRoles(UserRole.PCS_SOLICITOR, UserRole.GA_CLAIMANT_SOLICITOR)
                    .intro("Provide more details about your claim",
                        "Your answers will be saved from this point so you can return to your draft later.",
                        "Resume claim", "You've already answered some questions about this claim.")
                    .cancelLink("Cancel", "/cases"));

        resumePossessionClaimConfigurer.configurePages(new ClaimPageBuilder(eventBuilder));
    }

    /**
     * The task list saves a legal representative's answers on every page. A citizen has no task list, so their
     * answers are saved here instead.
     */
    private class ClaimPageBuilder extends PageBuilder {

        ClaimPageBuilder(EventBuilder<PCSCase, UserRole, State> eventBuilder) {
            super(eventBuilder);
        }

        @Override
        public FieldCollectionBuilder<PCSCase, State, EventBuilder<PCSCase, UserRole, State>> page(String id) {
            return super.page(id, afterPage(null));
        }

        @Override
        public FieldCollectionBuilder<PCSCase, State, EventBuilder<PCSCase, UserRole, State>> page(
            String id, MidEvent<PCSCase, State> midEventCallback) {
            return super.page(id, afterPage(midEventCallback));
        }

        private MidEvent<PCSCase, State> afterPage(MidEvent<PCSCase, State> pageMidEvent) {
            return (details, detailsBefore) -> {
                AboutToStartOrSubmitResponse<PCSCase, State> response =
                    pageMidEvent == null ? null : pageMidEvent.handle(details, detailsBefore);
                if (!taskListHooks.usesTaskList()) {
                    draftCaseDataService.patchUnsubmittedEventData(
                        details.getId(), details.getData(), resumePossessionClaim);
                }
                return response != null ? response : AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                    .data(details.getData())
                    .build();
            };
        }
    }


    private PCSCase start(EventPayload<PCSCase, State> eventPayload) {
        long caseReference = eventPayload.caseReference();
        PCSCase caseData = eventPayload.caseData();

        featureFlagView.setCaseFields(caseData);
        setUnsubmittedCaseDataFlag(caseReference, caseData);

        // A legal representative's saved answers are already in the case data, and take precedence over the values
        // filled in here, which apply only where the draft holds none.
        final boolean resumingSavedAnswers = caseData.getHasUnsubmittedCaseData() == YesOrNo.YES
            && taskListHooks.usesTaskList();

        ensureClaimantDetails(caseData);

        AddressUK propertyAddress = caseData.getPropertyAddress();
        if (propertyAddress == null) {
            throw new IllegalStateException("Cannot resume claim without property address already set");
        }

        LegislativeCountry legislativeCountry = caseData.getLegislativeCountry();
        if (legislativeCountry == null) {
            throw new IllegalStateException("Cannot resume claim without legislative country already set");
        }

        List<DynamicStringListElement> listItems = Arrays.stream(ClaimantType.values())
            .filter(value -> value.isApplicableFor(legislativeCountry))
            .map(value -> DynamicStringListElement.builder().code(value.name()).label(value.getLabel())
                .build())
            .toList();

        DynamicStringList claimantTypeList = resumingSavedAnswers ? caseData.getClaimantType() : null;
        if (claimantTypeList == null) {
            claimantTypeList = new DynamicStringList();
            caseData.setClaimantType(claimantTypeList);
        }
        claimantTypeList.setListItems(listItems);

        StartFilledValues startValues = startFilledValues();
        if (resumingSavedAnswers) {
            startValues.fillMissing(caseData);
            caseData.setHasUnsubmittedCaseData(YesOrNo.NO);
            caseData.setResumeClaimKeepAnswers(null);
        } else {
            startValues.set(caseData);
        }

        pcsCaseService.allocateRegionId(caseData);

        return caseData;
    }

    private StartFilledValues startFilledValues() {
        String userEmail = securityContextService.getCurrentUserDetails().getSub();
        OrganisationDetailsResponse orgDetails = organisationService.getOrganisationDetailsForCurrentUser();
        String organisationName = orgDetails != null ? orgDetails.getName() : null;
        AddressUK organisationAddress = organisationService.getOrganisationAddress(orgDetails);
        return new StartFilledValues(
            YesOrNo.from(organisationName != null), organisationName, userEmail, organisationAddress,
            addressFormatter.formatMediumAddress(organisationAddress, BR_DELIMITER),
            YesOrNo.from(organisationAddress != null));
    }

    private void ensureClaimantDetails(PCSCase caseData) {
        caseData.setClaimantInformation(getClaimantInfo(caseData));
        if (caseData.getClaimantContactPreferences() == null) {
            caseData.setClaimantContactPreferences(ClaimantContactPreferences.builder().build());
        }
    }

    /**
     * Start fills in read-only fields that are not answers: the claimant's name, email and address from the user and
     * their organisation, and the case management location. Manage Case sends them back only from the pages visited
     * in the session, and the task list's draft keeps answers alone, so a claim saved and then submitted or saved
     * again from a later section arrives without them, and they are worked out again.
     */
    private void refillStartValues(PCSCase caseData) {
        ensureClaimantDetails(caseData);
        startFilledValues().fillAbsent(caseData);
        if ((caseData.getCaseManagementLocationNumber() == null || caseData.getRegionId() == null)
            && caseData.getPropertyAddress() != null && caseData.getLegislativeCountry() != null) {
            pcsCaseService.allocateRegionId(caseData);
        }
    }

    /**
     * The values start fills in for the current user, which a saved draft's own values take precedence over except
     * for the contact email.
     */
    private record StartFilledValues(YesOrNo orgNameFound, String claimantName, String contactEmail,
                                     AddressUK organisationAddress, String formattedAddress,
                                     YesOrNo orgAddressFound) {

        void set(PCSCase caseData) {
            ClaimantInformation information = caseData.getClaimantInformation();
            ClaimantContactPreferences preferences = caseData.getClaimantContactPreferences();
            information.setOrgNameFound(orgNameFound);
            if (claimantName != null) {
                information.setClaimantName(claimantName);
            }
            preferences.setClaimantContactEmail(contactEmail);
            preferences.setOrganisationAddress(organisationAddress);
            preferences.setFormattedClaimantContactAddress(formattedAddress);
            preferences.setOrgAddressFound(orgAddressFound);
        }

        void fillMissing(PCSCase caseData) {
            ClaimantContactPreferences preferences = caseData.getClaimantContactPreferences();
            if (!Objects.equals(preferences.getClaimantContactEmail(), contactEmail)) {
                // The user confirms their own email, not the one a colleague confirmed
                preferences.setIsCorrectClaimantContactEmail(null);
            }
            preferences.setClaimantContactEmail(contactEmail);
            fillAbsent(caseData);
        }

        void fillAbsent(PCSCase caseData) {
            ClaimantInformation information = caseData.getClaimantInformation();
            ClaimantContactPreferences preferences = caseData.getClaimantContactPreferences();
            if (information.getOrgNameFound() == null) {
                information.setOrgNameFound(orgNameFound);
            }
            if (information.getClaimantName() == null) {
                information.setClaimantName(claimantName);
            }
            if (preferences.getClaimantContactEmail() == null) {
                preferences.setClaimantContactEmail(contactEmail);
            }
            if (preferences.getOrganisationAddress() == null) {
                preferences.setOrganisationAddress(organisationAddress);
            }
            if (preferences.getFormattedClaimantContactAddress() == null) {
                preferences.setFormattedClaimantContactAddress(formattedAddress);
            }
            if (preferences.getOrgAddressFound() == null) {
                preferences.setOrgAddressFound(orgAddressFound);
            }
        }
    }

    private void setUnsubmittedCaseDataFlag(long caseReference, PCSCase caseData) {
        boolean hasUnsubmittedCaseData = draftCaseDataService
            .hasUnsubmittedCaseData(caseReference, resumePossessionClaim);

        log.debug("Draft data check result: caseReference={}, hasUnsubmittedData={}",
            caseReference, hasUnsubmittedCaseData);

        caseData.setHasUnsubmittedCaseData(YesOrNo.from(hasUnsubmittedCaseData));
    }

    @Transactional
    public SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        long caseReference = eventPayload.caseReference();
        PCSCase pcsCase = eventPayload.caseData();
        refillStartValues(pcsCase);

        if (pcsCase.getCompletionNextStep() == SUBMIT_AND_PAY_NOW) {
            return submitClaim(caseReference, pcsCase);
        } else {
            notificationService.sendClaimantDraftSavedForLaterEmailNotification(caseReference, pcsCase);
            return saveForLater();
        }
    }

    public SubmitResponse<State> submitClaim(long caseReference, PCSCase pcsCase) {
        pcsCaseService.createMainClaimOnCase(caseReference, pcsCase);

        draftCaseDataService.deleteUnsubmittedCaseData(caseReference, resumePossessionClaim);

        FeeDetails feeDetails = scheduleCaseIssueFeePayment(caseReference, getClaimantParty(caseReference));

        String caseIssueFee = moneyFormatter.formatFee(feeDetails.getFeeAmount());
        return SubmitResponse.<State>builder()
            .confirmationBody(getPaymentConfirmationMarkdown(caseIssueFee, caseReference))
            .state(State.PENDING_CASE_ISSUED)
            .build();
    }

    private PartyEntity getClaimantParty(long caseReference) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        return partyService.getPrimaryClaimantPartyEntity(pcsCaseEntity);
    }

    private SubmitResponse<State> saveForLater() {
        return SubmitResponse.<State>builder()
            .confirmationBody(getClaimSavedMarkdown(taskListHooks.usesTaskList()))
            .state(AWAITING_SUBMISSION_TO_HMCTS)
            .build();
    }

    private ClaimantInformation getClaimantInfo(PCSCase caseData) {
        return ofNullable(caseData.getClaimantInformation())
            .orElse(ClaimantInformation.builder().build());
    }

    private FeeDetails scheduleCaseIssueFeePayment(long caseReference, PartyEntity claimantParty) {
        FeeDetails feeDetails = feeService.getFee(FeeType.CASE_ISSUE_FEE);
        FeesAndPayTaskData taskData = FeesAndPayTaskData.builder()
            .feeDetails(feeDetails)
            .ccdCaseNumber(String.valueOf(caseReference))
            .caseReference(caseReference)
            .responsiblePartyId(claimantParty.getId())
            .responsiblePartyName(partyService.getPartyName(claimantParty))
            .paymentCallbackHandlerType(CLAIM)
            .build();

        schedulerClient.scheduleIfNotExists(
            FEES_AND_PAY_TASK_DESCRIPTOR
                .instance(UUID.randomUUID().toString())
                .data(taskData)
                .scheduledTo(Instant.now())
        );

        return feeDetails;
    }

    private static String getPaymentConfirmationMarkdown(String caseIssueFee, long caseReference) {
        return """
            ---
            <div class="govuk-panel govuk-panel--confirmation govuk-!-padding-top-3 govuk-!-padding-bottom-3">
            <span class="govuk-panel__title govuk-!-font-size-36">Pay %s claim fee</span>
            </div>

            <h3>Make a payment</h3>

            You must pay the claim fee of %s. Your claim will not progress until this
            fee has been paid.
            <a href="/cases/case-details/%d#Service%%20Request"
                    class="govuk-link govuk-link--no-visited-state">Pay the claim fee</a>.
            """.formatted(caseIssueFee, caseIssueFee, caseReference);
    }

    private static String getClaimSavedMarkdown(boolean onTaskList) {
        String firstSteps = onTaskList
            ? """
            <li>Go to the Next steps tab and continue from the task list.</li>
            """
            : """
            <li>Resume your claim.</li>
            <li>Click through the questions.</li>
            """;
        String steps = """
            <ol class="govuk-list govuk-list--number">
            """ + firstSteps + """
            <li>Choose the ‘Submit and pay for my claim now’ option when asked
                how you’d like to complete your claim.</li>
            <li>Select the ‘Pay the claim fee’ link on the confirmation screen.</li>
            </ol>
            """;
        return """
            ---
            <div class="govuk-panel govuk-panel--confirmation govuk-!-padding-top-3 govuk-!-padding-bottom-3">
              <span class="govuk-panel__title govuk-!-font-size-36">Claim saved</span>
            </div>

            A draft of your claim has been saved. To sign, submit and pay for your claim:

            """ + steps;
    }

}
