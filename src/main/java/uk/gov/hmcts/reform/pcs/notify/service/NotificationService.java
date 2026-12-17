package uk.gov.hmcts.reform.pcs.notify.service;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyContactDetailsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyOrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.config.NotificationTemplateConfiguration;
import uk.gov.hmcts.reform.pcs.exception.PartyNotFoundException;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.notify.entities.CaseNotification;
import uk.gov.hmcts.reform.pcs.notify.exception.NotificationException;
import uk.gov.hmcts.reform.pcs.notify.model.EmailNotificationRequest;
import uk.gov.hmcts.reform.pcs.notify.model.EmailNotificationResponse;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationRecipient;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationStatus;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationType;
import uk.gov.hmcts.reform.pcs.notify.model.OrganisationNotificationRecipient;
import uk.gov.hmcts.reform.pcs.notify.model.SendEmailTaskData;
import uk.gov.hmcts.reform.pcs.notify.repository.NotificationRepository;
import uk.gov.hmcts.reform.pcs.notify.task.SendEmailTaskComponent;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.TemplatePersonalisation;
import uk.gov.service.notify.SendEmailResponse;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.Optional;
import java.util.UUID;
import java.util.Map;
import java.util.HashMap;

import static org.apache.commons.lang3.StringUtils.isBlank;

