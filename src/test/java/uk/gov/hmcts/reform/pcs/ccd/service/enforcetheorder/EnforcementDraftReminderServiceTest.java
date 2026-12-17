package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.CaseFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.CasePartyFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DraftCaseDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.notify.model.EmailNotificationResponse;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationPersonalisationFactory;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.EnforcementDraftReminderPersonalisation;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.AWAITING_SUBMISSION_TO_HMCTS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.PENDING_CASE_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WARRANT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WARRANT_OF_RESTITUTION;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WRIT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WRIT_OF_RESTITUTION;
import static uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementDataUtil.buildEnforcementTypes;
import static uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate.ENFORCEMENT_DRAFT_REMINDER_WARRANT;
import static uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate.ENFORCEMENT_DRAFT_REMINDER_WARRANT_WELSH;
import static uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate.ENFORCEMENT_DRAFT_REMINDER_WRIT;
import static uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate.ENFORCEMENT_DRAFT_REMINDER_WRIT_WELSH;

@ExtendWith(MockitoExtension.class)
class EnforcementDraftReminderServiceTest {

    private static final int DISCARD_AFTER_DAYS = 30;
    private static final int REMIND_DAYS_BEFORE_DELETION = 14;
    private static final Instant NOW = Instant.parse("2026-12-03T02:00:00Z");
    private static final Instant LAST_SAVED = Instant.parse("2026-11-17T10:00:00Z");
    private static final LocalDate DELETION_DATE = LocalDate.of(2026, 12, 17);
    private static final long CASE_REFERENCE = 1234567890123456L;

    @Mock
    private EnforcementOrderRepository enforcementOrderRepository;
    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private PartyService partyService;
    @Mock
    private CaseFlagService caseFlagService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private NotificationPersonalisationFactory personalisationFactory;
    @Mock
    private TransactionTemplate transactionTemplate;

