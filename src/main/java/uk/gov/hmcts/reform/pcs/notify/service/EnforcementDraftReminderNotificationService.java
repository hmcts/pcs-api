package uk.gov.hmcts.reform.pcs.notify.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseNameFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationRecipient;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplateLanguage;
import uk.gov.hmcts.reform.pcs.notify.template.EnforcementDraftReminderEmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.enforcement.EnforcementDraftReminderPersonalisation;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * Sends the draft enforcement application reminder (HDPI-2544) to whoever last saved the application, rendered from
 * the Pebble templates of {@link EnforcementDraftReminderEmailTemplate} and linked to the application in
 * {@code case_notification}.
 */
@Slf4j
@Service
public class EnforcementDraftReminderNotificationService {

    private static final DateTimeFormatter ENGLISH_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);
    private static final DateTimeFormatter WELSH_DATE =
        DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("cy"));

    private final EmailService emailService;
    private final CaseReferenceFormatter caseReferenceFormatter;
    private final CaseNameFormatter caseNameFormatter;
    private final String manageCaseUrl;

    public EnforcementDraftReminderNotificationService(EmailService emailService,
                                                       CaseReferenceFormatter caseReferenceFormatter,
                                                       CaseNameFormatter caseNameFormatter,
                                                       @Value("${notify.links.manage-case-url}") String manageCaseUrl) {
        this.emailService = emailService;
        this.caseReferenceFormatter = caseReferenceFormatter;
        this.caseNameFormatter = caseNameFormatter;
        this.manageCaseUrl = manageCaseUrl;
    }

    /**
     * Emails whoever last saved the application that its draft will be deleted on {@code deletionDate}.
     *
     * @return whether an email was scheduled: not if nobody is recorded as having saved the application
     */
    public boolean sendDraftReminder(EnforcementApplicationEntity enfApplication,
                                     SelectEnforcementType enforcementType,
                                     EmailTemplateLanguage language,
                                     LocalDate deletionDate) {
        String email = enfApplication.getLastSavedByEmail();
        if (isBlank(email)) {
            log.info("Skipping enforcement draft reminder for application {}: no saver email",
                     enfApplication.getId());
            return false;
        }

        PcsCaseEntity pcsCase = enfApplication.getPcsCase();
        EnforcementDraftReminderPersonalisation personalisation = EnforcementDraftReminderPersonalisation.builder()
            .firstName(enfApplication.getLastSavedByFirstName())
            .lastName(enfApplication.getLastSavedByLastName())
            .caseNumber(caseReferenceFormatter.formatCaseReferenceWithDashes(pcsCase.getCaseReference()))
            .caseName(caseNameFormatter.formatCaseName(pcsCase))
            .deletionDate(ENGLISH_DATE.format(deletionDate))
            .deletionDateCy(WELSH_DATE.format(deletionDate))
            .nextStepUrl("%s/cases/case-details/PCS/PCS/%s".formatted(manageCaseUrl, pcsCase.getCaseReference()))
            .build();

        return emailService.sendEmail(
            new NotificationRecipient(email, null, pcsCase, null, null),
            EnforcementDraftReminderEmailTemplate.forType(enforcementType),
            language,
            personalisation,
            NotificationClaimType.ENFORCEMENT,
            enfApplication
        ) != null;
    }
}