@Service
@Slf4j
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final PartyService partyService;
    private final SchedulerClient schedulerClient;
    private final NotificationTemplateConfiguration templateConfiguration;
    private final NotificationPersonalisationFactory notificationPersonalisationFactory;
    private final PcsCaseService pcsCaseService;

    public EmailNotificationResponse sendDefendantResponseNoCounterclaimEmailNotification(
        DefendantResponseEntity defendantResponse
    ) {
        return sendEmail(
            defendantRecipient(defendantResponse),
            EmailTemplate.RESPONSE_NO_COUNTERCLAIM,
            NotificationClaimType.NO_COUNTER_CLAIM,
            notificationPersonalisationFactory.forDefendant(defendantResponse)
        );
    }

    public EmailNotificationResponse sendDefendantResponseCounterclaimPaymentRequiredEmailNotification(
        DefendantResponseEntity defendantResponse
    ) {
        return sendEmail(
            defendantRecipient(defendantResponse),
            EmailTemplate.RESPONSE_WITH_COUNTERCLAIM_PAYMENT_REQUIRED,
            NotificationClaimType.COUNTER_CLAIM,
            notificationPersonalisationFactory.counterclaimPaymentRequired(defendantResponse)
        );
    }

    public EmailNotificationResponse sendDefendantResponseCounterclaimPaymentSuccessEmailNotification(
        DefendantResponseEntity defendantResponse,
        String paymentReference
    ) {
        return sendEmail(
            defendantRecipient(defendantResponse),
            EmailTemplate.COUNTERCLAIM_PAYMENT_SUCCESS,
            NotificationClaimType.COUNTER_CLAIM,
            notificationPersonalisationFactory.counterclaimSuccess(defendantResponse, paymentReference)
        );
    }

    public EmailNotificationResponse sendDefendantResponseCounterclaimNoPaymentRequiredEmailNotification(
        DefendantResponseEntity defendantResponse
    ) {
        return sendEmail(
            defendantRecipient(defendantResponse),
            EmailTemplate.RESPONSE_WITH_COUNTERCLAIM_NO_PAYMENT_REQUIRED,
            NotificationClaimType.COUNTER_CLAIM,
            notificationPersonalisationFactory.forDefendant(defendantResponse)
        );
    }


    public EmailNotificationResponse sendDefendantResponseConfirmationToLegalRepresentativeNoCounterClaim(
        OrganisationEntity organisationEntity,
        PcsCaseEntity pcsCaseEntity,
        DefendantResponseEntity defendantResponse) {

        return sendEmailForOrganisation(
            organisationRecipient(
                organisationEntity,
                pcsCaseEntity,
                defendantResponse.getParty(),
                defendantResponse
            ),
            EmailTemplate.RESPONSE_NO_COUNTERCLAIM_LEGAL_REP,
            NotificationClaimType.NO_COUNTER_CLAIM,
            notificationPersonalisationFactory.forOrganisation(organisationEntity,
                                                               pcsCaseEntity));
    }

    public EmailNotificationResponse sendDefendantResponseConfirmationToLegalRepresentativePaymentRequired(
        OrganisationEntity organisationEntity,
        PcsCaseEntity pcsCaseEntity,
        DefendantResponseEntity defendantResponse) {

        return sendEmailForOrganisation(
            organisationRecipient(
                organisationEntity,
                pcsCaseEntity,
                defendantResponse.getParty(),
                defendantResponse
            ),
            EmailTemplate.RESPONSE_WITH_COUNTERCLAIM_PAYMENT_REQUIRED_LEGAL_REP,
            NotificationClaimType.COUNTER_CLAIM,
            notificationPersonalisationFactory.counterclaimPaymentRequired(organisationEntity,
                                                               pcsCaseEntity));
    }

    public EmailNotificationResponse sendDefendantResponseConfirmationToLegalRepresentativeNoPaymentRequired(
        OrganisationEntity organisationEntity,
        PcsCaseEntity pcsCaseEntity,
        DefendantResponseEntity defendantResponse) {

        return sendEmailForOrganisation(
            organisationRecipient(
                organisationEntity,
                pcsCaseEntity,
                defendantResponse.getParty(),
                defendantResponse
            ),
            EmailTemplate.RESPONSE_SUBMITTED_COUNTERCLAIM_NOT_SUBMITTED,
            NotificationClaimType.COUNTER_CLAIM,
            notificationPersonalisationFactory.forOrganisation(organisationEntity,
                                                               pcsCaseEntity));
    }

    public EmailNotificationResponse sendDefendantResponseCounterclaimToOrganisationPaymentSuccess(
        OrganisationEntity organisation,
        String paymentReference,
        PcsCaseEntity pcsCaseEntity,
        DefendantResponseEntity defendantResponse) {

        return sendEmailForOrganisation(
            organisationRecipient(
                organisation,
                pcsCaseEntity,
                defendantResponse.getParty(),
                defendantResponse
            ),
            EmailTemplate.COUNTERCLAIM_PAYMENT_SUCCESS_LEGAL_REP,
            NotificationClaimType.COUNTER_CLAIM,
            notificationPersonalisationFactory.counterclaimSuccessOrganisation(defendantResponse,
                                                                           paymentReference,
                                                                           organisation));
    }

    public EmailNotificationResponse sendClaimantDraftSavedForLaterEmailNotification(
        long caseReference,
        PCSCase pcsCase
    ) {
        NotificationRecipient recipient = claimantRecipient(caseReference, pcsCase);

        if (recipient.email() == null) {
            log.info("Skipping email notification to claimant on case: {}", caseReference);
            return null;
        }

        try {
            return sendEmail(
                recipient,
                EmailTemplate.MAKE_A_CLAIM_CLAIM_SAVED_FOR_LATER,
                NotificationClaimType.POSSESSION_CLAIM,
                notificationPersonalisationFactory.forClaimant(caseReference, pcsCase)
            );
        } catch (Exception e) {
            log.error("Failed to send draft saved email notification for case reference: {}", caseReference, e);
            return null;
        }
    }

    /**
     * Tells a citizen claimant their draft claim is saved, at the email address they chose for updates or, until they
     * have chosen, their account's. Nothing is sent while the template has no id for the current release, and a
     * failure is logged rather than thrown, so the save it follows stands.
     *
     * @param user the signed-in citizen
     */
    public EmailNotificationResponse sendCitizenClaimSavedForLaterEmailNotification(
        PcsCaseEntity pcsCase,
        CitizenPossessionClaim claim,
        UserInfo user
    ) {
        long caseReference = pcsCase.getCaseReference();
        try {
            if (!templateConfiguration.isConfigured(EmailTemplate.CITIZEN_CLAIM_SAVED_FOR_LATER)) {
                log.warn("Skipping citizen claim saved for later email on case {}: no template is configured",
                    caseReference);
                return null;
            }

            String email = citizenClaimantEmail(claim.getClaimant(), user);
            if (isBlank(email)) {
                log.info("Skipping citizen claim saved for later email on case {}: no email address", caseReference);
                return null;
            }

            return sendEmail(
                new NotificationRecipient(email, null, pcsCase, null, PartyRole.CLAIMANT),
                EmailTemplate.CITIZEN_CLAIM_SAVED_FOR_LATER,
                NotificationClaimType.POSSESSION_CLAIM,
                notificationPersonalisationFactory.forCitizenClaimSavedForLater(caseReference, claim, user)
            );
        } catch (Exception e) {
            log.error("Failed to send citizen claim saved for later email for case reference: {}", caseReference, e);
            return null;
        }
    }

    private static String citizenClaimantEmail(ClientClaimantDetails claimant, UserInfo user) {
        if (claimant != null && claimant.getContactByEmail() == VerticalYesNo.NO
            && !isBlank(claimant.getEmailAddress())) {
            return claimant.getEmailAddress();
        }
        return user != null ? user.getSub() : null;
    }

    public EmailNotificationResponse sendClaimantDefendantHasMadeCounterclaimEmailNotification(ClaimEntity claim) {
        return sendEmail(
            claimantRecipient(claim),
            EmailTemplate.MAKE_A_CLAIM_DEFENDANT_MADE_COUNTERCLAIM,
            NotificationClaimType.COUNTER_CLAIM,
            notificationPersonalisationFactory.forClaimant(claim)
        );
    }

    public EmailNotificationResponse sendClaimantDefendantResponseReceivedEmailNotification(ClaimEntity claim) {
        return sendEmail(
            claimantRecipient(claim),
            EmailTemplate.MAKE_A_CLAIM_DEFENDANT_RESPONSE_RECEIVED,
            NotificationClaimType.NO_COUNTER_CLAIM,
            notificationPersonalisationFactory.forClaimant(claim)
        );
    }

    /**
     * Emails the claimant that their claim is issued. A claimant who made the claim in the citizen service gets the
     * citizen template, which links to their claim's dashboard there, because they can't open Manage Case. While
     * that template has no id for the current release (it has none before release 1.4), they get the same email as
     * any other claimant.
     */
    public EmailNotificationResponse sendClaimantClaimIssuedEmailNotification(ClaimEntity claim) {
        if (claim.isCitizenClaim() && templateConfiguration.isConfigured(EmailTemplate.CITIZEN_CLAIM_ISSUED)) {
            return sendEmail(
                claimantRecipient(claim),
                EmailTemplate.CITIZEN_CLAIM_ISSUED,
                NotificationClaimType.POSSESSION_CLAIM,
                notificationPersonalisationFactory.forCitizenClaimant(claim)
            );
        }

        return sendEmail(
            claimantRecipient(claim),
            EmailTemplate.MAKE_A_CLAIM_CLAIM_ISSUED,
            NotificationClaimType.POSSESSION_CLAIM,
            notificationPersonalisationFactory.forClaimant(claim)
        );
    }

    public void sendGenAppReceivedEmail(GenAppEntity genAppEntity) {
        PartyEntity applicantPartyEntity = genAppEntity.getParty();

        sendEmail(
                partyRecipient(applicantPartyEntity),
                EmailTemplate.GENERAL_APPLICATION_RECEIVED,
                NotificationClaimType.GENERAL_APPLICATION,
                notificationPersonalisationFactory.forParty(applicantPartyEntity, genAppEntity.getPcsCase())
        );
    }

    public void sendWritOfPossessionEmail(PartyEntity claimant) {
        sendEmail(partyRecipient(claimant), EmailTemplate.WRIT_OF_POSSESSION, NotificationClaimType.ENFORCEMENT);
    }

    public void sendWarrantOfPossessionEmail(PartyEntity claimant) {
        sendEmail(partyRecipient(claimant), EmailTemplate.WARRANT_OF_POSSESSION, NotificationClaimType.ENFORCEMENT);
    }

    public void sendNoticeOfChangeCompletedEmailNotification(PartyEntity defendant) {
        sendEmail(
            partyRecipient(defendant),
            EmailTemplate.NOTICE_OF_CHANGE_COMPLETED,
            NotificationClaimType.NOTICE_OF_CHANGE,
            notificationPersonalisationFactory.noticeOfChangeCompleted(defendant, defendant.getPcsCase())
        );
    }

    public EmailNotificationResponse sendNoticeOfChangeNoLongerRepresentingEmailNotification(
        OrganisationEntity outgoingRepresentative,
        PartyEntity representedDefendant
    ) {
        PcsCaseEntity pcsCase = representedDefendant.getPcsCase();
        ClaimPartyContactDetailsEntity contactDetails =
            this.getClaimPartyContactDetailsForCase(outgoingRepresentative, pcsCase);
        String outgoingEmail = contactDetails != null ? contactDetails.getEmailAddress() : null;

        return sendEmail(
            legalRepresentativeRecipient(representedDefendant, outgoingEmail),
            EmailTemplate.NOTICE_OF_CHANGE_NO_LONGER_REPRESENTING,
            NotificationClaimType.NOTICE_OF_CHANGE,
            notificationPersonalisationFactory.noticeOfChangeNoLongerRepresenting(outgoingRepresentative, pcsCase)
        );
    }

    public EmailNotificationResponse sendNoticeOfChangeCompleteLegalRepEmailNotification(
        OrganisationEntity legalRepresentativeOrganisation,
        PartyEntity representedDefendant,
        String legalRepEmail
    ) {
        return sendEmail(
            legalRepresentativeRecipient(representedDefendant, legalRepEmail),
            EmailTemplate.NOTICE_OF_CHANGE_COMPLETE_LEGAL_REP,
            NotificationClaimType.NOTICE_OF_CHANGE,
            notificationPersonalisationFactory.noticeOfChangeCompleteLegalRep(
                legalRepresentativeOrganisation, representedDefendant)
        );
    }

    public void sendNoticeOfChangeNonRepresentedPartiesEmailNotification(PartyEntity representedDefendant) {
        PcsCaseEntity pcsCase = representedDefendant.getPcsCase();

        List<PartyEntity> recipients = new ArrayList<>();
        getActivePartiesByRole(pcsCase, PartyRole.CLAIMANT).stream()
            .findFirst()
            .ifPresent(recipients::add);

        pcsCase.getClaims().getFirst().getClaimParties().stream()
            .filter(claimParty -> claimParty.getRole() == PartyRole.DEFENDANT)
            .map(ClaimPartyEntity::getParty)
            .filter(this::isActiveParty)
            .filter(defendant -> !defendant.getId().equals(representedDefendant.getId()))
            .forEach(recipients::add);

        for (PartyEntity recipient : recipients) {
            if (recipient.getEmailAddress() == null) {
                log.info("Skipping notice of change email to party {}: no email address", recipient.getId());
                continue;
            }

            sendEmail(
                partyRecipient(recipient),
                EmailTemplate.NOTICE_OF_CHANGE_OTHER_PARTY_REPRESENTED,
                NotificationClaimType.NOTICE_OF_CHANGE,
                notificationPersonalisationFactory.forParty(recipient, pcsCase)
            );
        }
    }

    private List<PartyEntity> getActivePartiesByRole(PcsCaseEntity pcsCase, PartyRole role) {
        return pcsCase.getClaims().getFirst().getClaimParties().stream()
            .filter(claimParty -> claimParty.getRole() == role)
            .map(ClaimPartyEntity::getParty)
            .filter(this::isActiveParty)
            .toList();
    }

    private boolean isActiveParty(PartyEntity party) {
        return party != null && !party.isRemoved();
    }

    /** Tells a party their notice of hearing is on their case, in Welsh when the notice is in Welsh. */
    public void sendHearingNoticeEmail(PcsCaseEntity pcsCase, PartyEntity recipient, PartyRole role, boolean welsh) {
        sendHearingNoticeEmail(pcsCase, recipient, role,
            welsh ? EmailTemplate.NOTICE_OF_HEARING_WELSH : EmailTemplate.NOTICE_OF_HEARING);
    }

    private void sendHearingNoticeEmail(PcsCaseEntity pcsCase, PartyEntity recipient, PartyRole role,
                                        EmailTemplate template) {
        sendCaseDocumentEmail(pcsCase, recipient, role, template, NotificationClaimType.HEARING,
            notificationPersonalisationFactory.hearingNotice(pcsCase, recipient, null),
            legalRep -> notificationPersonalisationFactory.hearingNotice(pcsCase, recipient, legalRep));
    }

    /** Tells a party an order has been issued to them, or a defendant's legal representative when they have one. */
    public void sendOrderIssuedEmail(PcsCaseEntity pcsCase, PartyEntity recipient, PartyRole role) {
        sendCaseDocumentEmail(pcsCase, recipient, role, EmailTemplate.ORDER_ISSUED, NotificationClaimType.ORDER,
            notificationPersonalisationFactory.orderIssued(recipient, pcsCase),
            legalRep -> notificationPersonalisationFactory.orderIssued(legalRep, pcsCase));
    }

    // A defendant with an active legal representative is emailed through them; anyone else directly, if they accept
    // email.
    private void sendCaseDocumentEmail(PcsCaseEntity pcsCase, PartyEntity recipient, PartyRole role,
                                       EmailTemplate template, NotificationClaimType claimType,
                                       TemplatePersonalisation partyPersonalisation,
                                       Function<OrganisationEntity, TemplatePersonalisation> legalRepPersonalisation) {
        ClaimEntity claim = pcsCase.getClaims().getFirst();
        OrganisationEntity legalRep = role == PartyRole.DEFENDANT ? activeLegalRep(recipient) : null;

        if (legalRep != null) {
            ClaimPartyContactDetailsEntity contactDetails = getClaimPartyContactDetailsForCase(legalRep, pcsCase);
            sendEmailForOrganisation(
                new OrganisationNotificationRecipient(
                    contactDetails != null ? contactDetails.getEmailAddress() : null, recipient, pcsCase, claim),
                template,
                claimType,
                legalRepPersonalisation.apply(legalRep)
            );
        } else {
            sendEmail(
                new NotificationRecipient(recipient.getEmailAddress(), recipient, pcsCase, claim, role),
                template,
                claimType,
                partyPersonalisation
            );
        }
    }

    /**
     * Tells a recipient their hearing change notice is on their case, as {@link #sendHearingNoticeEmail} does for a
     * notice of hearing. The notice of hearing email describes a new listing, so nothing is sent until the hearing
     * change notice template is configured.
     */
    public void sendHearingChangeNoticeEmail(PcsCaseEntity pcsCase, PartyEntity recipient, PartyRole role,
                                             boolean welsh) {
        EmailTemplate template = welsh
            ? EmailTemplate.HEARING_CHANGE_NOTICE_WELSH : EmailTemplate.HEARING_CHANGE_NOTICE;
        if (!templateConfiguration.isConfigured(template)) {
            log.warn("Skipping hearing change notice email for party {}: no template is configured",
                recipient.getId());
            return;
        }
        sendHearingNoticeEmail(pcsCase, recipient, role, template);
    }

    private static OrganisationEntity activeLegalRep(PartyEntity party) {
        return party.getClaimPartyOrganisationList().stream()
            .filter(link -> YesOrNo.YES.equals(link.getActive()))
            .map(ClaimPartyOrganisationEntity::getOrganisation)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null);
    }

    private NotificationRecipient partyRecipient(PartyEntity party) {
        PcsCaseEntity pcsCase = party.getPcsCase();
        PartyRole partyRole = partyService.getPartyRole(party);
        return new NotificationRecipient(
                party.getEmailAddress(),
                party,
                pcsCase,
                pcsCase.getClaims().getFirst(),
                partyRole
        );
    }

    /**
     * Schedules an email notification to be sent based on the provided request data.
     * The method generates a unique task ID and notification ID, creates the necessary
     * state, and schedules the email sending task. If the task is already scheduled,
     * it prevents duplicate scheduling.
     *
     * @param emailRequest the request object containing details needed to send the email,
     *                     such as email address, template ID, personalisation details,
     *                     reference, and email reply-to ID
     * @param pcsCase the associated case entity
     * @param claim the associated claim entity
     * @param party the associated party entity
     * @return an instance of EmailNotificationResponse containing the task ID, notification status,
     *         and notification ID associated with the scheduled email notification
     */
    public EmailNotificationResponse scheduleEmailNotification(
        EmailNotificationRequest emailRequest,
        PcsCaseEntity pcsCase,
        ClaimEntity claim,
        PartyEntity party
    ) {
        return scheduleEmailNotification(emailRequest, pcsCase, claim, party, null);
    }

    /**
     * As {@link #scheduleEmailNotification(EmailNotificationRequest, PcsCaseEntity, ClaimEntity, PartyEntity)},
     * also recording the enforcement application the email is about.
     *
     * @param enfApplication the associated enforcement application, or null if the email is not about one
     */
    public EmailNotificationResponse scheduleEmailNotification(
        EmailNotificationRequest emailRequest,
        PcsCaseEntity pcsCase,
        ClaimEntity claim,
        PartyEntity party,
        EnforcementApplicationEntity enfApplication
    ) {
        String taskId = UUID.randomUUID().toString();

        CaseNotification caseNotification = createCaseNotification(
            emailRequest,
            taskId,
            pcsCase,
            claim,
            party,
            enfApplication
        );

        SendEmailTaskData taskData = new SendEmailTaskData(
            taskId,
            emailRequest.getEmailAddress(),
            emailRequest.getTemplateId(),
            emailRequest.getPersonalisation(),
            emailRequest.getReference(),
            emailRequest.getEmailReplyToId(),
            null, // notification ID will be set after sending
            caseNotification.getId()
        );

        boolean scheduled = schedulerClient.scheduleIfNotExists(
            SendEmailTaskComponent.sendEmailTask
                .instance(taskId)
                .data(taskData)
                .scheduledTo(Instant.now())
        );

        if (!scheduled) {
            log.warn("Task with ID {} already exists", taskId);
        }

        updateNotificationStatus(caseNotification, NotificationStatus.SCHEDULED, null);

        EmailNotificationResponse response = new EmailNotificationResponse();
        response.setTaskId(taskId);
        response.setStatus(NotificationStatus.SCHEDULED.toString());
        response.setNotificationId(caseNotification.getId());

        log.info("Email notification scheduled with task ID: {} and notification ID: {}",
                 taskId, caseNotification.getId());

        return response;
    }

    /**
     * Updates the status of a notification after it has been sent by associating it
     * with a provider notification identifier and updating its status to SUBMITTED.
     *
     * @param dbNotificationId the unique identifier of the notification stored in the database
     * @param sent Notify's response to the send
     */
    public void updateNotificationAfterSending(Integer dbNotificationId, SendEmailResponse sent) {
        Optional<CaseNotification> notificationOpt = notificationRepository.findById(dbNotificationId);
        if (notificationOpt.isEmpty()) {
            log.error("Notification not found with ID: {}", dbNotificationId);
            return;
        }

        CaseNotification notification = notificationOpt.get();
        notification.setSubject(sent.getSubject());
        notification.setBody(sent.getBody());
        updateNotificationStatus(notification, NotificationStatus.SUBMITTED, sent.getNotificationId());
    }

    /**
     * Updates the notification status to indicate a permanent failure after an email sending operation fails.
     * Logs the error details associated with the failure.
     *
     * @param dbNotificationId the unique identifier of the notification in the database
     * @param exception the exception containing the details of the failure
     */
    public void updateNotificationAfterFailure(Integer dbNotificationId, Exception exception) {
        Optional<CaseNotification> notificationOpt = notificationRepository.findById(dbNotificationId);
        if (notificationOpt.isEmpty()) {
            log.error("Notification not found with ID on failure: {}", dbNotificationId);
            return;
        }

        CaseNotification notification = notificationOpt.get();
        updateNotificationStatus(notification, NotificationStatus.PERMANENT_FAILURE, null);
        log.error("Email sending failed for notification ID: {}, error: {}",
                    dbNotificationId, exception.getMessage());
    }

    /**
     * Creates a new CaseNotification, sets its properties, saves it to the database,
     * and returns the saved notification.
     * Throws a NotificationException if the save operation fails.
     *
     * @param request the email notification request
     * @param taskId the identifier of the associated task for logging purposes
     * @param pcsCase the associated case entity
     * @param claim the associated claim entity
     * @param party the associated party entity
     * @param enfApplication the associated enforcement application, or null
     * @return the saved CaseNotification object
     * @throws NotificationException if an error occurs while saving the notification
     */
    private CaseNotification createCaseNotification(
        EmailNotificationRequest request,
        String taskId,
        PcsCaseEntity pcsCase,
        ClaimEntity claim,
        PartyEntity party,
        EnforcementApplicationEntity enfApplication
    ) {
        CaseNotification toSaveNotification = new CaseNotification();
        toSaveNotification.setPcsCase(pcsCase);
        toSaveNotification.setClaim(claim);
        toSaveNotification.setPartyId(party);
        toSaveNotification.setEnfApplication(enfApplication);
        toSaveNotification.setTemplate(request.getTemplateKey());
        toSaveNotification.setClaimType(request.getClaimType());
        toSaveNotification.setStatus(NotificationStatus.PENDING_SCHEDULE);
        toSaveNotification.setType(NotificationType.EMAIL);
        toSaveNotification.setRecipient(request.getEmailAddress());

        try {
            CaseNotification savedNotification = notificationRepository.save(toSaveNotification);
            log.info(
                "Case Notification with ID {} has been saved to the database with task ID {}",
                savedNotification.getId(), taskId
            );
            return savedNotification;
        } catch (DataAccessException dataAccessException) {
            log.error(
                "Failed to save Case Notification with Case ID: {}. Reason: {}",
                toSaveNotification.getPcsCase(),
                dataAccessException.getMessage(),
                dataAccessException
            );
            throw new NotificationException("Failed to save Case Notification.", dataAccessException);
        }
    }

    /**
     * Updates the status of a notification based on the provided notification ID and status string.
     * If the notification ID is not found, an error is logged, and the process terminates.
     * If the provided status string does not match a valid notification status, a warning is logged.
     *
     * @param dbNotificationId the unique identifier of the notification in the database
     * @param statusString the new status to set for the notification, represented as a string
     */
    public void updateNotificationStatus(Integer dbNotificationId, String statusString) {
        Optional<CaseNotification> notificationOpt = notificationRepository.findById(dbNotificationId);
        if (notificationOpt.isEmpty()) {
            log.error("Notification not found with ID on status update: {}", dbNotificationId);
            return;
        }

        CaseNotification notification = notificationOpt.get();
        try {
            NotificationStatus status = NotificationStatus.fromString(statusString);
            updateNotificationStatus(notification, status, null);
        } catch (IllegalArgumentException e) {
            log.warn("Unknown notification status: {}", statusString);
        }
    }

    /**
     * Updates the status of the given notification, along with relevant timestamps
     * and the provider notification ID if applicable. This method saves the updated
     * notification details to the repository.
     *
     * @param notification The notification object whose status is to be updated.
     * @param status The new status to be applied to the notification.
     * @param providerNotificationId The unique identifier of the notification from
     *        the provider, if available.
     */
    private void updateNotificationStatus(
        CaseNotification notification,
        NotificationStatus status,
        UUID providerNotificationId) {

        try {
            Instant now = Instant.now();
            notification.setStatus(status);
            notification.setLastUpdatedAt(now);

            if (providerNotificationId != null) {
                notification.setProviderNotificationId(providerNotificationId);
            }

            switch (status) {
                case SUBMITTED -> notification.setSubmittedAt(now);
                case SCHEDULED -> notification.setScheduledAt(now);
            }

            notificationRepository.save(notification);
            log.info("Updated notification status to {} for notification ID: {}",
                        status, notification.getId());
        } catch (Exception e) {
            log.error("Error updating notification status to {}: {}",
                        status, e.getMessage(), e);
        }
    }

    public EmailNotificationResponse sendEmailForOrganisation(
        OrganisationNotificationRecipient recipient,
        EmailTemplate template,
        NotificationClaimType claimType,
        TemplatePersonalisation personalisation
    ) {

        if (isBlank(recipient.email())) {
            log.info("Skipping email notification because recipient email is null");
            return null;
        }

        return scheduleEmailNotification(
            buildRequest(
                template,
                recipient.email(),
                claimType,
                personalisation
            ),
            recipient.pcsCase(),
            recipient.claim(),
            recipient.party()
        );
    }

    /**
     * Sends an email whose template has no personalisation fields.
     */
    public EmailNotificationResponse sendEmail(
        NotificationRecipient recipient,
        EmailTemplate template,
        NotificationClaimType claimType
    ) {
        return sendEmail(recipient, template, claimType, Map::of);
    }

    public EmailNotificationResponse sendEmail(
        NotificationRecipient recipient,
        EmailTemplate template,
        NotificationClaimType claimType,
        TemplatePersonalisation personalisation
    ) {
        return sendEmail(recipient, template, claimType, personalisation, template.getTemplateKey(), null);
    }

    /**
     * As {@link #sendEmail(NotificationRecipient, EmailTemplate, NotificationClaimType, TemplatePersonalisation)},
     * recording {@code templateKey} as the notification's template (for an email rendered in pcs-api, the template
     * it was rendered from rather than the generic Notify one) and the enforcement application it is about.
     *
     * @param enfApplication the enforcement application the email is about, or null
     */
    public EmailNotificationResponse sendEmail(
        NotificationRecipient recipient,
        EmailTemplate template,
        NotificationClaimType claimType,
        TemplatePersonalisation personalisation,
        String templateKey,
        EnforcementApplicationEntity enfApplication
    ) {
        if (recipient.email() == null || recipient.email().isBlank()) {
            log.info("Skipping email notification because recipient email is blank");
            return null;
        }

        PartyEntity party = recipient.party();
        if (party != null
            && recipient.recipientRole() != null
            && !partyService.canSendEmailNotification(party, recipient.recipientRole())) {
            log.info("Skipping email notification to user: {}", party.getId());
            return null;
        }

        EmailNotificationRequest request = buildRequest(
            template,
            recipient.email(),
            claimType,
            personalisation
        );
        request.setTemplateKey(templateKey);

        return scheduleEmailNotification(
            request,
            recipient.pcsCase(),
            recipient.claim(),
            recipient.party(),
            enfApplication
        );
    }

    protected EmailNotificationRequest buildRequest(
        EmailTemplate template,
        String email,
        NotificationClaimType claimType,
        TemplatePersonalisation personalisation
    ) {
        String templateId = templateConfiguration.getTemplateId(template);
        Map<String, Object> fields = personalisation.toMap();
        if (!templateConfiguration.usesRelease14(template)) {
            fields = new HashMap<>(fields);
            fields.remove("caseName");
            fields.remove("nextStepUrl");
        }

        return EmailNotificationRequest.builder()
            .templateId(templateId)
            .emailAddress(email)
            .personalisation(fields)
            .claimType(claimType)
            .templateKey(template.getTemplateKey())
            .build();
    }

    private static String getClaimantEmailAddress(ClaimantContactPreferences claimantContactPreferences) {
        VerticalYesNo isCorrectClaimantContactEmail = claimantContactPreferences.getIsCorrectClaimantContactEmail();
        return isCorrectClaimantContactEmail == null || isCorrectClaimantContactEmail.toBoolean()
            ? claimantContactPreferences.getClaimantContactEmail()
            : claimantContactPreferences.getOverriddenClaimantContactEmail();
    }

    private NotificationRecipient claimantRecipient(long caseReference, PCSCase pcsCase) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);

        return new NotificationRecipient(
            getClaimantEmailAddress(pcsCase.getClaimantContactPreferences()),
            null,
            pcsCaseEntity,
            null,
            PartyRole.CLAIMANT
        );
    }

    private NotificationRecipient claimantRecipient(ClaimEntity claim) {
        PartyEntity claimant = partyService.getPrimaryClaimantPartyEntity(claim.getPcsCase());

        if (claimant == null) {
            throw new PartyNotFoundException("No claimant party found for claim: " + claim.getId());
        }

        return new NotificationRecipient(
            claimant.getEmailAddress(),
            claimant,
            claim.getPcsCase(),
            claim,
            PartyRole.CLAIMANT
        );
    }

    private NotificationRecipient legalRepresentativeRecipient(
        PartyEntity representedDefendant,
        String legalRepEmail
    ) {
        PcsCaseEntity pcsCase = representedDefendant.getPcsCase();

        return new NotificationRecipient(
            legalRepEmail,
            representedDefendant,
            pcsCase,
            pcsCase.getClaims().getFirst(),
            null
        );
    }

    private NotificationRecipient defendantRecipient(DefendantResponseEntity response) {
        PartyEntity defendant = response.getParty();

        if (defendant == null) {
            throw new PartyNotFoundException("No defendant party found for response: " + response.getId());
        }

        return new NotificationRecipient(
            defendant.getEmailAddress(),
            defendant,
            response.getPcsCase(),
            response.getClaim(),
            PartyRole.DEFENDANT
        );
    }

    private OrganisationNotificationRecipient organisationRecipient(
        OrganisationEntity organisation,
        PcsCaseEntity pcsCaseEntity,
        PartyEntity defendantParty,
        DefendantResponseEntity defendantResponse) {

        if (organisation == null) {
            throw new IllegalStateException("No legal representative found for response: " + defendantResponse.getId());
        }

        ClaimPartyContactDetailsEntity contactDetails =
            this.getClaimPartyContactDetailsForCase(organisation, pcsCaseEntity);
        String emailAddress = contactDetails != null ? contactDetails.getEmailAddress() : null;

        return new OrganisationNotificationRecipient(
            emailAddress,
            defendantParty,
            pcsCaseEntity,
            defendantResponse.getClaim()
        );
    }

    private ClaimPartyContactDetailsEntity getClaimPartyContactDetailsForCase(
        OrganisationEntity organisation, PcsCaseEntity pcsCase) {
        return organisation.getClaimPartyContactDetails().stream()
            .filter(contactDetailsEntity -> contactDetailsEntity.getPcsCase() != null
                && Objects.equals(contactDetailsEntity.getPcsCase().getId(), pcsCase.getId()))
            .findFirst()
            .orElse(null);
    }
}
