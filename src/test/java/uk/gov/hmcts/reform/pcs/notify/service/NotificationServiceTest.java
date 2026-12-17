package uk.gov.hmcts.reform.pcs.notify.service;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.SchedulableInstance;
import com.github.kagkarlsson.scheduler.task.TaskInstance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessException;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyContactDetailsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyOrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ContactPreferencesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.PaymentAgreementEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseNameFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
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
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.BasePersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.CitizenClaimSavedForLaterPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.ClaimBasePersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.ClaimantBasePersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.CounterclaimPaymentRequiredPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.CounterclaimPaymentSuccessPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.CounterclaimPaymentSuccessPersonalisationLegalRep;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.HearingNoticePersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.NoticeOfChangeCompleteLegalRepPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.NoticeOfChangeCompletedPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.NoticeOfChangeNoLongerRepresentingPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.OrganisationBasePersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.TemplatePersonalisation;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;
import uk.gov.service.notify.SendEmailResponse;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("NotificationService Tests")
class NotificationServiceTest {

    private static final long CASE_REFERENCE = 1234567890L;

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private SchedulerClient schedulerClient;

    @Mock
    private NotificationTemplateConfiguration templateConfiguration;

    @Mock
    private PartyService partyService;

    @Mock
    private PcsCaseService pcsCaseService;

    @Mock
    private NotificationPersonalisationFactory notificationPersonalisationFactory;

    @Mock
    private AddressMapper addressMapper;

    @Captor
    private ArgumentCaptor<SchedulableInstance<SendEmailTaskData>> schedulableInstanceCaptor;

    private NotificationService notificationService;

    private static final String TEST_EMAIL = "test@example.com";
    private static final String TEMPLATE_ID = "template-123";
    private static final Integer NOTIFICATION_ID = 1;
    private static final UUID PROVIDER_NOTIFICATION_ID = UUID.randomUUID();
    private static final String STATUS_STRING = "delivered";

    @BeforeEach
    void setUp() {
        notificationService = new NotificationService(
            notificationRepository,
            partyService,
            schedulerClient,
            templateConfiguration,
            notificationPersonalisationFactory,
            pcsCaseService
        );
        lenient().when(templateConfiguration.isRelease14Enabled()).thenReturn(true);
        lenient().when(templateConfiguration.usesRelease14(any())).thenReturn(true);
    }

    @Nested
    @DisplayName("Schedule Email Notification Tests")
    class ScheduleEmailNotificationTests {

        @Test
        @DisplayName("Should successfully schedule email notification")
        void shouldSuccessfullyScheduleEmailNotification() {
            EmailNotificationRequest request = createValidEmailRequest();
            CaseNotification savedNotification = createCaseNotification();

            when(notificationRepository.save(any(CaseNotification.class))).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            EmailNotificationResponse response =
                notificationService.scheduleEmailNotification(request, createCase(), new ClaimEntity(), createParty());

            assertThat(response).isNotNull();
            assertThat(response.getTaskId()).isNotNull();
            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());
            assertThat(response.getNotificationId()).isEqualTo(savedNotification.getId());

            verify(notificationRepository, times(2)).save(any(CaseNotification.class));
            verify(schedulerClient).scheduleIfNotExists(any());
        }

        @Test
        @DisplayName("Should handle when task already exists")
        void shouldHandleWhenTaskAlreadyExists() {
            EmailNotificationRequest request = createValidEmailRequest();
            CaseNotification savedNotification = createCaseNotification();

            when(notificationRepository.save(any(CaseNotification.class))).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(false);

            EmailNotificationResponse response =
                notificationService.scheduleEmailNotification(request, createCase(), new ClaimEntity(), createParty());

            assertThat(response).isNotNull();
            assertThat(response.getTaskId()).isNotNull();
            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());

