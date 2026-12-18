package uk.gov.hmcts.reform.pcs.notify.service;

import io.pebbletemplates.pebble.PebbleEngine;
import io.pebbletemplates.pebble.template.PebbleTemplate;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.exception.TemplateRenderingException;
import uk.gov.hmcts.reform.pcs.notify.PebbleEmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.exception.EmailServiceException;
import uk.gov.hmcts.reform.pcs.notify.model.EmailNotificationResponse;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationRecipient;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplateLanguage;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.PreRenderedPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.TemplatePersonalisation;

import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.util.Map;

@Service
public class EmailService {

    private final NotificationService notificationService;
    private final PebbleEngine emailPebbleEngine;

    public EmailService(NotificationService notificationService,
                        @Qualifier("emailPebbleEngine") PebbleEngine emailPebbleEngine) {

        this.notificationService = notificationService;
        this.emailPebbleEngine = emailPebbleEngine;
    }

    /**
     * Renders an email using Pebble templates in this service and sends
     * the rendered content to a simple generic template in Gov Notify.
     * @param recipient The email recipient
     * @param pebbleEmailTemplate The Pebble template identifier to use
     * @param templateLanguage The language for the template and subject
     * @param templatePersonalisation Personalisation (context) for the Pebble template
     * @param notificationType The notification type for auditing
     */
    public void sendEmail(NotificationRecipient recipient,
                          PebbleEmailTemplate pebbleEmailTemplate,
                          EmailTemplateLanguage templateLanguage,
                          TemplatePersonalisation templatePersonalisation,
                          NotificationClaimType notificationType) {

        notificationService.sendEmail(
            recipient,
            EmailTemplate.GENERIC_PRE_RENDERED_CONTENT,
            notificationType,
            render(pebbleEmailTemplate, templateLanguage, templatePersonalisation)
        );

    }

    /**
     * As {@link #sendEmail(NotificationRecipient, PebbleEmailTemplate, EmailTemplateLanguage, TemplatePersonalisation,
     * NotificationClaimType)}, also recording against the notification which Pebble template it was rendered from
     * (for example {@code cy/enforcement/draft-reminder/warrant}) and the enforcement application it is about.
     *
     * @param enfApplication the enforcement application the email is about, or null
     * @return the scheduled notification, or null if the email was not sent (for example, no recipient email)
     */
    public EmailNotificationResponse sendEmail(NotificationRecipient recipient,
                                               PebbleEmailTemplate pebbleEmailTemplate,
                                               EmailTemplateLanguage templateLanguage,
                                               TemplatePersonalisation templatePersonalisation,
                                               NotificationClaimType notificationType,
                                               EnforcementApplicationEntity enfApplication) {

        return notificationService.sendEmail(
            recipient,
            EmailTemplate.GENERIC_PRE_RENDERED_CONTENT,
            notificationType,
            render(pebbleEmailTemplate, templateLanguage, templatePersonalisation),
            "%s/%s".formatted(templateLanguage.getFolderName(), pebbleEmailTemplate.getBodyTemplatePath()),
            enfApplication
        );
    }

    private PreRenderedPersonalisation render(PebbleEmailTemplate pebbleEmailTemplate,
                                              EmailTemplateLanguage templateLanguage,
                                              TemplatePersonalisation templatePersonalisation) {

        String fullTemplatePath = "notify/%s/%s"
            .formatted(templateLanguage.getFolderName(), pebbleEmailTemplate.getBodyTemplatePath());

        String emailContent = renderTemplate(fullTemplatePath, templatePersonalisation.toMap());

        return PreRenderedPersonalisation.builder()
            .subject(getEmailSubject(pebbleEmailTemplate, templateLanguage))
            .emailContent(emailContent)
            .build();
    }

    private String renderTemplate(String templateName, Map<String, Object> context) {
        PebbleTemplate compiledTemplate = emailPebbleEngine.getTemplate(templateName);
        Writer writer = new StringWriter();

        try {
            compiledTemplate.evaluate(writer, context);
        } catch (IOException e) {
            throw new TemplateRenderingException("Failed to render template", e);
        }

        return writer.toString().trim();
    }

    private static String getEmailSubject(PebbleEmailTemplate emailTemplate, EmailTemplateLanguage templateLanguage) {
        return switch (templateLanguage) {
            case ENGLISH -> getEnglishSubject(emailTemplate);
            case WELSH -> getEnglishSubject(emailTemplate) + " / " + getWelshSubject(emailTemplate);
        };
    }

    private static String getEnglishSubject(PebbleEmailTemplate emailTemplate) {
        String englishSubject = emailTemplate.getEnglishSubject();
        if (StringUtils.isBlank(englishSubject)) {
            throw new EmailServiceException("No English email subject set for " + emailTemplate);
        }
        return englishSubject;
    }

    private static String getWelshSubject(PebbleEmailTemplate emailTemplate) {
        String welshSubject = emailTemplate.getWelshSubject();
        if (StringUtils.isBlank(welshSubject)) {
            throw new EmailServiceException("No Welsh email subject set for " + emailTemplate);
        }
        return welshSubject;
    }

}
