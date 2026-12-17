package uk.gov.hmcts.reform.pcs.notify.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseNameFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.notify.model.EmailNotificationResponse;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationRecipient;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplateLanguage;
import uk.gov.hmcts.reform.pcs.notify.template.EnforcementDraftReminderEmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.TemplatePersonalisation;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WARRANT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WRIT_OF_RESTITUTION;

@ExtendWith(MockitoExtension.class)
class EnforcementDraftReminderNotificationServiceTest {

    private static final long CASE_REFERENCE = 1234567890123456L;
    private static final LocalDate DELETION_DATE = LocalDate.of(2026, 1, 5);

    @Mock
    private EmailService emailService;
    @Mock
    private CaseReferenceFormatter caseReferenceFormatter;
    @Mock
    private CaseNameFormatter caseNameFormatter;

    private EnforcementDraftReminderNotificationService underTest;
    private PcsCaseEntity pcsCase;

    @BeforeEach
    void setUp() {
        underTest = new EnforcementDraftReminderNotificationService(
            emailService, caseReferenceFormatter, caseNameFormatter, "https://manage-case.example");
        pcsCase = new PcsCaseEntity();
        pcsCase.setCaseReference(CASE_REFERENCE);
    }

    @Test
    void shouldEmailWhoeverLastSavedTheApplicationWithTheDeletionDateInBothLanguages() {
        // Given
        EnforcementApplicationEntity enfApplication = application("saver@example.com");
        when(caseReferenceFormatter.formatCaseReferenceWithDashes(CASE_REFERENCE)).thenReturn("1234-5678-9012-3456");
        when(caseNameFormatter.formatCaseName(pcsCase)).thenReturn("Jane Smith vs John Doe");
        when(emailService.sendEmail(any(), any(), any(), any(), any(), any()))
            .thenReturn(new EmailNotificationResponse());

        // When
        boolean sent = underTest.sendDraftReminder(enfApplication, WARRANT, EmailTemplateLanguage.WELSH, DELETION_DATE);

        // Then
        assertThat(sent).isTrue();
        ArgumentCaptor<NotificationRecipient> recipient = ArgumentCaptor.forClass(NotificationRecipient.class);
        ArgumentCaptor<TemplatePersonalisation> personalisation =
            ArgumentCaptor.forClass(TemplatePersonalisation.class);
        verify(emailService).sendEmail(recipient.capture(), eq(EnforcementDraftReminderEmailTemplate.WARRANT),
                                       eq(EmailTemplateLanguage.WELSH), personalisation.capture(),
                                       eq(NotificationClaimType.ENFORCEMENT), eq(enfApplication));
        assertThat(recipient.getValue().email()).isEqualTo("saver@example.com");
        assertThat(recipient.getValue().pcsCase()).isSameAs(pcsCase);
        assertThat(personalisation.getValue().toMap())
            .containsEntry("firstName", "Sam")
            .containsEntry("lastName", "Saver")
            .containsEntry("caseNumber", "1234-5678-9012-3456")
            .containsEntry("caseName", "Jane Smith vs John Doe")
            .containsEntry("deletionDate", "5 January 2026")
            .containsEntry("deletionDateCy", "5 Ionawr 2026")
            .containsEntry("nextStepUrl", "https://manage-case.example/cases/case-details/PCS/PCS/1234567890123456");
    }

    @Test
    void shouldUseTheTemplateForTheEnforcementType() {
        // Given
        when(emailService.sendEmail(any(), any(), any(), any(), any(), any()))
            .thenReturn(new EmailNotificationResponse());

        // When
        underTest.sendDraftReminder(application("saver@example.com"), WRIT_OF_RESTITUTION,
                                    EmailTemplateLanguage.ENGLISH, DELETION_DATE);

        // Then
        verify(emailService).sendEmail(any(), eq(EnforcementDraftReminderEmailTemplate.WRIT), any(), any(), any(),
                                       any());
    }

    @Test
    void shouldReportNothingSentWhenNoEmailWasScheduled() {
        // Given
        when(emailService.sendEmail(any(), any(), any(), any(), any(), any())).thenReturn(null);

        // When
        boolean sent = underTest.sendDraftReminder(application("saver@example.com"), WARRANT,
                                                   EmailTemplateLanguage.ENGLISH, DELETION_DATE);

        // Then
        assertThat(sent).isFalse();
    }

    @Test
    void shouldSkipWhenNobodyIsRecordedAsHavingSavedTheApplication() {
        // When
        boolean sent = underTest.sendDraftReminder(application(null), WARRANT, EmailTemplateLanguage.ENGLISH,
                                                   DELETION_DATE);

        // Then
        assertThat(sent).isFalse();
        verify(emailService, never()).sendEmail(any(), any(), any(), any(), any(), any());
        verifyNoInteractions(caseReferenceFormatter, caseNameFormatter);
    }

    private EnforcementApplicationEntity application(String saverEmail) {
        return EnforcementApplicationEntity.builder()
            .pcsCase(pcsCase)
            .lastSavedByEmail(saverEmail)
            .lastSavedByFirstName("Sam")
            .lastSavedByLastName("Saver")
            .build();
    }
}