            verify(notificationRepository, times(2)).save(any(CaseNotification.class));
            verify(schedulerClient).scheduleIfNotExists(any());
        }

        @Test
        @DisplayName("Should schedule email with minimal request")
        void shouldScheduleEmailWithMinimalRequest() {
            EmailNotificationRequest request = EmailNotificationRequest.builder()
                .emailAddress(TEST_EMAIL)
                .templateId(TEMPLATE_ID)
                .build();

            CaseNotification savedNotification = createCaseNotification();

            when(notificationRepository.save(any(CaseNotification.class))).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            EmailNotificationResponse response = notificationService.scheduleEmailNotification(
                request, createCase(), new ClaimEntity(), createParty()
            );

            assertThat(response).isNotNull();
            assertThat(response.getTaskId()).isNotNull();
            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());

            verify(notificationRepository, times(2)).save(any(CaseNotification.class));
        }

        @Test
        @DisplayName("Should throw exception when database save fails")
        void shouldThrowExceptionWhenDatabaseSaveFails() {
            EmailNotificationRequest request = createValidEmailRequest();

            when(notificationRepository.save(any(CaseNotification.class)))
                .thenThrow(new DataAccessException("Database error") {});

            assertThatThrownBy(() -> notificationService
                .scheduleEmailNotification(request, createCase(), new ClaimEntity(), createParty()))
                .isInstanceOf(NotificationException.class)
                .hasMessage("Failed to save Case Notification.");

            verify(notificationRepository).save(any(CaseNotification.class));
        }

        @Test
        @DisplayName("Should create notification with correct initial status")
        void shouldCreateNotificationWithCorrectInitialStatus() {
            EmailNotificationRequest request = createValidEmailRequest();
            CaseNotification savedNotification = createCaseNotification();

            when(notificationRepository.save(any(CaseNotification.class))).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            notificationService.scheduleEmailNotification(request, createCase(), new ClaimEntity(), createParty());

            ArgumentCaptor<CaseNotification> notificationCaptor = ArgumentCaptor.forClass(CaseNotification.class);
            verify(notificationRepository, times(2)).save(notificationCaptor.capture());

            CaseNotification firstSave = notificationCaptor.getAllValues().getFirst();
            assertThat(firstSave.getStatus()).isEqualTo(NotificationStatus.PENDING_SCHEDULE);
            assertThat(firstSave.getType()).isEqualTo(NotificationType.EMAIL);
            assertThat(firstSave.getRecipient()).isEqualTo(TEST_EMAIL);

            CaseNotification secondSave = notificationCaptor.getAllValues().get(1);
            assertThat(secondSave.getStatus()).isEqualTo(NotificationStatus.SCHEDULED);
        }
    }

    @Nested
    @DisplayName("Update Notification After Sending Tests")
    class UpdateNotificationAfterSendingTests {

        @Test
        @DisplayName("Should successfully update notification after sending")
        void shouldSuccessfullyUpdateNotificationAfterSending() {
            CaseNotification notification = createCaseNotification();

            when(notificationRepository.findById(NOTIFICATION_ID)).thenReturn(Optional.of(notification));
            when(notificationRepository.save(any(CaseNotification.class))).thenReturn(notification);

            notificationService.updateNotificationAfterSending(NOTIFICATION_ID, sentEmail());

            verify(notificationRepository).findById(NOTIFICATION_ID);
            verify(notificationRepository).save(notification);

            ArgumentCaptor<CaseNotification> notificationCaptor = ArgumentCaptor.forClass(CaseNotification.class);
            verify(notificationRepository).save(notificationCaptor.capture());

            CaseNotification updatedNotification = notificationCaptor.getValue();
            assertThat(updatedNotification.getStatus()).isEqualTo(NotificationStatus.SUBMITTED);
            assertThat(updatedNotification.getProviderNotificationId()).isEqualTo(PROVIDER_NOTIFICATION_ID);
            assertThat(updatedNotification.getSubject()).isEqualTo("Notice of hearing");
            assertThat(updatedNotification.getBody()).isEqualTo("Dear Sam, your hearing is on 3 December.");
        }

        @Test
        @DisplayName("Should handle notification not found")
        void shouldHandleNotificationNotFound() {
            when(notificationRepository.findById(NOTIFICATION_ID)).thenReturn(Optional.empty());

            notificationService.updateNotificationAfterSending(NOTIFICATION_ID, sentEmail());

            verify(notificationRepository).findById(NOTIFICATION_ID);
            verify(notificationRepository, never()).save(any(CaseNotification.class));
        }

        private SendEmailResponse sentEmail() {
            return new SendEmailResponse("""
                {
                  "id": "%s",
                  "content": {"subject": "Notice of hearing", "body": "Dear Sam, your hearing is on 3 December."},
                  "template": {"id": "%s", "version": 3, "uri": "https://notify.example/template"}
                }
                """.formatted(PROVIDER_NOTIFICATION_ID, UUID.randomUUID()));
        }
    }

    @Nested
    @DisplayName("Update Notification After Failure Tests")
    class UpdateNotificationAfterFailureTests {

        @Test
        @DisplayName("Should successfully update notification after failure")
        void shouldSuccessfullyUpdateNotificationAfterFailure() {
            CaseNotification notification = createCaseNotification();
            Exception exception = new RuntimeException("Test error");

            when(notificationRepository.findById(NOTIFICATION_ID)).thenReturn(Optional.of(notification));
            when(notificationRepository.save(any(CaseNotification.class))).thenReturn(notification);

            notificationService.updateNotificationAfterFailure(NOTIFICATION_ID, exception);

            verify(notificationRepository).findById(NOTIFICATION_ID);
            verify(notificationRepository).save(notification);

            ArgumentCaptor<CaseNotification> notificationCaptor = ArgumentCaptor.forClass(CaseNotification.class);
            verify(notificationRepository).save(notificationCaptor.capture());

            CaseNotification updatedNotification = notificationCaptor.getValue();
            assertThat(updatedNotification.getStatus()).isEqualTo(NotificationStatus.PERMANENT_FAILURE);
        }

        @Test
        @DisplayName("Should handle notification not found on failure")
        void shouldHandleNotificationNotFoundOnFailure() {
            Exception exception = new RuntimeException("Test error");

            when(notificationRepository.findById(NOTIFICATION_ID)).thenReturn(Optional.empty());

            notificationService.updateNotificationAfterFailure(NOTIFICATION_ID, exception);

            verify(notificationRepository).findById(NOTIFICATION_ID);
            verify(notificationRepository, never()).save(any(CaseNotification.class));
        }
    }

    @Nested
    @DisplayName("Update Notification Status Tests")
    class UpdateNotificationStatusTests {

        @Test
        @DisplayName("Should successfully update notification status with valid status string")
        void shouldSuccessfullyUpdateNotificationStatusWithValidStatusString() {
            CaseNotification notification = createCaseNotification();

            when(notificationRepository.findById(NOTIFICATION_ID)).thenReturn(Optional.of(notification));
            when(notificationRepository.save(any(CaseNotification.class))).thenReturn(notification);

            notificationService.updateNotificationStatus(NOTIFICATION_ID, STATUS_STRING);

            verify(notificationRepository).findById(NOTIFICATION_ID);
            verify(notificationRepository).save(notification);
        }

        @Test
        @DisplayName("Should handle unknown status string")
        void shouldHandleUnknownStatusString() {
            CaseNotification notification = createCaseNotification();

            when(notificationRepository.findById(NOTIFICATION_ID)).thenReturn(Optional.of(notification));

            notificationService.updateNotificationStatus(NOTIFICATION_ID, "unknown-status");

            verify(notificationRepository).findById(NOTIFICATION_ID);
            verify(notificationRepository, never()).save(any(CaseNotification.class));
        }

        @Test
        @DisplayName("Should handle notification not found on status update")
        void shouldHandleNotificationNotFoundOnStatusUpdate() {
            when(notificationRepository.findById(NOTIFICATION_ID)).thenReturn(Optional.empty());

            notificationService.updateNotificationStatus(NOTIFICATION_ID, STATUS_STRING);

            verify(notificationRepository).findById(NOTIFICATION_ID);
            verify(notificationRepository, never()).save(any(CaseNotification.class));
        }
    }

    @Nested
    @DisplayName("Constructor Tests")
    class ConstructorTests {

        @Test
        @DisplayName("Should create service with dependencies")
        void shouldCreateServiceWithDependencies() {
            NotificationService service = new NotificationService(
                notificationRepository,
                partyService,
                schedulerClient,
                templateConfiguration,
                notificationPersonalisationFactory,
                pcsCaseService
            );

            assertThat(service).isNotNull();
        }
    }

    @Test
    @DisplayName("Should set submittedAt when status is SUBMITTED")
    void shouldSetSubmittedAtWhenStatusIsSubmitted() {
        CaseNotification notification = createCaseNotification();
        notification.setSubmittedAt(null);

        when(notificationRepository.findById(NOTIFICATION_ID)).thenReturn(Optional.of(notification));
        when(notificationRepository.save(any(CaseNotification.class))).thenReturn(notification);

        notificationService.updateNotificationStatus(NOTIFICATION_ID, "SUBMITTED");

        verify(notificationRepository).findById(NOTIFICATION_ID);

        ArgumentCaptor<CaseNotification> notificationCaptor = ArgumentCaptor.forClass(CaseNotification.class);
        verify(notificationRepository).save(notificationCaptor.capture());

        CaseNotification savedNotification = notificationCaptor.getValue();
        assertThat(savedNotification.getSubmittedAt()).isNotNull();
        assertThat(savedNotification.getSubmittedAt()).isCloseTo(Instant.now(), within(1, ChronoUnit.SECONDS));
    }

    @Test
    @DisplayName("Should handle exception when saving notification status update")
    void shouldHandleExceptionWhenSavingNotificationStatusUpdate() {
        CaseNotification notification = createCaseNotification();

        when(notificationRepository.findById(NOTIFICATION_ID)).thenReturn(Optional.of(notification));
        when(notificationRepository.save(any(CaseNotification.class)))
            .thenThrow(new DataAccessException("Database error") {});

        assertThatCode(() -> notificationService.updateNotificationStatus(NOTIFICATION_ID, STATUS_STRING))
            .doesNotThrowAnyException();

        verify(notificationRepository).findById(NOTIFICATION_ID);
        verify(notificationRepository).save(any(CaseNotification.class));
    }

    @Test
    @DisplayName("Recipient Email is blank, return null")
    void emailIsBlank_returnNull() {
        OrganisationNotificationRecipient organisationNotificationRecipient =
            new OrganisationNotificationRecipient(null, null, null, null);

        assertThat(notificationService
                       .sendEmailForOrganisation(organisationNotificationRecipient,
                                                 null, null, null))
            .isNull();
    }

    @Test
    @DisplayName("Organisation is null, throws exception")
    void organisationIsNull_throwsException() {
        DefendantResponseEntity defendantResponseEntity = DefendantResponseEntity.builder()
            .id(NOTIFICATION_ID)
            .party(null)
            .build();

        assertThatThrownBy(
            () -> notificationService.sendDefendantResponseConfirmationToLegalRepresentativeNoCounterClaim(
                null, null, defendantResponseEntity))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("No legal representative found for response: " + NOTIFICATION_ID);
    }

    @Test
    @DisplayName("Contact details are missing is null, notification fails to send")
    void contactDetailsNull_notificationDoesNotSend() {
        DefendantResponseEntity defendantResponseEntity = DefendantResponseEntity.builder()
            .id(NOTIFICATION_ID)
            .party(null)
            .build();

        OrganisationEntity organisationEntity = OrganisationEntity.builder()
            .claimPartyContactDetails(new ArrayList<>()).build();

        notificationService.sendDefendantResponseConfirmationToLegalRepresentativeNoCounterClaim(
            organisationEntity, null, defendantResponseEntity);

        verify(notificationRepository, never()).findById(NOTIFICATION_ID);
        verify(notificationRepository, never()).save(any(CaseNotification.class));
    }

    @Nested
    @DisplayName("Wrapper Email Notification Methods Tests")
    class WrapperEmailNotificationTests {

        private DefendantResponseEntity defendantResponse;

        @BeforeEach
        void setUp() {
            PartyEntity party = new PartyEntity();
            party.setEmailAddress(TEST_EMAIL);
            party.setFirstName("John");
            party.setLastName("Doe");

            ContactPreferencesEntity preferences = new ContactPreferencesEntity();
            preferences.setContactByEmail(VerticalYesNo.YES);
            party.setContactPreferences(preferences);

            PcsCaseEntity pcsCase = new PcsCaseEntity();
            pcsCase.setId(UUID.randomUUID());
            pcsCase.setCaseReference(CASE_REFERENCE);

            PaymentAgreementEntity paymentAgreement = new PaymentAgreementEntity();
            paymentAgreement.setId(1);

            defendantResponse = new DefendantResponseEntity();
            defendantResponse.setParty(party);
            defendantResponse.setPcsCase(pcsCase);
            defendantResponse.setPaymentAgreement(paymentAgreement);

            ClaimEntity claim = new ClaimEntity();
            PartyEntity claimantParty = new PartyEntity();
            claimantParty.setFirstName("Jane");
            claimantParty.setLastName("Smith");
            ClaimPartyEntity claimParty = ClaimPartyEntity.builder()
                .party(claimantParty)
                .role(PartyRole.CLAIMANT)
                .build();
            claim.setClaimParties(new ArrayList<>(List.of(claimParty)));
            defendantResponse.setClaim(claim);

            lenient().when(notificationPersonalisationFactory.forDefendant(any()))
                .thenReturn(ClaimBasePersonalisation.builder()
                    .base(BasePersonalisation.builder()
                              .firstName("John")
                              .lastName("Doe")
                              .caseNumber("1234567890")
                              .caseName("Jane Smith vs John Doe")
                              .claimantName("JANE SMITH")
                              .primaryDefendantName("JOHN DOE")
                              .build())
                    .nextStepUrl("frontEndUrl/claims")
                    .build());
            lenient().when(notificationPersonalisationFactory.counterclaimPaymentRequired(any()))
                .thenReturn(CounterclaimPaymentRequiredPersonalisation.builder()
                    .base(BasePersonalisation.builder()
                              .firstName("John")
                              .lastName("Doe")
                              .caseNumber("1234567890")
                              .caseName("Jane Smith vs John Doe")
                              .claimantName("JANE SMITH")
                              .primaryDefendantName("JOHN DOE")
                              .build())
                    .paymentUrl("frontEndUrl/claims")
                    .build());
            lenient().when(notificationPersonalisationFactory.counterclaimSuccess(any(), any()))
                .thenReturn(CounterclaimPaymentSuccessPersonalisation.builder()
                    .base(BasePersonalisation.builder()
                        .firstName("John")
                        .lastName("Doe")
                        .caseNumber("1234567890")
                        .caseName("Jane Smith vs John Doe")
                        .claimantName("JANE SMITH")
                        .primaryDefendantName("JOHN DOE")
                        .build())
                    .paymentReferenceNumber("PAY-123")
                    .build());
            lenient().when(notificationPersonalisationFactory.forClaimant(any(ClaimEntity.class)))
                .thenReturn(ClaimBasePersonalisation.builder()
                    .base(BasePersonalisation.builder()
                              .firstName("Jane")
                              .lastName("Smith")
                              .caseNumber("1234567890")
                              .caseName("Jane Smith vs John Doe")
                              .claimantName("JANE SMITH")
                              .primaryDefendantName("JOHN DOE")
                              .build())
                    .nextStepUrl("manageCaseUrl/cases/case-details/PCS/PCS/1234567890#Case%20Parties")
                    .build());
            lenient().when(notificationPersonalisationFactory
                               .forClaimant(anyLong(), any(PCSCase.class)))
                .thenReturn(ClaimantBasePersonalisation.builder()
                    .toLineClaimantName("Jane Smith")
                    .caseNumber("1234567890")
                    .caseName("Jane Smith vs John Doe")
                    .claimantName("JANE SMITH")
                    .primaryDefendantName("JOHN DOE")
                    .nextStepUrl("manageCaseUrl/cases/case-details/PCS/PCS/1234567890#Next%20steps")
                    .build());
        }

        @Test
        @DisplayName("Should send claimant defendant has made counterclaim email")
        void shouldSendClaimantDefendantHasMadeCounterclaimEmail() {
            PartyEntity claimantParty = new PartyEntity();
            claimantParty.setEmailAddress(TEST_EMAIL);
            when(partyService.getPrimaryClaimantPartyEntity(any())).thenReturn(claimantParty);
            when(partyService.canSendEmailNotification(any(), eq(PartyRole.CLAIMANT))).thenReturn(true);

            when(templateConfiguration.getTemplateId(EmailTemplate.MAKE_A_CLAIM_DEFENDANT_MADE_COUNTERCLAIM))
                .thenReturn(TEMPLATE_ID);

            CaseNotification savedNotification = createCaseNotification();
            when(notificationRepository.save(any())).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            EmailNotificationResponse response =
                notificationService.sendClaimantDefendantHasMadeCounterclaimEmailNotification(
                    defendantResponse.getClaim()
                );

            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());

            verify(templateConfiguration).getTemplateId(EmailTemplate.MAKE_A_CLAIM_DEFENDANT_MADE_COUNTERCLAIM);
            verify(notificationRepository, times(2)).save(any());
            verify(schedulerClient).scheduleIfNotExists(any());
        }

        @Test
        @DisplayName("Should send claimant defendant response received email")
        void shouldSendClaimantDefendantResponseReceivedEmail() {
            PartyEntity claimantParty = new PartyEntity();
            claimantParty.setEmailAddress(TEST_EMAIL);
            when(partyService.getPrimaryClaimantPartyEntity(any())).thenReturn(claimantParty);

            when(partyService.canSendEmailNotification(any(), any())).thenReturn(true);
            when(templateConfiguration.getTemplateId(EmailTemplate.MAKE_A_CLAIM_DEFENDANT_RESPONSE_RECEIVED))
                .thenReturn(TEMPLATE_ID);

            CaseNotification savedNotification = createCaseNotification();
            when(notificationRepository.save(any())).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            EmailNotificationResponse response =
                notificationService.sendClaimantDefendantResponseReceivedEmailNotification(
                    defendantResponse.getClaim()
                );

            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());

            verify(templateConfiguration).getTemplateId(EmailTemplate.MAKE_A_CLAIM_DEFENDANT_RESPONSE_RECEIVED);
            verify(notificationRepository, times(2)).save(any());
            verify(schedulerClient).scheduleIfNotExists(any());
        }

        @Test
        @DisplayName("Should send claimant claim issued email notification")
        void shouldSendClaimantClaimIssuedEmailNotification() {
            PartyEntity claimantParty = new PartyEntity();
            claimantParty.setEmailAddress(TEST_EMAIL);
            when(partyService.getPrimaryClaimantPartyEntity(any())).thenReturn(claimantParty);

            when(partyService.canSendEmailNotification(any(), any())).thenReturn(true);
            when(templateConfiguration.getTemplateId(EmailTemplate.MAKE_A_CLAIM_CLAIM_ISSUED))
                .thenReturn(TEMPLATE_ID);

            CaseNotification savedNotification = createCaseNotification();
            when(notificationRepository.save(any())).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            ClaimEntity claim = defendantResponse.getClaim();
            EmailNotificationResponse response =
                notificationService.sendClaimantClaimIssuedEmailNotification(claim);

            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());

            verify(templateConfiguration).getTemplateId(EmailTemplate.MAKE_A_CLAIM_CLAIM_ISSUED);

            ArgumentCaptor<CaseNotification> notificationCaptor = ArgumentCaptor.forClass(CaseNotification.class);
            verify(notificationRepository, times(2)).save(notificationCaptor.capture());

            CaseNotification firstSave = notificationCaptor.getAllValues().get(0);
            assertThat(firstSave.getPartyId()).isEqualTo(claimantParty);
            assertThat(firstSave.getClaim()).isEqualTo(claim);
            assertThat(firstSave.getTemplate()).isEqualTo(EmailTemplate.MAKE_A_CLAIM_CLAIM_ISSUED.getTemplateKey());
            assertThat(firstSave.getClaimType()).isEqualTo(NotificationClaimType.POSSESSION_CLAIM);
            assertThat(firstSave.getStatus()).isEqualTo(NotificationStatus.PENDING_SCHEDULE);

            CaseNotification secondSave = notificationCaptor.getAllValues().get(1);
            assertThat(secondSave.getStatus()).isEqualTo(NotificationStatus.SCHEDULED);

            verify(schedulerClient).scheduleIfNotExists(any());
        }

        @Test
        @DisplayName("Should send a citizen claimant the citizen claim issued email")
        void shouldSendCitizenClaimantTheCitizenClaimIssuedEmail() {
            PartyEntity claimantParty = new PartyEntity();
            claimantParty.setEmailAddress(TEST_EMAIL);
            when(partyService.getPrimaryClaimantPartyEntity(any())).thenReturn(claimantParty);
            when(partyService.canSendEmailNotification(any(), any())).thenReturn(true);
            when(templateConfiguration.isConfigured(EmailTemplate.CITIZEN_CLAIM_ISSUED)).thenReturn(true);
            when(templateConfiguration.getTemplateId(EmailTemplate.CITIZEN_CLAIM_ISSUED)).thenReturn(TEMPLATE_ID);
            when(notificationPersonalisationFactory.forCitizenClaimant(any(ClaimEntity.class)))
                .thenReturn(ClaimBasePersonalisation.builder()
                    .base(BasePersonalisation.builder()
                              .firstName("Jane")
                              .lastName("Smith")
                              .caseNumber("1234567890")
                              .caseName("Jane Smith vs John Doe")
                              .claimantName("JANE SMITH")
                              .primaryDefendantName("JOHN DOE")
                              .build())
                    .nextStepUrl("frontEndUrl/case/1234567890/claimant-dashboard")
                    .build());
            when(notificationRepository.save(any())).thenReturn(createCaseNotification());
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            ClaimEntity claim = citizenClaim();
            EmailNotificationResponse response = notificationService.sendClaimantClaimIssuedEmailNotification(claim);

            assertThat(response).isNotNull();
            verify(templateConfiguration).getTemplateId(EmailTemplate.CITIZEN_CLAIM_ISSUED);
            verify(templateConfiguration, never()).getTemplateId(EmailTemplate.MAKE_A_CLAIM_CLAIM_ISSUED);
            verify(notificationPersonalisationFactory).forCitizenClaimant(claim);
            verify(notificationPersonalisationFactory, never()).forClaimant(any(ClaimEntity.class));
        }

        @Test
        @DisplayName("Should send a citizen claimant the usual claim issued email while the citizen template has no id")
        void shouldFallBackToClaimIssuedEmailWhenCitizenTemplateNotConfigured() {
            when(templateConfiguration.isConfigured(EmailTemplate.CITIZEN_CLAIM_ISSUED)).thenReturn(false);
            PartyEntity claimantParty = new PartyEntity();
            claimantParty.setEmailAddress(TEST_EMAIL);
            when(partyService.getPrimaryClaimantPartyEntity(any())).thenReturn(claimantParty);
            when(partyService.canSendEmailNotification(any(), any())).thenReturn(true);
            when(templateConfiguration.getTemplateId(EmailTemplate.MAKE_A_CLAIM_CLAIM_ISSUED)).thenReturn(TEMPLATE_ID);
            when(notificationRepository.save(any())).thenReturn(createCaseNotification());
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            ClaimEntity claim = citizenClaim();
            EmailNotificationResponse response = notificationService.sendClaimantClaimIssuedEmailNotification(claim);

            assertThat(response).isNotNull();
            verify(templateConfiguration).isConfigured(EmailTemplate.CITIZEN_CLAIM_ISSUED);
            verify(templateConfiguration, never()).getTemplateId(EmailTemplate.CITIZEN_CLAIM_ISSUED);
            verify(notificationPersonalisationFactory).forClaimant(claim);
            verify(notificationPersonalisationFactory, never()).forCitizenClaimant(any());
        }

        @Test
        @DisplayName("Should send a legal rep claimant the usual claim issued email when the citizen template is set")
        void shouldSendLegalRepClaimantTheUsualClaimIssuedEmailWhenCitizenTemplateConfigured() {
            lenient().when(templateConfiguration.isConfigured(EmailTemplate.CITIZEN_CLAIM_ISSUED)).thenReturn(true);
            PartyEntity claimantParty = new PartyEntity();
            claimantParty.setEmailAddress(TEST_EMAIL);
            when(partyService.getPrimaryClaimantPartyEntity(any())).thenReturn(claimantParty);
            when(partyService.canSendEmailNotification(any(), any())).thenReturn(true);
            when(templateConfiguration.getTemplateId(EmailTemplate.MAKE_A_CLAIM_CLAIM_ISSUED)).thenReturn(TEMPLATE_ID);
            when(notificationRepository.save(any())).thenReturn(createCaseNotification());
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            ClaimEntity claim = defendantResponse.getClaim();
            assertThat(claim.getPcsCase() == null || !claim.getPcsCase().isCitizenClaim()).isTrue();
            EmailNotificationResponse response = notificationService.sendClaimantClaimIssuedEmailNotification(claim);

            assertThat(response).isNotNull();
            verify(templateConfiguration).getTemplateId(EmailTemplate.MAKE_A_CLAIM_CLAIM_ISSUED);
            verify(templateConfiguration, never()).getTemplateId(EmailTemplate.CITIZEN_CLAIM_ISSUED);
            verify(notificationPersonalisationFactory).forClaimant(claim);
            verify(notificationPersonalisationFactory, never()).forCitizenClaimant(any());
        }

        private ClaimEntity citizenClaim() {
            PartyEntity creator = new PartyEntity();
            creator.setClaimCreator(true);
            creator.setIdamId(UUID.randomUUID().toString());
            PcsCaseEntity pcsCase = new PcsCaseEntity();
            pcsCase.setCaseReference(CASE_REFERENCE);
            pcsCase.addParty(creator);
            ClaimEntity claim = defendantResponse.getClaim();
            claim.setPcsCase(pcsCase);
            return claim;
        }

        @Test
        @DisplayName("Should throw PartyNotFoundException when claimant is null in claimantRecipient")
        void shouldThrowPartyNotFoundExceptionWhenClaimantIsNullInClaimantRecipient() {
            when(partyService.getPrimaryClaimantPartyEntity(any())).thenReturn(null);

            UUID claimId = UUID.randomUUID();
            ClaimEntity claim = defendantResponse.getClaim();
            claim.setId(claimId);

            assertThatThrownBy(
                () -> notificationService.sendClaimantDefendantHasMadeCounterclaimEmailNotification(claim))
                .isInstanceOf(PartyNotFoundException.class)
                .hasMessage("No claimant party found for claim: " + claimId);

            verify(partyService).getPrimaryClaimantPartyEntity(any());
            verifyNoInteractions(templateConfiguration);
            verifyNoInteractions(notificationRepository);
            verifyNoInteractions(schedulerClient);
        }

        @Test
        @DisplayName("Should throw PartyNotFoundException when defendant is null in defendantRecipient")
        void shouldThrowPartyNotFoundExceptionWhenDefendantIsNullInDefendantRecipient() {
            defendantResponse.setParty(null);
            Integer responseId = 1;
            defendantResponse.setId(responseId);

            assertThatThrownBy(
                () -> notificationService.sendDefendantResponseNoCounterclaimEmailNotification(defendantResponse))
                .isInstanceOf(PartyNotFoundException.class)
                .hasMessage("No defendant party found for response: " + responseId);

            verifyNoInteractions(partyService);
            verifyNoInteractions(templateConfiguration);
            verifyNoInteractions(notificationRepository);
            verifyNoInteractions(schedulerClient);
        }

        @Test
        @DisplayName("Should send defendant response no counterclaim email")
        void shouldSendDefendantResponseNoCounterclaimEmail() {
            when(partyService.canSendEmailNotification(any(), any())).thenReturn(true);
            when(templateConfiguration.getTemplateId(EmailTemplate.RESPONSE_NO_COUNTERCLAIM))
                .thenReturn(TEMPLATE_ID);

            CaseNotification savedNotification = createCaseNotification();
            when(notificationRepository.save(any())).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            EmailNotificationResponse response =
                notificationService.sendDefendantResponseNoCounterclaimEmailNotification(defendantResponse);

            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());

            verify(templateConfiguration).getTemplateId(EmailTemplate.RESPONSE_NO_COUNTERCLAIM);

            verify(notificationRepository, times(2)).save(any());
            verify(schedulerClient).scheduleIfNotExists(any());
        }

        @Test
        @DisplayName("Should send counterclaim payment required email")
        void shouldSendCounterclaimPaymentRequiredEmail() {
            when(partyService.canSendEmailNotification(any(), any())).thenReturn(true);
            when(templateConfiguration.getTemplateId(
                EmailTemplate.RESPONSE_WITH_COUNTERCLAIM_PAYMENT_REQUIRED))
                .thenReturn(TEMPLATE_ID);

            CaseNotification savedNotification = createCaseNotification();
            when(notificationRepository.save(any())).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            CounterclaimPaymentRequiredPersonalisation personalisation =
                mock(CounterclaimPaymentRequiredPersonalisation.class);
            Map<String, Object> expectedPersonalisationMap = Map.of("foo", 1);
            when(personalisation.toMap()).thenReturn(expectedPersonalisationMap);

            when(notificationPersonalisationFactory.counterclaimPaymentRequired(defendantResponse)).thenReturn(
                personalisation);

            EmailNotificationResponse response =
                notificationService.sendDefendantResponseCounterclaimPaymentRequiredEmailNotification(
                    defendantResponse
                );

            assertThat(response).isNotNull();
            verify(templateConfiguration)
                .getTemplateId(EmailTemplate.RESPONSE_WITH_COUNTERCLAIM_PAYMENT_REQUIRED);
        }

        @Test
        @DisplayName("Should send counterclaim payment success email")
        void shouldSendCounterclaimPaymentSuccessEmail() {
            when(partyService.canSendEmailNotification(any(), any())).thenReturn(true);
            when(templateConfiguration.getTemplateId(
                EmailTemplate.COUNTERCLAIM_PAYMENT_SUCCESS))
                .thenReturn(TEMPLATE_ID);

            String paymentReference = "PAY-123";

            CaseNotification savedNotification = createCaseNotification();
            when(notificationRepository.save(any())).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            EmailNotificationResponse response =
                notificationService.sendDefendantResponseCounterclaimPaymentSuccessEmailNotification(
                    defendantResponse,
                    paymentReference
                );

            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());

            verify(templateConfiguration)
                .getTemplateId(EmailTemplate.COUNTERCLAIM_PAYMENT_SUCCESS);

            verify(notificationRepository, times(2)).save(any());
            verify(schedulerClient).scheduleIfNotExists(any());
        }

        @Test
        @DisplayName("Should send counterclaim payment success email to organisation")
        void shouldSendCounterclaimPaymentSuccessEmailToOrganisation() {
            PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().id(PROVIDER_NOTIFICATION_ID).build();
            OrganisationEntity organisationEntity = anOrganisationEntity(pcsCaseEntity);
            DefendantResponseEntity defendantResponseEntity = DefendantResponseEntity.builder().build();

            String paymentReference = "PAY-123";

            CaseNotification savedNotification = createCaseNotification();
            when(notificationRepository.save(any())).thenReturn(savedNotification);

            OrganisationBasePersonalisation organisationBasePersonalisation = OrganisationBasePersonalisation.builder()
                .organisationName("org")
                .caseNumber("123")
                .caseName("org vs Jane Smith")
                .claimantName("John Doe")
                .primaryDefendantName("Jane Smith")
                .build();

            when(notificationPersonalisationFactory.counterclaimSuccessOrganisation(defendantResponseEntity,
                                                                                    paymentReference,
                                                                                    organisationEntity))
                     .thenReturn(CounterclaimPaymentSuccessPersonalisationLegalRep.builder()
                        .base(organisationBasePersonalisation)
                        .paymentReferenceNumber(paymentReference)
                        .build()
                );

            EmailNotificationResponse response = notificationService
                .sendDefendantResponseCounterclaimToOrganisationPaymentSuccess(organisationEntity,
                                                                                       paymentReference,
                                                                                       pcsCaseEntity,
                                                                                       defendantResponseEntity);

            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());

            verify(templateConfiguration).getTemplateId(EmailTemplate
                                                            .COUNTERCLAIM_PAYMENT_SUCCESS_LEGAL_REP);
            verify(notificationRepository, times(2)).save(any());
            verify(schedulerClient).scheduleIfNotExists(any());
        }

        @Test
        @DisplayName("Recipient Email is blank, return null")
        void emailIsBlank_returnNull() {
            OrganisationNotificationRecipient organisationNotificationRecipient =
                new OrganisationNotificationRecipient(null, null, null, null);

            assertThat(notificationService
                           .sendEmailForOrganisation(organisationNotificationRecipient,
                                                     null, null, null))
                .isNull();
        }

        @Test
        @DisplayName("Should send counterclaim no payment required email")
        void shouldSendCounterclaimNoPaymentRequiredEmail() {
            when(partyService.canSendEmailNotification(any(), any())).thenReturn(true);
            when(templateConfiguration.getTemplateId(
                EmailTemplate.RESPONSE_WITH_COUNTERCLAIM_NO_PAYMENT_REQUIRED))
                .thenReturn(TEMPLATE_ID);

            CaseNotification savedNotification = createCaseNotification();
            when(notificationRepository.save(any())).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            EmailNotificationResponse response =
                notificationService.sendDefendantResponseCounterclaimNoPaymentRequiredEmailNotification(
                    defendantResponse
                );

            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());

            verify(templateConfiguration)
                .getTemplateId(EmailTemplate.RESPONSE_WITH_COUNTERCLAIM_NO_PAYMENT_REQUIRED);

            verify(notificationRepository, times(2)).save(any());
            verify(schedulerClient).scheduleIfNotExists(any());
        }

        @Test
        @DisplayName("Should NOT send email when canSendEmailNotification is false for defendant")
        void shouldNotSendEmailWhenCanSendEmailNotificationIsFalseForDefendant() {
            when(partyService.canSendEmailNotification(any(), any())).thenReturn(false);

            EmailNotificationResponse response =
                notificationService.sendDefendantResponseNoCounterclaimEmailNotification(defendantResponse);

            assertThat(response).isNull();

            verifyNoInteractions(templateConfiguration, notificationRepository, schedulerClient);
        }

        @Test
        @DisplayName("Should send email when sending to claimant")
        void shouldSendEmailWhenCanSendEmailNotificationIsFalseForClaimant() {
            PartyEntity claimantParty = new PartyEntity();
            claimantParty.setEmailAddress(TEST_EMAIL);
            when(partyService.getPrimaryClaimantPartyEntity(any())).thenReturn(claimantParty);
            when(partyService.canSendEmailNotification(any(), eq(PartyRole.CLAIMANT))).thenReturn(true);

            when(templateConfiguration.getTemplateId(EmailTemplate.MAKE_A_CLAIM_DEFENDANT_MADE_COUNTERCLAIM))
                .thenReturn(TEMPLATE_ID);

            CaseNotification savedNotification = createCaseNotification();
            when(notificationRepository.save(any())).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            EmailNotificationResponse response =
                notificationService.sendClaimantDefendantHasMadeCounterclaimEmailNotification(
                    defendantResponse.getClaim()
                );

            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());

            verify(partyService).canSendEmailNotification(any(), eq(PartyRole.CLAIMANT));
            verify(templateConfiguration).getTemplateId(EmailTemplate.MAKE_A_CLAIM_DEFENDANT_MADE_COUNTERCLAIM);
            verify(notificationRepository, times(2)).save(any());
            verify(schedulerClient).scheduleIfNotExists(any());
        }

        @Test
        @DisplayName("Should send gen app received email")
        void shouldSendGenAppReceivedEmail() {
            // Given
            String expectedTemplateId = "some template ID";
            String expectedEmailAddress = "some email address";

            when(templateConfiguration.getTemplateId(EmailTemplate.GENERAL_APPLICATION_RECEIVED))
                    .thenReturn(expectedTemplateId);

            CaseNotification savedNotification = mock(CaseNotification.class);
            when(notificationRepository.save(any())).thenReturn(savedNotification);

            PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);
            GenAppEntity genAppEntity = mock(GenAppEntity.class);
            when(genAppEntity.getPcsCase()).thenReturn(pcsCaseEntity);
            when(pcsCaseEntity.getClaims()).thenReturn(List.of(mock(ClaimEntity.class)));

            PartyEntity applicantPartyEntity = mock(PartyEntity.class);
            when(genAppEntity.getParty()).thenReturn(applicantPartyEntity);
            when(applicantPartyEntity.getPcsCase()).thenReturn(pcsCaseEntity);
            when(partyService.getPartyRole(applicantPartyEntity)).thenReturn(PartyRole.DEFENDANT);
            when(partyService.canSendEmailNotification(applicantPartyEntity, PartyRole.DEFENDANT)).thenReturn(true);
            when(applicantPartyEntity.getEmailAddress()).thenReturn(expectedEmailAddress);

            BasePersonalisation personalisation = mock(BasePersonalisation.class);
            Map<String, Object> expectedPersonalisationMap = Map.of("foo", 1);
            when(personalisation.toMap()).thenReturn(expectedPersonalisationMap);

            when(notificationPersonalisationFactory.forParty(applicantPartyEntity, pcsCaseEntity))
                    .thenReturn(personalisation);

            // When
            notificationService.sendGenAppReceivedEmail(genAppEntity);

            // Then
            verify(schedulerClient).scheduleIfNotExists(schedulableInstanceCaptor.capture());

            SchedulableInstance<SendEmailTaskData> schedulableInstance = schedulableInstanceCaptor.getValue();
            TaskInstance<SendEmailTaskData> taskInstance = schedulableInstance.getTaskInstance();
            assertThat(taskInstance.getId()).isNotNull();

            SendEmailTaskData taskData = taskInstance.getData();
            assertThat(taskData.getEmailAddress()).isEqualTo(expectedEmailAddress);
            assertThat(taskData.getTemplateId()).isEqualTo(expectedTemplateId);
            assertThat(taskData.getPersonalisation()).isEqualTo(expectedPersonalisationMap);
        }

        @Test
        @DisplayName("Should not send gen app received email when when canSendEmailNotification is false")
        void shouldNotSendGenAppReceivedEmailWhenReceipientDoesNotWantEmails() {
            // Given
            GenAppEntity genAppEntity = mock(GenAppEntity.class);
            PartyEntity applicantParty = mock(PartyEntity.class);
            PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);
            when(genAppEntity.getParty()).thenReturn(applicantParty);
            when(applicantParty.getPcsCase()).thenReturn(pcsCaseEntity);
            when(pcsCaseEntity.getClaims()).thenReturn(List.of(mock(ClaimEntity.class)));
            when(applicantParty.getEmailAddress()).thenReturn("applicant@example.com");
            when(partyService.getPartyRole(applicantParty)).thenReturn(PartyRole.DEFENDANT);
            when(partyService.canSendEmailNotification(applicantParty, PartyRole.DEFENDANT)).thenReturn(false);

            // When
            notificationService.sendGenAppReceivedEmail(genAppEntity);

            // Then
            verify(schedulerClient, never()).scheduleIfNotExists(any());
        }

        @Test
        @DisplayName("Should send writ of possession email to the claimant with no personalisation")
        void shouldSendWritOfPossessionEmail() {
            // Given
            String expectedTemplateId = "some template ID";
            String expectedEmailAddress = "claimant@example.com";

            when(templateConfiguration.getTemplateId(EmailTemplate.WRIT_OF_POSSESSION))
                .thenReturn(expectedTemplateId);

            CaseNotification savedNotification = mock(CaseNotification.class);
            when(notificationRepository.save(any())).thenReturn(savedNotification);

            PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);
            when(pcsCaseEntity.getClaims()).thenReturn(List.of(mock(ClaimEntity.class)));

            PartyEntity claimantParty = mock(PartyEntity.class);
            when(claimantParty.getPcsCase()).thenReturn(pcsCaseEntity);
            when(claimantParty.getEmailAddress()).thenReturn(expectedEmailAddress);
            when(partyService.getPartyRole(claimantParty)).thenReturn(PartyRole.CLAIMANT);
            when(partyService.canSendEmailNotification(claimantParty, PartyRole.CLAIMANT)).thenReturn(true);

            // When
            notificationService.sendWritOfPossessionEmail(claimantParty);

            // Then
            ArgumentCaptor<CaseNotification> notificationCaptor = ArgumentCaptor.forClass(CaseNotification.class);
            verify(notificationRepository, times(2)).save(notificationCaptor.capture());
            assertThat(notificationCaptor.getAllValues().get(0).getClaimType())
                .isEqualTo(NotificationClaimType.ENFORCEMENT);

            verify(schedulerClient).scheduleIfNotExists(schedulableInstanceCaptor.capture());
            SendEmailTaskData taskData = schedulableInstanceCaptor.getValue().getTaskInstance().getData();
            assertThat(taskData.getEmailAddress()).isEqualTo(expectedEmailAddress);
            assertThat(taskData.getTemplateId()).isEqualTo(expectedTemplateId);
            assertThat(taskData.getPersonalisation()).isEmpty();
        }

        @Test
        @DisplayName("Should send warrant of possession email to the claimant with no personalisation")
        void shouldSendWarrantOfPossessionEmail() {
            // Given
            String expectedTemplateId = "some template ID";
            String expectedEmailAddress = "claimant@example.com";

            when(templateConfiguration.getTemplateId(EmailTemplate.WARRANT_OF_POSSESSION))
                .thenReturn(expectedTemplateId);

            CaseNotification savedNotification = mock(CaseNotification.class);
            when(notificationRepository.save(any())).thenReturn(savedNotification);

            PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);
            when(pcsCaseEntity.getClaims()).thenReturn(List.of(mock(ClaimEntity.class)));

            PartyEntity claimantParty = mock(PartyEntity.class);
            when(claimantParty.getPcsCase()).thenReturn(pcsCaseEntity);
            when(claimantParty.getEmailAddress()).thenReturn(expectedEmailAddress);
            when(partyService.getPartyRole(claimantParty)).thenReturn(PartyRole.CLAIMANT);
            when(partyService.canSendEmailNotification(claimantParty, PartyRole.CLAIMANT)).thenReturn(true);

            // When
            notificationService.sendWarrantOfPossessionEmail(claimantParty);

            // Then
            ArgumentCaptor<CaseNotification> notificationCaptor = ArgumentCaptor.forClass(CaseNotification.class);
            verify(notificationRepository, times(2)).save(notificationCaptor.capture());
            assertThat(notificationCaptor.getAllValues().get(0).getClaimType())
                .isEqualTo(NotificationClaimType.ENFORCEMENT);

            verify(schedulerClient).scheduleIfNotExists(schedulableInstanceCaptor.capture());
            SendEmailTaskData taskData = schedulableInstanceCaptor.getValue().getTaskInstance().getData();
            assertThat(taskData.getEmailAddress()).isEqualTo(expectedEmailAddress);
            assertThat(taskData.getTemplateId()).isEqualTo(expectedTemplateId);
            assertThat(taskData.getPersonalisation()).isEmpty();
        }

        @Test
        @DisplayName("Should send notification for organisation with no counter claim")
        void notificationSentForOrganisationNoCounterclaim() {
            PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().id(PROVIDER_NOTIFICATION_ID).build();
            OrganisationEntity organisationEntity = anOrganisationEntity(pcsCaseEntity);
            DefendantResponseEntity defendantResponseEntity = DefendantResponseEntity.builder().build();

            CaseNotification savedNotification = mock(CaseNotification.class);
            when(notificationRepository.save(any())).thenReturn(savedNotification);

            when(notificationPersonalisationFactory.forOrganisation(organisationEntity, pcsCaseEntity)).thenReturn(
                OrganisationBasePersonalisation.builder()
                    .organisationName("org")
                    .caseNumber("123")
                    .caseName("Org vs Jane Smith")
                    .claimantName("John Doe")
                    .primaryDefendantName("Jane Smith")
                    .build()
            );

            EmailNotificationResponse response = notificationService
                .sendDefendantResponseConfirmationToLegalRepresentativeNoCounterClaim(organisationEntity,
                                                                                     pcsCaseEntity,
                                                                                     defendantResponseEntity);


            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());

            verify(templateConfiguration).getTemplateId(EmailTemplate.RESPONSE_NO_COUNTERCLAIM_LEGAL_REP);
            verify(notificationRepository, times(2)).save(any());
            verify(schedulerClient).scheduleIfNotExists(any());
        }

        @Test
        @DisplayName("Should send notification for organisation with counterclaim payment required")
        void notificationSentForOrganisationCounterclaimPaymentRequired() {
            PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().id(PROVIDER_NOTIFICATION_ID).build();
            OrganisationEntity organisationEntity = anOrganisationEntity(pcsCaseEntity);
            DefendantResponseEntity defendantResponseEntity = DefendantResponseEntity.builder().build();

            CaseNotification savedNotification = mock(CaseNotification.class);
            when(notificationRepository.save(any())).thenReturn(savedNotification);

            OrganisationBasePersonalisation organisationBasePersonalisation = OrganisationBasePersonalisation.builder()
                .organisationName("org")
                .caseNumber("123")
                .caseName("Org vs Jane Smith")
                .claimantName("John Doe")
                .primaryDefendantName("Jane Smith")
                .build();

            when(notificationPersonalisationFactory.counterclaimPaymentRequired(organisationEntity, pcsCaseEntity))
                .thenReturn(
                    CounterclaimPaymentRequiredPersonalisation.builder()
                        .base(organisationBasePersonalisation)
                        .paymentUrl("theUrl").build()
                );

            EmailNotificationResponse response = notificationService
                .sendDefendantResponseConfirmationToLegalRepresentativePaymentRequired(organisationEntity,
                                                                                     pcsCaseEntity,
                                                                                     defendantResponseEntity);

            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());

            verify(templateConfiguration).getTemplateId(EmailTemplate
                                                            .RESPONSE_WITH_COUNTERCLAIM_PAYMENT_REQUIRED_LEGAL_REP);
            verify(notificationRepository, times(2)).save(any());
            verify(schedulerClient).scheduleIfNotExists(any());
        }

        @Test
        @DisplayName("Should send notification for organisation with counterclaim no payment required")
        void notificationSentForOrganisationCounterclaimNoPaymentRequired() {
            PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder().id(PROVIDER_NOTIFICATION_ID).build();
            OrganisationEntity organisationEntity = anOrganisationEntity(pcsCaseEntity);
            DefendantResponseEntity defendantResponseEntity = DefendantResponseEntity.builder().build();

            CaseNotification savedNotification = mock(CaseNotification.class);
            when(notificationRepository.save(any())).thenReturn(savedNotification);

            when(notificationPersonalisationFactory.forOrganisation(organisationEntity, pcsCaseEntity)).thenReturn(
                OrganisationBasePersonalisation.builder()
                    .organisationName("org")
                    .caseNumber("123")
                    .caseName("Org vs Jane Smith")
                    .claimantName("John Doe")
                    .primaryDefendantName("Jane Smith")
                    .build()
            );

            EmailNotificationResponse response = notificationService
                .sendDefendantResponseConfirmationToLegalRepresentativeNoPaymentRequired(organisationEntity,
                                                                                      pcsCaseEntity,
                                                                                      defendantResponseEntity);


            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());

            verify(templateConfiguration).getTemplateId(EmailTemplate
                                                            .RESPONSE_SUBMITTED_COUNTERCLAIM_NOT_SUBMITTED);
            verify(notificationRepository, times(2)).save(any());
            verify(schedulerClient).scheduleIfNotExists(any());
        }

        private OrganisationEntity anOrganisationEntity(PcsCaseEntity pcsCaseEntity) {
            return OrganisationEntity.builder()
                .claimPartyContactDetails(List.of((ClaimPartyContactDetailsEntity.builder()
                    .id(NOTIFICATION_ID)
                    .pcsCase(pcsCaseEntity)
                    .emailAddress("myEmail@hmcts.net")
                    .build())))
                .build();
        }
    }

    @Nested
    @DisplayName("Notice Of Change Tests")
    class NoticeOfChangeTests {

        private static final String CLAIMANT_EMAIL = "claimant@example.com";
        private static final String REPRESENTED_DEFENDANT_EMAIL = "represented@example.com";
        private static final String OUTGOING_REPRESENTATIVE_EMAIL = "outgoing@example.com";
        private static final String OTHER_DEFENDANT_EMAIL = "other@example.com";

        private PcsCaseEntity pcsCase;
        private ClaimEntity claim;
        private PartyEntity claimant;
        private PartyEntity representedDefendant;

        @BeforeEach
        void setUp() {
            pcsCase = mock(PcsCaseEntity.class);
            claim = mock(ClaimEntity.class);
            claimant = party(CLAIMANT_EMAIL);
            representedDefendant = party(REPRESENTED_DEFENDANT_EMAIL);

            when(pcsCase.getClaims()).thenReturn(List.of(claim));
            lenient().when(partyService.getPrimaryClaimantPartyEntity(pcsCase)).thenReturn(claimant);
            lenient().when(notificationPersonalisationFactory.noticeOfChangeCompleted(representedDefendant, pcsCase))
                .thenReturn(mock(NoticeOfChangeCompletedPersonalisation.class));
            lenient().when(notificationPersonalisationFactory.noticeOfChangeNoLongerRepresenting(any(), any()))
                .thenReturn(mock(NoticeOfChangeNoLongerRepresentingPersonalisation.class));
            lenient().when(notificationPersonalisationFactory.forParty(any(), any()))
                .thenReturn(mock(BasePersonalisation.class));
            lenient().when(notificationPersonalisationFactory.noticeOfChangeCompleteLegalRep(any(), any()))
                .thenReturn(mock(NoticeOfChangeCompleteLegalRepPersonalisation.class));
            lenient().when(templateConfiguration.getTemplateId(EmailTemplate.NOTICE_OF_CHANGE_COMPLETED))
                .thenReturn(TEMPLATE_ID);
            lenient().when(templateConfiguration.getTemplateId(
                EmailTemplate.NOTICE_OF_CHANGE_NO_LONGER_REPRESENTING)).thenReturn(TEMPLATE_ID);
            lenient().when(templateConfiguration.getTemplateId(
                EmailTemplate.NOTICE_OF_CHANGE_OTHER_PARTY_REPRESENTED)).thenReturn(TEMPLATE_ID);
            lenient().when(notificationRepository.save(any())).thenReturn(mock(CaseNotification.class));
        }

        @Test
        @DisplayName("Should email the represented defendant when a notice of change completes")
        void shouldEmailRepresentedDefendant() {
            allowEmailTo(representedDefendant, PartyRole.DEFENDANT);

            notificationService.sendNoticeOfChangeCompletedEmailNotification(representedDefendant);

            verify(schedulerClient).scheduleIfNotExists(schedulableInstanceCaptor.capture());

            SendEmailTaskData taskData = schedulableInstanceCaptor.getValue().getTaskInstance().getData();
            assertThat(taskData.getEmailAddress()).isEqualTo(REPRESENTED_DEFENDANT_EMAIL);
            assertThat(taskData.getTemplateId()).isEqualTo(TEMPLATE_ID);
        }

        @Test
        @DisplayName("Should record the notice of change notification against the case")
        void shouldRecordNotificationAgainstTheCase() {
            allowEmailTo(representedDefendant, PartyRole.DEFENDANT);

            notificationService.sendNoticeOfChangeCompletedEmailNotification(representedDefendant);

            ArgumentCaptor<CaseNotification> notificationCaptor =
                ArgumentCaptor.forClass(CaseNotification.class);
            verify(notificationRepository, atLeastOnce()).save(notificationCaptor.capture());

            CaseNotification created = notificationCaptor.getAllValues().getFirst();
            assertThat(created.getClaimType()).isEqualTo(NotificationClaimType.NOTICE_OF_CHANGE);
            assertThat(created.getRecipient()).isEqualTo(REPRESENTED_DEFENDANT_EMAIL);
            assertThat(created.getPartyId()).isEqualTo(representedDefendant);
            assertThat(created.getPcsCase()).isEqualTo(pcsCase);
        }

        @Test
        @DisplayName("Should not email a defendant who has opted out of email contact")
        void shouldNotEmailDefendantWhoOptedOutOfEmailContact() {
            when(partyService.getPartyRole(representedDefendant)).thenReturn(PartyRole.DEFENDANT);
            when(partyService.canSendEmailNotification(representedDefendant, PartyRole.DEFENDANT))
                .thenReturn(false);

            notificationService.sendNoticeOfChangeCompletedEmailNotification(representedDefendant);

            verify(schedulerClient, never()).scheduleIfNotExists(any());
            verify(notificationRepository, never()).save(any());
        }

        @Test
        @DisplayName("Should email the outgoing legal representative and record it against the represented defendant")
        void shouldEmailOutgoingLegalRepresentative() {
            notificationService.sendNoticeOfChangeNoLongerRepresentingEmailNotification(
                legalRepresentative(OUTGOING_REPRESENTATIVE_EMAIL), representedDefendant);

            verify(schedulerClient).scheduleIfNotExists(schedulableInstanceCaptor.capture());

            SendEmailTaskData taskData = schedulableInstanceCaptor.getValue().getTaskInstance().getData();
            assertThat(taskData.getEmailAddress()).isEqualTo(OUTGOING_REPRESENTATIVE_EMAIL);
            assertThat(taskData.getTemplateId()).isEqualTo(TEMPLATE_ID);

            ArgumentCaptor<CaseNotification> notificationCaptor =
                ArgumentCaptor.forClass(CaseNotification.class);
            verify(notificationRepository, atLeastOnce()).save(notificationCaptor.capture());

            CaseNotification created = notificationCaptor.getAllValues().getFirst();
            assertThat(created.getClaimType()).isEqualTo(NotificationClaimType.NOTICE_OF_CHANGE);
            assertThat(created.getRecipient()).isEqualTo(OUTGOING_REPRESENTATIVE_EMAIL);
            assertThat(created.getPartyId()).isEqualTo(representedDefendant);
            assertThat(created.getPcsCase()).isEqualTo(pcsCase);
        }

        @Test
        @DisplayName("Should email the outgoing legal representative on notice of change completed")
        void shouldEmailOutgoingLegalRepresentativeOnNoticeOfChangeCompleted() {
            notificationService.sendNoticeOfChangeCompleteLegalRepEmailNotification(
                    legalRepresentative(OUTGOING_REPRESENTATIVE_EMAIL), representedDefendant, "legalrepwm");

            verify(notificationPersonalisationFactory).noticeOfChangeCompleteLegalRep(any(), any());
        }

        @Test
        @DisplayName("Should not email an outgoing legal representative with no recorded email address")
        void shouldNotEmailOutgoingLegalRepresentativeWithoutAnEmailAddress() {
            notificationService.sendNoticeOfChangeNoLongerRepresentingEmailNotification(
                legalRepresentative(null), representedDefendant);

            verify(schedulerClient, never()).scheduleIfNotExists(any());
            verify(notificationRepository, never()).save(any());
        }

        @Test
        @DisplayName("Should email the claimant and other defendants but not the represented defendant")
        void shouldEmailOtherPartiesExcludingRepresentedDefendant() {
            PartyEntity otherDefendant = party(OTHER_DEFENDANT_EMAIL);
            when(claim.getClaimParties()).thenReturn(List.of(
                claimParty(claimant, PartyRole.CLAIMANT),
                claimParty(representedDefendant, PartyRole.DEFENDANT),
                claimParty(otherDefendant, PartyRole.DEFENDANT)
            ));
            allowEmailTo(claimant, PartyRole.CLAIMANT);
            allowEmailTo(otherDefendant, PartyRole.DEFENDANT);

            notificationService.sendNoticeOfChangeNonRepresentedPartiesEmailNotification(representedDefendant);

            verify(schedulerClient, times(2)).scheduleIfNotExists(schedulableInstanceCaptor.capture());
            assertThat(schedulableInstanceCaptor.getAllValues())
                .extracting(instance -> instance.getTaskInstance().getData().getEmailAddress())
                .containsExactlyInAnyOrder(CLAIMANT_EMAIL, OTHER_DEFENDANT_EMAIL);
        }

        @Test
        @DisplayName("Should email only the claimant when the represented defendant is the sole defendant")
        void shouldEmailOnlyClaimantWhenThereAreNoOtherDefendants() {
            when(claim.getClaimParties()).thenReturn(List.of(
                claimParty(claimant, PartyRole.CLAIMANT),
                claimParty(representedDefendant, PartyRole.DEFENDANT)
            ));
            allowEmailTo(claimant, PartyRole.CLAIMANT);

            notificationService.sendNoticeOfChangeNonRepresentedPartiesEmailNotification(representedDefendant);

            verify(schedulerClient).scheduleIfNotExists(schedulableInstanceCaptor.capture());

            SendEmailTaskData taskData = schedulableInstanceCaptor.getValue().getTaskInstance().getData();
            assertThat(taskData.getEmailAddress()).isEqualTo(CLAIMANT_EMAIL);
            assertThat(taskData.getTemplateId()).isEqualTo(TEMPLATE_ID);
        }

        private PartyEntity party(String emailAddress) {
            return PartyEntity.builder()
                .id(UUID.randomUUID())
                .emailAddress(emailAddress)
                .pcsCase(pcsCase)
                .build();
        }

        private OrganisationEntity legalRepresentative(String email) {
            OrganisationEntity legalRepresentativeOrganisation =
                OrganisationEntity.builder()
                    .organisationName("Test Solicitors LLP")
                    .build();

            legalRepresentativeOrganisation.addClaimPartyContactDetails(
                ClaimPartyContactDetailsEntity.builder()
                    .pcsCase(pcsCase)
                    .emailAddress(email)
                    .build());

            return legalRepresentativeOrganisation;
        }

        private ClaimPartyEntity claimParty(PartyEntity party, PartyRole role) {
            return ClaimPartyEntity.builder()
                .party(party)
                .role(role)
                .build();
        }

        private void allowEmailTo(PartyEntity party, PartyRole role) {
            when(partyService.getPartyRole(party)).thenReturn(role);
            when(partyService.canSendEmailNotification(party, role)).thenReturn(true);
        }
    }

    @Nested
    @DisplayName("Claimant Draft Saved For Later Tests")
    class ClaimantDraftSavedForLaterTests {
        @BeforeEach
        void setUp() {
            lenient().when(partyService.canSendEmailNotification(any(), eq(PartyRole.CLAIMANT)))
                .thenReturn(true);
            lenient().when(notificationPersonalisationFactory.forClaimant(anyLong(), any()))
                .thenReturn(ClaimantBasePersonalisation.builder()
                    .toLineClaimantName("Jane Smith")
                    .caseNumber("1234567890")
                    .caseName("Jane Smith vs John Doe")
                    .claimantName("JANE SMITH")
                    .primaryDefendantName("JOHN DOE")
                    .nextStepUrl("frontEndUrl/cases/case-details/PCS/PCS/1234567890#Next%20steps")
                    .build());
        }

        @Test
        @DisplayName("Should use claimant email when contact email flag is YES")
        void shouldUseClaimantEmailWhenFlagIsYes() {
            when(templateConfiguration.getTemplateId(
                EmailTemplate.MAKE_A_CLAIM_CLAIM_SAVED_FOR_LATER))
                .thenReturn(TEMPLATE_ID);

            CaseNotification savedNotification = createCaseNotification();
            PCSCase pcsCase = createPcsCase(
                VerticalYesNo.YES,
                "claimant@example.com",
                "override@example.com",
                VerticalYesNo.YES,
                "Jane Smith",
                "Override Name"
            );

            when(notificationRepository.save(any())).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            notificationService.sendClaimantDraftSavedForLaterEmailNotification(CASE_REFERENCE, pcsCase);

            ArgumentCaptor<CaseNotification> captor =
                ArgumentCaptor.forClass(CaseNotification.class);

            verify(notificationRepository, times(2)).save(captor.capture());

            assertThat(captor.getAllValues().getFirst().getRecipient())
                .isEqualTo("claimant@example.com");
        }

        @Test
        @DisplayName("Should use overridden claimant email when contact email flag is NO")
        void shouldUseOverriddenClaimantEmailWhenFlagIsNo() {
            when(templateConfiguration.getTemplateId(
                EmailTemplate.MAKE_A_CLAIM_CLAIM_SAVED_FOR_LATER))
                .thenReturn(TEMPLATE_ID);

            CaseNotification savedNotification = createCaseNotification();
            PCSCase pcsCase = createPcsCase(
                VerticalYesNo.NO,
                "claimant@example.com",
                "override@example.com",
                VerticalYesNo.YES,
                "Jane Smith",
                "Override Name"
            );

            when(notificationRepository.save(any())).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            notificationService.sendClaimantDraftSavedForLaterEmailNotification(CASE_REFERENCE, pcsCase);

            ArgumentCaptor<CaseNotification> captor =
                ArgumentCaptor.forClass(CaseNotification.class);

            verify(notificationRepository, times(2)).save(captor.capture());

            assertThat(captor.getAllValues().getFirst().getRecipient())
                .isEqualTo("override@example.com");
        }

        @Test
        @DisplayName("Should default to claimant email when contact email flag is null")
        void shouldDefaultToClaimantEmailWhenFlagIsNull() {
            when(templateConfiguration.getTemplateId(
                EmailTemplate.MAKE_A_CLAIM_CLAIM_SAVED_FOR_LATER))
                .thenReturn(TEMPLATE_ID);

            CaseNotification savedNotification = createCaseNotification();
            PCSCase pcsCase = createPcsCase(
                null,
                "claimant@example.com",
                "override@example.com",
                VerticalYesNo.YES,
                "Jane Smith",
                "Override Name"
            );

            when(notificationRepository.save(any())).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            notificationService.sendClaimantDraftSavedForLaterEmailNotification(CASE_REFERENCE, pcsCase);

            ArgumentCaptor<CaseNotification> captor =
                ArgumentCaptor.forClass(CaseNotification.class);

            verify(notificationRepository, times(2)).save(captor.capture());

            assertThat(captor.getAllValues().getFirst().getRecipient())
                .isEqualTo("claimant@example.com");
        }

        @Test
        @DisplayName("Should send claimant saved for later email")
        void shouldSendClaimantSavedForLaterEmail() {
            PCSCase pcsCase = createPcsCase(
                VerticalYesNo.YES,
                "claimant@example.com",
                "override@example.com",
                VerticalYesNo.YES,
                "Jane Smith",
                "Override Name"
            );

            when(templateConfiguration.getTemplateId(
                EmailTemplate.MAKE_A_CLAIM_CLAIM_SAVED_FOR_LATER))
                .thenReturn(TEMPLATE_ID);

            CaseNotification savedNotification = createCaseNotification();

            when(notificationRepository.save(any())).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            EmailNotificationResponse response =
                notificationService.sendClaimantDraftSavedForLaterEmailNotification(CASE_REFERENCE, pcsCase);

            assertThat(response).isNotNull();
            assertThat(response.getStatus())
                .isEqualTo(NotificationStatus.SCHEDULED.toString());

            verify(templateConfiguration)
                .getTemplateId(EmailTemplate.MAKE_A_CLAIM_CLAIM_SAVED_FOR_LATER);

            verify(notificationRepository, times(2)).save(any());
            verify(schedulerClient).scheduleIfNotExists(any());
        }

        @Test
        @DisplayName("Should skip claimant email when claimant email is null")
        void shouldSkipClaimantEmailWhenEmailIsNull() {
            PCSCase pcsCase = createPcsCase(
                VerticalYesNo.YES,
                null,
                null,
                VerticalYesNo.YES,
                "Jane Smith",
                "Override Name"
            );

            EmailNotificationResponse response =
                notificationService.sendClaimantDraftSavedForLaterEmailNotification(CASE_REFERENCE, pcsCase);

            assertThat(response).isNull();

            verifyNoInteractions(notificationRepository, schedulerClient);
        }

        @Test
        @DisplayName("Should not throw exception when draft saved email fails")
        void shouldNotThrowExceptionWhenDraftSavedEmailFails() {
            PCSCase pcsCase = createPcsCase(
                VerticalYesNo.YES,
                TEST_EMAIL,
                null,
                VerticalYesNo.YES,
                "Jane Smith",
                "Override Name"
            );

            when(templateConfiguration.getTemplateId(any())).thenThrow(new RuntimeException("Config error"));

            EmailNotificationResponse response =
                notificationService.sendClaimantDraftSavedForLaterEmailNotification(CASE_REFERENCE, pcsCase);

            assertThat(response).isNull();
        }
    }

    @Nested
    @DisplayName("Citizen Claim Saved For Later Tests")
    class CitizenClaimSavedForLaterTests {

        private static final UserInfo ACCOUNT = UserInfo.builder()
            .sub("account@example.com").givenName("Lee").familyName("Landlord").build();

        private final CitizenClaimSavedForLaterPersonalisation personalisation =
            CitizenClaimSavedForLaterPersonalisation.builder()
                .toLineClaimantName("Lee Landlord")
                .caseNumber("1234-5678-90")
                .caseName("Lee Landlord vs Persons unknown")
                .build();

        @BeforeEach
        void setUp() {
            lenient().when(templateConfiguration.isConfigured(EmailTemplate.CITIZEN_CLAIM_SAVED_FOR_LATER))
                .thenReturn(true);
            lenient().when(templateConfiguration.getTemplateId(EmailTemplate.CITIZEN_CLAIM_SAVED_FOR_LATER))
                .thenReturn(TEMPLATE_ID);
            lenient().when(notificationPersonalisationFactory.forCitizenClaimSavedForLater(anyLong(), any(), any()))
                .thenReturn(personalisation);
            lenient().when(notificationRepository.save(any())).thenReturn(createCaseNotification());
            lenient().when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);
        }

        @Test
        @DisplayName("Should send to the account email before the claimant has answered the email question")
        void shouldSendToTheAccountEmailBeforeTheEmailQuestion() {
            CitizenPossessionClaim claim = CitizenPossessionClaim.builder().build();

            EmailNotificationResponse response =
                notificationService.sendCitizenClaimSavedForLaterEmailNotification(createCase(), claim, ACCOUNT);

            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());
            assertThat(scheduledEmail().getEmailAddress()).isEqualTo("account@example.com");
            assertThat(scheduledEmail().getTemplateId()).isEqualTo(TEMPLATE_ID);
            assertThat(scheduledEmail().getPersonalisation()).isEqualTo(personalisation.toMap());
            verify(notificationPersonalisationFactory).forCitizenClaimSavedForLater(CASE_REFERENCE, claim, ACCOUNT);
        }

        @Test
        @DisplayName("Should send to the account email when the claimant chose it")
        void shouldSendToTheAccountEmailWhenChosen() {
            notificationService.sendCitizenClaimSavedForLaterEmailNotification(
                createCase(), claimWithEmail(VerticalYesNo.YES, "copied@example.com"), ACCOUNT);

            assertThat(scheduledEmail().getEmailAddress()).isEqualTo("account@example.com");
        }

        @Test
        @DisplayName("Should send to the email address the claimant gave instead of the account's")
        void shouldSendToTheEmailAddressTheClaimantGave() {
            notificationService.sendCitizenClaimSavedForLaterEmailNotification(
                createCase(), claimWithEmail(VerticalYesNo.NO, "lettings@example.com"), ACCOUNT);

            assertThat(scheduledEmail().getEmailAddress()).isEqualTo("lettings@example.com");
        }

        @Test
        @DisplayName("Should send to the account email when the claimant said no but gave no address")
        void shouldSendToTheAccountEmailWhenNoAddressGiven() {
            notificationService.sendCitizenClaimSavedForLaterEmailNotification(
                createCase(), claimWithEmail(VerticalYesNo.NO, " "), ACCOUNT);

            assertThat(scheduledEmail().getEmailAddress()).isEqualTo("account@example.com");
        }

        @Test
        @DisplayName("Should skip when there is no email address")
        void shouldSkipWithoutAnEmailAddress() {
            EmailNotificationResponse response = notificationService.sendCitizenClaimSavedForLaterEmailNotification(
                createCase(), CitizenPossessionClaim.builder().build(), UserInfo.builder().build());

            assertThat(response).isNull();
            verifyNoInteractions(notificationRepository, schedulerClient);
        }

        @Test
        @DisplayName("Should skip while the template has no id for the current release")
        void shouldSkipWhenTheTemplateIsNotConfigured() {
            when(templateConfiguration.isConfigured(EmailTemplate.CITIZEN_CLAIM_SAVED_FOR_LATER)).thenReturn(false);

            EmailNotificationResponse response = notificationService.sendCitizenClaimSavedForLaterEmailNotification(
                createCase(), CitizenPossessionClaim.builder().build(), ACCOUNT);

            assertThat(response).isNull();
            verifyNoInteractions(notificationRepository, schedulerClient);
        }

        @Test
        @DisplayName("Should not throw when the email cannot be scheduled")
        void shouldNotThrowWhenTheEmailFails() {
            when(notificationRepository.save(any())).thenThrow(new IllegalStateException("db down"));

            assertThatCode(() -> assertThat(notificationService.sendCitizenClaimSavedForLaterEmailNotification(
                createCase(), CitizenPossessionClaim.builder().build(), ACCOUNT)).isNull())
                .doesNotThrowAnyException();
        }

        private CitizenPossessionClaim claimWithEmail(VerticalYesNo contactByEmail, String emailAddress) {
            return CitizenPossessionClaim.builder()
                .claimant(ClientClaimantDetails.builder()
                              .contactByEmail(contactByEmail)
                              .emailAddress(emailAddress)
                              .build())
                .build();
        }

        private SendEmailTaskData scheduledEmail() {
            verify(schedulerClient).scheduleIfNotExists(schedulableInstanceCaptor.capture());
            return schedulableInstanceCaptor.getValue().getTaskInstance().getData();
        }
    }

    @Nested
    @DisplayName("Citizen Claim Saved For Later Personalisation Tests")
    class CitizenClaimSavedForLaterPersonalisationTests {
        private final NotificationPersonalisationFactory factory =
            new NotificationPersonalisationFactory(
                partyService, new AddressFormatter(), addressMapper,
                new CaseNameFormatter(), mock(FeatureToggleService.class));

        private final UserInfo account = UserInfo.builder()
            .sub("account@example.com").givenName("Lee").familyName("Landlord").name("Lee L").build();

        @Test
        @DisplayName("Should address an individual claimant by name, with the hyphenated case number")
        void shouldAddressAnIndividualClaimantByName() {
            CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
                .claimant(ClientClaimantDetails.builder()
                              .clientClaimantType(ClientClaimantType.INDIVIDUAL)
                              .firstName("Billy").lastName("Wright").build())
                .build();

            Map<String, Object> result =
                factory.forCitizenClaimSavedForLater(1234567890123456L, claim, account).toMap();

            assertThat(result).containsOnly(
                Map.entry("toLineClaimantName", "Billy Wright"),
                Map.entry("caseNumber", "1234-5678-9012-3456"),
                Map.entry("caseName", "Billy Wright vs Persons unknown"));
        }

        @Test
        @DisplayName("Should address a company claimant by its name and name the case after its defendants")
        void shouldAddressACompanyClaimantAndNameTheDefendants() {
            CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
                .claimant(ClientClaimantDetails.builder()
                              .clientClaimantType(ClientClaimantType.ORGANISATION)
                              .organisationName("Landlord Lettings Ltd").build())
                .defendants(List.of(
                    defendant(VerticalYesNo.YES, "John", "Smith"),
                    defendant(VerticalYesNo.NO, null, null)))
                .build();

            Map<String, Object> result =
                factory.forCitizenClaimSavedForLater(CASE_REFERENCE, claim, account).toMap();

            assertThat(result)
                .containsEntry("toLineClaimantName", "Landlord Lettings Ltd")
                .containsEntry("caseName", "Landlord Lettings Ltd vs John Smith and Persons unknown");
        }

        @Test
        @DisplayName("Should address the claimant by their account's name until they give one")
        void shouldUseTheAccountNameUntilTheClaimantGivesOne() {
            CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
                .claimant(ClientClaimantDetails.builder()
                              .clientClaimantType(ClientClaimantType.INDIVIDUAL).build())
                .build();

            Map<String, Object> result =
                factory.forCitizenClaimSavedForLater(CASE_REFERENCE, claim, account).toMap();

            assertThat(result)
                .containsEntry("toLineClaimantName", "Lee Landlord")
                .containsEntry("caseName", "Lee Landlord vs Persons unknown");
        }

        @Test
        @DisplayName("Should fall back to the account's full name when it has no given or family name")
        void shouldFallBackToTheAccountsFullName() {
            Map<String, Object> result = factory.forCitizenClaimSavedForLater(
                CASE_REFERENCE, CitizenPossessionClaim.builder().build(),
                UserInfo.builder().name("Lee L").build()).toMap();

            assertThat(result).containsEntry("toLineClaimantName", "Lee L");
        }

        private ListValue<DefendantDetails> defendant(VerticalYesNo nameKnown, String firstName,
                                                           String lastName) {
            return ListValue.<DefendantDetails>builder().value(
                DefendantDetails.builder()
                    .nameKnown(nameKnown).firstName(firstName).lastName(lastName).build()).build();
        }
    }

    @Nested
    @DisplayName("TemplatePersonalisation Method Tests")
    class TemplatePersonalisationMethodTests {
        private final NotificationPersonalisationFactory factory =
            new NotificationPersonalisationFactory(
                partyService, new AddressFormatter(), addressMapper,
                new CaseNameFormatter(), mock(FeatureToggleService.class));

        @Test
        @DisplayName("Should use overridden claimant name when name flag is NO")
        void shouldUseOverriddenClaimantNameWhenFlagIsNo() {
            PCSCase pcsCase = createPcsCase(
                VerticalYesNo.YES,
                "claimant@example.com",
                "override@example.com",
                VerticalYesNo.NO,
                "Jane Smith",
                "Override Name"
            );

            Map<String, Object> result =
                factory.forClaimant(CASE_REFERENCE, pcsCase).toMap();

            assertThat(result)
                .containsEntry("toLineClaimantName", "Override Name")
                .containsEntry("claimantName", "OVERRIDE NAME");
        }

        @Test
        @DisplayName("Should default to claimant name when name flag is null")
        void shouldDefaultToClaimantNameWhenFlagIsNull() {
            PCSCase pcsCase = createPcsCase(
                VerticalYesNo.YES,
                "claimant@example.com",
                "override@example.com",
                null,
                "Jane Smith",
                "Override Name"
            );

            Map<String, Object> result =
                factory.forClaimant(CASE_REFERENCE, pcsCase).toMap();

            assertThat(result)
                .containsEntry("toLineClaimantName", "Jane Smith")
                .containsEntry("claimantName", "JANE SMITH");
        }

        @Test
        @DisplayName("Should persist claim type into notification")
        void shouldPersistClaimTypeIntoNotification() {
            EmailNotificationRequest request = EmailNotificationRequest.builder()
                .emailAddress(TEST_EMAIL)
                .templateId(TEMPLATE_ID)
                .claimType(NotificationClaimType.COUNTER_CLAIM)
                .build();

            CaseNotification savedNotification = createCaseNotification();

            when(notificationRepository.save(any())).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            notificationService.scheduleEmailNotification(
                request,
                createCase(),
                new ClaimEntity(),
                createParty()
            );

            ArgumentCaptor<CaseNotification> captor =
                ArgumentCaptor.forClass(CaseNotification.class);

            verify(notificationRepository, times(2)).save(captor.capture());

            assertThat(captor.getAllValues().getFirst().getClaimType())
                .isEqualTo(NotificationClaimType.COUNTER_CLAIM);
        }

        @Test
        @DisplayName("Should persist pcsCase claim and party into notification")
        void shouldPersistPcsCaseClaimAndPartyIntoNotification() {
            EmailNotificationRequest request = createValidEmailRequest();

            PcsCaseEntity pcsCase = createCase();
            ClaimEntity claim = new ClaimEntity();
            PartyEntity party = createParty();

            CaseNotification savedNotification = createCaseNotification();

            when(notificationRepository.save(any())).thenReturn(savedNotification);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            notificationService.scheduleEmailNotification(
                request,
                pcsCase,
                claim,
                party
            );

            ArgumentCaptor<CaseNotification> captor =
                ArgumentCaptor.forClass(CaseNotification.class);

            verify(notificationRepository, times(2)).save(captor.capture());

            CaseNotification saved = captor.getAllValues().getFirst();

            assertThat(saved.getPcsCase()).isEqualTo(pcsCase);
            assertThat(saved.getClaim()).isEqualTo(claim);
            assertThat(saved.getPartyId()).isEqualTo(party);
            assertThat(saved.getEnfApplication()).isNull();
        }

        @Test
        @DisplayName("Should persist the enforcement application and template into notification")
        void shouldPersistEnforcementApplicationAndTemplateIntoNotification() {
            EmailNotificationRequest request = createValidEmailRequest();
            request.setTemplateKey("cy/enforcement/draft-reminder/warrant");
            EnforcementApplicationEntity enfApplication = new EnforcementApplicationEntity();

            when(notificationRepository.save(any())).thenReturn(createCaseNotification());
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);

            notificationService.scheduleEmailNotification(
                request,
                createCase(),
                null,
                null,
                enfApplication
            );

            ArgumentCaptor<CaseNotification> captor = ArgumentCaptor.forClass(CaseNotification.class);
            verify(notificationRepository, times(2)).save(captor.capture());

            CaseNotification saved = captor.getAllValues().getFirst();
            assertThat(saved.getEnfApplication()).isSameAs(enfApplication);
            assertThat(saved.getTemplate()).isEqualTo("cy/enforcement/draft-reminder/warrant");
        }
    }

    @Nested
    @DisplayName("Send email recording its template and enforcement application")
    class SendEmailWithTemplateKeyTests {

        @Test
        void shouldRecordTheGivenTemplateKeyAndEnforcementApplication() {
            PcsCaseEntity pcsCase = createCase();
            EnforcementApplicationEntity enfApplication = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCase)
                .build();
            when(templateConfiguration.getTemplateId(EmailTemplate.GENERIC_PRE_RENDERED_CONTENT))
                .thenReturn(TEMPLATE_ID);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);
            when(notificationRepository.save(any())).thenReturn(createCaseNotification());

            EmailNotificationResponse response = notificationService.sendEmail(
                new NotificationRecipient("saver@example.com", null, pcsCase, null, null),
                EmailTemplate.GENERIC_PRE_RENDERED_CONTENT,
                NotificationClaimType.ENFORCEMENT,
                () -> Map.of("subject", "Subject", "emailContent", "Content"),
                "en/enforcement/draft-reminder/writ",
                enfApplication
            );

            assertThat(response).isNotNull();
            ArgumentCaptor<CaseNotification> captor = ArgumentCaptor.forClass(CaseNotification.class);
            verify(notificationRepository, times(2)).save(captor.capture());
            CaseNotification saved = captor.getAllValues().getFirst();
            assertThat(saved.getRecipient()).isEqualTo("saver@example.com");
            assertThat(saved.getEnfApplication()).isSameAs(enfApplication);
            assertThat(saved.getPcsCase()).isSameAs(pcsCase);
            assertThat(saved.getTemplate()).isEqualTo("en/enforcement/draft-reminder/writ");
            assertThat(saved.getClaimType()).isEqualTo(NotificationClaimType.ENFORCEMENT);
        }

        @Test
        void shouldSkipWhenThereIsNoRecipientEmail() {
            EmailNotificationResponse response = notificationService.sendEmail(
                new NotificationRecipient(null, null, createCase(), null, null),
                EmailTemplate.GENERIC_PRE_RENDERED_CONTENT,
                NotificationClaimType.ENFORCEMENT,
                mock(TemplatePersonalisation.class),
                "en/enforcement/draft-reminder/writ",
                EnforcementApplicationEntity.builder().build()
            );

            assertThat(response).isNull();
            verify(notificationRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("Send Email Tests")
    class SendEmailTests {

        @Test
        @DisplayName("Should skip email when both party and email are null")
        void shouldSkipEmailWhenBothPartyAndEmailAreNull() {
            NotificationRecipient recipient = new NotificationRecipient(
                null,
                null,
                mock(PcsCaseEntity.class),
                null,
                PartyRole.CLAIMANT
            );

            EmailNotificationResponse response = notificationService.sendEmail(
                recipient,
                EmailTemplate.MAKE_A_CLAIM_CLAIM_SAVED_FOR_LATER,
                NotificationClaimType.POSSESSION_CLAIM,
                mock(TemplatePersonalisation.class)
            );

            assertThat(response).isNull();
        }

        @Test
        @DisplayName("Should send email when party is null but email is present")
        void shouldSendEmailWhenPartyIsNullButEmailIsPresent() {
            NotificationRecipient recipient = new NotificationRecipient(
                TEST_EMAIL,
                null,
                createCase(),
                null,
                PartyRole.CLAIMANT
            );

            when(templateConfiguration.getTemplateId(any())).thenReturn(TEMPLATE_ID);
            when(schedulerClient.scheduleIfNotExists(any())).thenReturn(true);
            when(notificationRepository.save(any())).thenReturn(new CaseNotification());

            EmailNotificationResponse response = notificationService.sendEmail(
                recipient,
                EmailTemplate.MAKE_A_CLAIM_CLAIM_SAVED_FOR_LATER,
                NotificationClaimType.POSSESSION_CLAIM,
                mock(TemplatePersonalisation.class)
            );

            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(NotificationStatus.SCHEDULED.toString());
        }

        @Test
        @DisplayName("Should skip email when party exists but cannot send email")
        void shouldSkipEmailWhenPartyCannotSendEmail() {
            PartyEntity party = createParty();
            NotificationRecipient recipient = new NotificationRecipient(
                TEST_EMAIL,
                party,
                createCase(),
                null,
                PartyRole.CLAIMANT
            );

            when(partyService.canSendEmailNotification(eq(party), eq(PartyRole.CLAIMANT))).thenReturn(false);

            EmailNotificationResponse response = notificationService.sendEmail(
                recipient,
                EmailTemplate.MAKE_A_CLAIM_CLAIM_SAVED_FOR_LATER,
                NotificationClaimType.POSSESSION_CLAIM,
                mock(TemplatePersonalisation.class)
            );

            assertThat(response).isNull();
        }
    }

    @Nested
    @DisplayName("Release 1.4 personalisation")
    class Release14PersonalisationTests {

        @Test
        @DisplayName("Should include new fields when flag is enabled")
        void shouldIncludeNewFieldsWhenFlagIsEnabled() {
            EmailTemplate template = EmailTemplate.RESPONSE_NO_COUNTERCLAIM;
            when(templateConfiguration.usesRelease14(template)).thenReturn(true);
            when(templateConfiguration.getTemplateId(template)).thenReturn(TEMPLATE_ID);
            TemplatePersonalisation personalisation = () -> Map.of(
                "caseNumber", "1234567890", "caseName", "Jane vs John", "nextStepUrl", "https://example.test/claims",
                "paymentUrl", "https://example.test/payment"
            );

            EmailNotificationRequest request = notificationService.buildRequest(
                template, TEST_EMAIL, NotificationClaimType.POSSESSION_CLAIM, personalisation);

            assertThat(request.getPersonalisation()).containsKeys("caseName", "nextStepUrl", "paymentUrl");
        }

        @Test
        @DisplayName("Should only include legacy fields when flag is disabled")
        void shouldOnlyIncludeLegacyFieldsWhenFlagIsDisabled() {
            EmailTemplate template = EmailTemplate.RESPONSE_NO_COUNTERCLAIM;
            when(templateConfiguration.usesRelease14(template)).thenReturn(false);
            when(templateConfiguration.getTemplateId(template)).thenReturn(TEMPLATE_ID);
            TemplatePersonalisation personalisation = () -> Map.of(
                "caseNumber", "1234567890", "caseName", "Jane vs John", "nextStepUrl", "https://example.test/claims",
                "paymentUrl", "https://example.test/payment"
            );

            EmailNotificationRequest request = notificationService.buildRequest(
                template, TEST_EMAIL, NotificationClaimType.POSSESSION_CLAIM, personalisation);

            assertThat(request.getPersonalisation())
                .containsEntry("caseNumber", "1234567890")
                .containsEntry("paymentUrl", "https://example.test/payment")
                .doesNotContainKeys("caseName", "nextStepUrl");
        }
    }

    private EmailNotificationRequest createValidEmailRequest() {
        Map<String, Object> personalisation = new HashMap<>();
        personalisation.put("name", "Test User");
        personalisation.put("reference", "TEST-REF-123");

        return EmailNotificationRequest.builder()
            .emailAddress(TEST_EMAIL)
            .templateId(TEMPLATE_ID)
            .personalisation(personalisation)
            .reference("external-ref-456")
            .emailReplyToId("reply-to-789")
            .build();
    }

    private CaseNotification createCaseNotification() {
        CaseNotification notification = new CaseNotification();
        notification.setId(NOTIFICATION_ID);
        notification.setPcsCase(createCase());
        notification.setRecipient(TEST_EMAIL);
        notification.setType(NotificationType.EMAIL);
        notification.setStatus(NotificationStatus.PENDING_SCHEDULE);
        return notification;
    }

    private PartyEntity createParty(String firstName, String lastName, String email) {
        PartyEntity party = new PartyEntity();
        party.setFirstName(firstName);
        party.setLastName(lastName);
        party.setEmailAddress(email);
        return party;
    }

    private PartyEntity createParty() {
        return createParty("John", "Doe", "test@example.com");
    }

    private PcsCaseEntity createCase() {
        PcsCaseEntity pcsCase = new PcsCaseEntity();
        pcsCase.setCaseReference(1234567890L);
        return pcsCase;
    }

    private PCSCase createPcsCase(
        VerticalYesNo emailFlag,
        String claimantEmail,
        String overriddenEmail,
        VerticalYesNo nameFlag,
        String claimantName,
        String overriddenName
    ) {
        ClaimantContactPreferences contactPreferences = new ClaimantContactPreferences();
        contactPreferences.setIsCorrectClaimantContactEmail(emailFlag);
        contactPreferences.setClaimantContactEmail(claimantEmail);
        contactPreferences.setOverriddenClaimantContactEmail(overriddenEmail);

        ClaimantInformation claimantInformation = new ClaimantInformation();
        claimantInformation.setIsClaimantNameCorrect(nameFlag);
        claimantInformation.setClaimantName(claimantName);
        claimantInformation.setOverriddenClaimantName(overriddenName);

        DefendantDetails defendant = new DefendantDetails();
        defendant.setFirstName("John");
        defendant.setLastName("Doe");

        return PCSCase.builder()
            .claimantContactPreferences(contactPreferences)
            .claimantInformation(claimantInformation)
            .defendant1(defendant)
            .build();
    }

    @Nested
    @DisplayName("Hearing Notice Tests")
    class HearingNoticeTests {

        private static final String HEARING_TEMPLATE_ID = "hearing-template";
        private static final String PARTY_EMAIL = "party@example.com";
        private static final String LEGAL_REP_EMAIL = "legalrep@example.com";

        private PcsCaseEntity pcsCase;
        private PartyEntity party;

        @BeforeEach
        void setUp() {
            pcsCase = PcsCaseEntity.builder().id(UUID.randomUUID()).claims(List.of(ClaimEntity.builder().build()))
                .build();
            party = PartyEntity.builder().id(UUID.randomUUID()).emailAddress(PARTY_EMAIL).build();
            lenient().when(notificationPersonalisationFactory.hearingNotice(any(), any(), any()))
                .thenReturn(HearingNoticePersonalisation.builder()
                    .base(BasePersonalisation.builder().firstName("A").lastName("B").caseNumber("1").caseName("")
                        .claimantName("C").primaryDefendantName("D").build())
                    .loginUrl("https://pcs.example").build());
            lenient().when(templateConfiguration.getTemplateId(EmailTemplate.NOTICE_OF_HEARING))
                .thenReturn(HEARING_TEMPLATE_ID);
            CaseNotification savedNotification = createCaseNotification();
            lenient().when(notificationRepository.save(any())).thenReturn(savedNotification);
        }

        @Test
        @DisplayName("Should email an unrepresented defendant who wants email")
        void shouldEmailUnrepresentedDefendant() {
            when(partyService.canSendEmailNotification(party, PartyRole.DEFENDANT)).thenReturn(true);

            notificationService.sendHearingNoticeEmail(pcsCase, party, PartyRole.DEFENDANT, false);

            assertScheduledEmailTo(PARTY_EMAIL);
        }

        @Test
        @DisplayName("Should not email an unrepresented defendant who does not want email")
        void shouldNotEmailDefendantWhoDoesNotWantEmail() {
            when(partyService.canSendEmailNotification(party, PartyRole.DEFENDANT)).thenReturn(false);

            notificationService.sendHearingNoticeEmail(pcsCase, party, PartyRole.DEFENDANT, false);

            verify(schedulerClient, never()).scheduleIfNotExists(any());
        }

        @Test
        @DisplayName("Should email a represented defendant's legal rep instead of the defendant")
        void shouldEmailRepresentedDefendantsLegalRep() {
            representBy(party, LEGAL_REP_EMAIL);

            notificationService.sendHearingNoticeEmail(pcsCase, party, PartyRole.DEFENDANT, false);

            assertScheduledEmailTo(LEGAL_REP_EMAIL);
            verify(partyService, never()).canSendEmailNotification(any(), any());
        }

        @Test
        @DisplayName("Should email the claimant legal rep")
        void shouldEmailClaimantLegalRep() {
            representBy(party, LEGAL_REP_EMAIL);
            when(partyService.canSendEmailNotification(party, PartyRole.CLAIMANT)).thenReturn(true);

            notificationService.sendHearingNoticeEmail(pcsCase, party, PartyRole.CLAIMANT, false);

            assertScheduledEmailTo(PARTY_EMAIL);
        }

        @Test
        @DisplayName("Should email a hearing change notice through the represented defendant's legal rep")
        void shouldEmailHearingChangeNoticeWithItsOwnTemplate() {
            when(templateConfiguration.isConfigured(EmailTemplate.HEARING_CHANGE_NOTICE)).thenReturn(true);
            when(templateConfiguration.getTemplateId(EmailTemplate.HEARING_CHANGE_NOTICE))
                .thenReturn("change-template");
            representBy(party, LEGAL_REP_EMAIL);

            notificationService.sendHearingChangeNoticeEmail(pcsCase, party, PartyRole.DEFENDANT, false);

            verify(schedulerClient).scheduleIfNotExists(schedulableInstanceCaptor.capture());
            SendEmailTaskData taskData = schedulableInstanceCaptor.getValue().getTaskInstance().getData();
            assertThat(taskData.getEmailAddress()).isEqualTo(LEGAL_REP_EMAIL);
            assertThat(taskData.getTemplateId()).isEqualTo("change-template");
        }

        @Test
        @DisplayName("Should email a party who needs Welsh with the Welsh notice of hearing template")
        void shouldEmailWelshNoticeOfHearing() {
            when(partyService.canSendEmailNotification(party, PartyRole.DEFENDANT)).thenReturn(true);
            when(templateConfiguration.getTemplateId(EmailTemplate.NOTICE_OF_HEARING_WELSH))
                .thenReturn("welsh-template");

            notificationService.sendHearingNoticeEmail(pcsCase, party, PartyRole.DEFENDANT, true);

            verify(schedulerClient).scheduleIfNotExists(schedulableInstanceCaptor.capture());
            SendEmailTaskData taskData = schedulableInstanceCaptor.getValue().getTaskInstance().getData();
            assertThat(taskData.getTemplateId()).isEqualTo("welsh-template");
        }

        @Test
        @DisplayName("Should email a party who needs Welsh with the Welsh hearing change notice template")
        void shouldEmailWelshHearingChangeNotice() {
            when(partyService.canSendEmailNotification(party, PartyRole.DEFENDANT)).thenReturn(true);
            when(templateConfiguration.isConfigured(EmailTemplate.HEARING_CHANGE_NOTICE_WELSH)).thenReturn(true);
            when(templateConfiguration.getTemplateId(EmailTemplate.HEARING_CHANGE_NOTICE_WELSH))
                .thenReturn("welsh-change-template");

            notificationService.sendHearingChangeNoticeEmail(pcsCase, party, PartyRole.DEFENDANT, true);

            verify(schedulerClient).scheduleIfNotExists(schedulableInstanceCaptor.capture());
            SendEmailTaskData taskData = schedulableInstanceCaptor.getValue().getTaskInstance().getData();
            assertThat(taskData.getTemplateId()).isEqualTo("welsh-change-template");
        }

        @Test
        @DisplayName("Should not email a hearing change notice until its template is configured")
        void shouldNotEmailHearingChangeNoticeWithoutATemplate() {
            when(templateConfiguration.isConfigured(EmailTemplate.HEARING_CHANGE_NOTICE)).thenReturn(false);

            notificationService.sendHearingChangeNoticeEmail(pcsCase, party, PartyRole.DEFENDANT, false);

            verify(schedulerClient, never()).scheduleIfNotExists(any());
            verify(templateConfiguration, never()).getTemplateId(any());
        }

        private void representBy(PartyEntity represented, String legalRepEmail) {
            OrganisationEntity legalRep = OrganisationEntity.builder()
                .claimPartyContactDetails(List.of(ClaimPartyContactDetailsEntity.builder()
                    .pcsCase(pcsCase)
                    .emailAddress(legalRepEmail)
                    .build()))
                .build();
            represented.getClaimPartyOrganisationList().add(ClaimPartyOrganisationEntity.builder()
                .party(represented)
                .organisation(legalRep)
                .active(YesOrNo.YES)
                .build());
        }

        private void assertScheduledEmailTo(String email) {
            verify(schedulerClient).scheduleIfNotExists(schedulableInstanceCaptor.capture());
            SendEmailTaskData taskData = schedulableInstanceCaptor.getValue().getTaskInstance().getData();
            assertThat(taskData.getEmailAddress()).isEqualTo(email);
            assertThat(taskData.getTemplateId()).isEqualTo(HEARING_TEMPLATE_ID);
            assertThat(taskData.getPersonalisation()).containsEntry("loginUrl", "https://pcs.example");
        }
    }
}