    private EnforcementDraftReminderService underTest;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        underTest = new EnforcementDraftReminderService(
            enforcementOrderRepository,
            draftCaseDataService,
            partyService,
            caseFlagService,
            notificationService,
            personalisationFactory,
            transactionTemplate,
            Clock.fixed(NOW, ZoneOffset.UTC)
        );
        lenient().when(transactionTemplate.execute(any()))
            .thenAnswer(invocation -> ((TransactionCallback<Object>) invocation.getArgument(0))
                .doInTransaction(null));
    }

    @Test
    void shouldLookForApplicationsSavedBetweenSixteenAndThirtyDaysAgoInDraftStates() {
        // Given
        noneDue();

        // When
        int sent = underTest.sendDraftRemindersBatch(DISCARD_AFTER_DAYS, REMIND_DAYS_BEFORE_DELETION);

        // Then
        assertThat(sent).isZero();
        verify(enforcementOrderRepository).findIdsOfAwaitingApplicationsDueDraftReminder(
            AWAITING_SUBMISSION_TO_HMCTS,
            Instant.parse("2026-11-17T02:00:00Z"),
            Instant.parse("2026-11-03T02:00:00Z")
        );
        verify(enforcementOrderRepository).findIdsOfSubmittedApplicationsDueDraftReminder(
            PENDING_CASE_ISSUED,
            Instant.parse("2026-11-17T02:00:00Z"),
            Instant.parse("2026-11-03T02:00:00Z")
        );
    }

    @Test
    void shouldRemindAwaitingSubmissionApplicationUsingTheTypeAndSaveTimeOfTheDraft() {
        // Given: the application row changed recently, but the deletion clock runs from its draft
        EnforcementApplicationEntity application = application(AWAITING_SUBMISSION_TO_HMCTS, emptyEnforcementOrder());
        application.setLastModifiedAt(NOW);
        linkDraft(application, WRIT, LAST_SAVED);
        dueApplications(application);
        EnforcementDraftReminderPersonalisation personalisation = personalisationFor(application);
        emailScheduled(application, ENFORCEMENT_DRAFT_REMINDER_WRIT, personalisation);

        // When
        int sent = underTest.sendDraftRemindersBatch(DISCARD_AFTER_DAYS, REMIND_DAYS_BEFORE_DELETION);

        // Then
        assertThat(sent).isEqualTo(1);
        verify(notificationService).sendEnforcementDraftReminderEmailNotification(
            application, ENFORCEMENT_DRAFT_REMINDER_WRIT, personalisation);
        verify(enforcementOrderRepository).markDraftReminderSent(application.getId(), NOW);
    }

    @Test
    void shouldRemindSubmittedApplicationUsingTheTypeInTheApplication() {
        // Given
        EnforcementApplicationEntity application = application(PENDING_CASE_ISSUED, enforcementOrder(WARRANT));
        dueApplications(application);
        EnforcementDraftReminderPersonalisation personalisation = personalisationFor(application);
        emailScheduled(application, ENFORCEMENT_DRAFT_REMINDER_WARRANT, personalisation);

        // When
        underTest.sendDraftRemindersBatch(DISCARD_AFTER_DAYS, REMIND_DAYS_BEFORE_DELETION);

        // Then
        verify(notificationService).sendEnforcementDraftReminderEmailNotification(
            application, ENFORCEMENT_DRAFT_REMINDER_WARRANT, personalisation);
        verify(draftCaseDataService, never()).parseCaseDataJson(any());
    }

    @Test
    void shouldUseTheTypeInTheDraftOverAnOlderTypeLeftOnTheApplication() {
        // Given
        EnforcementApplicationEntity application = application(AWAITING_SUBMISSION_TO_HMCTS, enforcementOrder(WARRANT));
        linkDraft(application, WRIT, LAST_SAVED);
        dueApplications(application);
        EnforcementDraftReminderPersonalisation personalisation = personalisationFor(application);
        emailScheduled(application, ENFORCEMENT_DRAFT_REMINDER_WRIT, personalisation);

        // When
        underTest.sendDraftRemindersBatch(DISCARD_AFTER_DAYS, REMIND_DAYS_BEFORE_DELETION);

        // Then
        verify(notificationService).sendEnforcementDraftReminderEmailNotification(
            application, ENFORCEMENT_DRAFT_REMINDER_WRIT, personalisation);
    }

    @Test
    void shouldSendWelshReminderWhenTheCaseHasTheWelshFlag() {
        // Given
        EnforcementApplicationEntity application = application(PENDING_CASE_ISSUED, enforcementOrder(WARRANT));
        CaseFlagEntity welshFlag = new CaseFlagEntity();
        application.getPcsCase().setCaseFlags(List.of(welshFlag));
        when(caseFlagService.isWelshCommunicationsPreference(welshFlag)).thenReturn(true);
        dueApplications(application);
        EnforcementDraftReminderPersonalisation personalisation = personalisationFor(application);
        emailScheduled(application, ENFORCEMENT_DRAFT_REMINDER_WARRANT_WELSH, personalisation);

        // When
        underTest.sendDraftRemindersBatch(DISCARD_AFTER_DAYS, REMIND_DAYS_BEFORE_DELETION);

        // Then
        verify(notificationService).sendEnforcementDraftReminderEmailNotification(
            application, ENFORCEMENT_DRAFT_REMINDER_WARRANT_WELSH, personalisation);
    }

    @Test
    void shouldSendWelshReminderWhenTheClaimantHasTheWelshFlag() {
        // Given
        EnforcementApplicationEntity application = application(PENDING_CASE_ISSUED, enforcementOrder(WRIT));
        CasePartyFlagEntity welshFlag = new CasePartyFlagEntity();
        PartyEntity claimant = new PartyEntity();
        claimant.setDefendantFlags(List.of(welshFlag));
        when(partyService.getPrimaryClaimantPartyEntity(application.getPcsCase())).thenReturn(claimant);
        when(caseFlagService.isWelshCommunicationsPreference(welshFlag)).thenReturn(true);
        dueApplications(application);
        EnforcementDraftReminderPersonalisation personalisation = personalisationFor(application);
        emailScheduled(application, ENFORCEMENT_DRAFT_REMINDER_WRIT_WELSH, personalisation);

        // When
        underTest.sendDraftRemindersBatch(DISCARD_AFTER_DAYS, REMIND_DAYS_BEFORE_DELETION);

        // Then
        verify(notificationService).sendEnforcementDraftReminderEmailNotification(
            application, ENFORCEMENT_DRAFT_REMINDER_WRIT_WELSH, personalisation);
    }

    @Test
    void shouldSkipApplicationWhenTheEnforcementTypeCannotBeFound() {
        // Given
        EnforcementApplicationEntity application = application(AWAITING_SUBMISSION_TO_HMCTS, emptyEnforcementOrder());
        dueApplications(application);

        // When
        int sent = underTest.sendDraftRemindersBatch(DISCARD_AFTER_DAYS, REMIND_DAYS_BEFORE_DELETION);

        // Then
        assertThat(sent).isZero();
        verify(notificationService, never()).sendEnforcementDraftReminderEmailNotification(any(), any(), any());
        verify(enforcementOrderRepository, never()).markDraftReminderSent(any(), any());
    }

    @Test
    void shouldUseTheApplicationItselfWhenAnAwaitingApplicationHasNoDraft() {
        // Given: as the deletion job does, no draft means counting from the application's own last change
        EnforcementApplicationEntity application = application(AWAITING_SUBMISSION_TO_HMCTS, enforcementOrder(WARRANT));
        dueApplications(application);
        EnforcementDraftReminderPersonalisation personalisation = personalisationFor(application);
        emailScheduled(application, ENFORCEMENT_DRAFT_REMINDER_WARRANT, personalisation);

        // When
        int sent = underTest.sendDraftRemindersBatch(DISCARD_AFTER_DAYS, REMIND_DAYS_BEFORE_DELETION);

        // Then
        assertThat(sent).isEqualTo(1);
        verify(draftCaseDataService, never()).parseCaseDataJson(any());
    }

    @Test
    void shouldNotMarkReminderSentWhenNoEmailWasScheduled() {
        // Given
        EnforcementApplicationEntity application = application(PENDING_CASE_ISSUED, enforcementOrder(WARRANT));
        dueApplications(application);
        when(personalisationFactory.enforcementDraftReminder(any(), any()))
            .thenReturn(EnforcementDraftReminderPersonalisation.builder().build());
        when(notificationService.sendEnforcementDraftReminderEmailNotification(any(), any(), any()))
            .thenReturn(null);

        // When
        int sent = underTest.sendDraftRemindersBatch(DISCARD_AFTER_DAYS, REMIND_DAYS_BEFORE_DELETION);

        // Then
        assertThat(sent).isZero();
        verify(enforcementOrderRepository, never()).markDraftReminderSent(any(), any());
    }

    @Test
    void shouldCarryOnWithOtherApplicationsWhenOneFails() {
        // Given
        EnforcementApplicationEntity failing = application(PENDING_CASE_ISSUED, enforcementOrder(WARRANT));
        EnforcementApplicationEntity succeeding = application(PENDING_CASE_ISSUED, enforcementOrder(WRIT));
        dueApplications(failing, succeeding);
        when(personalisationFactory.enforcementDraftReminder(any(), any()))
            .thenReturn(EnforcementDraftReminderPersonalisation.builder().build());
        when(notificationService.sendEnforcementDraftReminderEmailNotification(eq(failing), any(), any()))
            .thenThrow(new IllegalArgumentException("Missing release 1.4 template"));
        when(notificationService.sendEnforcementDraftReminderEmailNotification(eq(succeeding), any(), any()))
            .thenReturn(new EmailNotificationResponse());

        // When
        int sent = underTest.sendDraftRemindersBatch(DISCARD_AFTER_DAYS, REMIND_DAYS_BEFORE_DELETION);

        // Then
        assertThat(sent).isEqualTo(1);
        verify(enforcementOrderRepository, never()).markDraftReminderSent(eq(failing.getId()), any());
        verify(enforcementOrderRepository).markDraftReminderSent(succeeding.getId(), NOW);
    }

    @Test
    void shouldSkipApplicationDeletedBeforeItWasReminded() {
        // Given
        UUID id = UUID.randomUUID();
        when(enforcementOrderRepository.findIdsOfAwaitingApplicationsDueDraftReminder(any(), any(), any()))
            .thenReturn(List.of(id));
        when(enforcementOrderRepository.findIdsOfSubmittedApplicationsDueDraftReminder(any(), any(), any()))
            .thenReturn(List.of());
        when(enforcementOrderRepository.findById(id)).thenReturn(Optional.empty());

        // When
        int sent = underTest.sendDraftRemindersBatch(DISCARD_AFTER_DAYS, REMIND_DAYS_BEFORE_DELETION);

        // Then
        assertThat(sent).isZero();
        verify(notificationService, never()).sendEnforcementDraftReminderEmailNotification(any(), any(), any());
    }

    @ParameterizedTest
    @MethodSource("templates")
    void shouldUseWarrantOrWritTemplateInTheRightLanguage(SelectEnforcementType type, boolean welsh,
                                                          EmailTemplate expected) {
        assertThat(EnforcementDraftReminderService.selectTemplate(type, welsh)).isEqualTo(expected);
    }

    private static Stream<Arguments> templates() {
        return Stream.of(
            arguments(WARRANT, false, ENFORCEMENT_DRAFT_REMINDER_WARRANT),
            arguments(WARRANT, true, ENFORCEMENT_DRAFT_REMINDER_WARRANT_WELSH),
            arguments(WARRANT_OF_RESTITUTION, false, ENFORCEMENT_DRAFT_REMINDER_WARRANT),
            arguments(WARRANT_OF_RESTITUTION, true, ENFORCEMENT_DRAFT_REMINDER_WARRANT_WELSH),
            arguments(WRIT, false, ENFORCEMENT_DRAFT_REMINDER_WRIT),
            arguments(WRIT, true, ENFORCEMENT_DRAFT_REMINDER_WRIT_WELSH),
            arguments(WRIT_OF_RESTITUTION, false, ENFORCEMENT_DRAFT_REMINDER_WRIT),
            arguments(WRIT_OF_RESTITUTION, true, ENFORCEMENT_DRAFT_REMINDER_WRIT_WELSH)
        );
    }

    private static EnforcementApplicationEntity application(EnforcementState state, EnforcementOrder enforcementOrder) {

        PcsCaseEntity pcsCase = new PcsCaseEntity();
        pcsCase.setCaseReference(CASE_REFERENCE);
        pcsCase.setClaims(List.of(new ClaimEntity()));

        return EnforcementApplicationEntity.builder()
            .id(UUID.randomUUID())
            .state(state)
            .pcsCase(pcsCase)
            .enforcementOrder(enforcementOrder)
            .lastModifiedAt(LAST_SAVED)
            .lastSavedByEmail("saver@example.com")
            .build();
    }

    private static EnforcementOrder emptyEnforcementOrder() {
        return EnforcementOrder.builder().build();
    }

    private static EnforcementOrder enforcementOrder(SelectEnforcementType type) {
        return EnforcementOrder.builder().chooseEnforcementType(buildEnforcementTypes(type)).build();
    }

    private void noneDue() {
        when(enforcementOrderRepository.findIdsOfAwaitingApplicationsDueDraftReminder(any(), any(), any()))
            .thenReturn(List.of());
        when(enforcementOrderRepository.findIdsOfSubmittedApplicationsDueDraftReminder(any(), any(), any()))
            .thenReturn(List.of());
    }

    /** Returns the applications from the finder for their state. */
    private void dueApplications(EnforcementApplicationEntity... applications) {
        when(enforcementOrderRepository.findIdsOfAwaitingApplicationsDueDraftReminder(any(), any(), any()))
            .thenReturn(idsInState(AWAITING_SUBMISSION_TO_HMCTS, applications));
        when(enforcementOrderRepository.findIdsOfSubmittedApplicationsDueDraftReminder(any(), any(), any()))
            .thenReturn(idsInState(PENDING_CASE_ISSUED, applications));
        for (EnforcementApplicationEntity application : applications) {
            when(enforcementOrderRepository.findById(application.getId())).thenReturn(Optional.of(application));
        }
    }

    private static List<UUID> idsInState(EnforcementState state, EnforcementApplicationEntity... applications) {
        return Stream.of(applications)
            .filter(application -> application.getState() == state)
            .map(EnforcementApplicationEntity::getId)
            .toList();
    }

    /** Links a saved draft, with the given enforcement type, to the application, as the enforcement journey does. */
    private void linkDraft(EnforcementApplicationEntity application, SelectEnforcementType type, Instant lastSaved) {
        DraftCaseDataEntity draft = new DraftCaseDataEntity();
        draft.setCaseData("{draft json}");
        draft.setLastModifiedAt(lastSaved);
        application.setDraftCaseData(draft);
        PCSCase draftCase = PCSCase.builder().enforcementOrder(enforcementOrder(type)).build();
        when(draftCaseDataService.parseCaseDataJson("{draft json}")).thenReturn(draftCase);
    }

    private EnforcementDraftReminderPersonalisation personalisationFor(EnforcementApplicationEntity application) {
        EnforcementDraftReminderPersonalisation personalisation = mock(EnforcementDraftReminderPersonalisation.class);
        when(personalisationFactory.enforcementDraftReminder(application, DELETION_DATE))
            .thenReturn(personalisation);
        return personalisation;
    }

    private void emailScheduled(EnforcementApplicationEntity application, EmailTemplate template,
                                EnforcementDraftReminderPersonalisation personalisation) {
        when(notificationService.sendEnforcementDraftReminderEmailNotification(application, template, personalisation))
            .thenReturn(new EmailNotificationResponse());
    }
}
