package uk.gov.hmcts.reform.pcs.config;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplate;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "notify")
@RequiredArgsConstructor
public class NotificationTemplateConfiguration {

    // Staff chosen in LaunchDarkly send hearing notices before release 1.4, so these emails always go in their
    // release 1.4 form: they have no earlier one.
    private static final Set<EmailTemplate> ALWAYS_RELEASE_14 =
        EnumSet.of(EmailTemplate.NOTICE_OF_HEARING, EmailTemplate.NOTICE_OF_HEARING_WELSH,
            EmailTemplate.HEARING_CHANGE_NOTICE, EmailTemplate.HEARING_CHANGE_NOTICE_WELSH);

    private final FeatureToggleService featureToggleService;

    private Map<String, String> templates;
    private Map<String, String> legacyTemplates;

    public boolean isRelease14Enabled() {
        return featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4);
    }

    /** Whether the email goes with its release 1.4 template and personalisation. */
    public boolean usesRelease14(EmailTemplate template) {
        return ALWAYS_RELEASE_14.contains(template) || isRelease14Enabled();
    }

    public String getTemplateId(EmailTemplate template) {
        if (usesRelease14(template)) {
            return getRelease14TemplateId(template);
        }

        return getLegacyTemplateId(template);
    }

    /** Whether the template has an id for the current release, so an email can be sent with it. */
    public boolean isConfigured(EmailTemplate template) {
        Map<String, String> configured = usesRelease14(template) ? templates : legacyTemplates;
        return configured != null && !isBlankId(configured.get(template.getTemplateKey()));
    }

    private static boolean isBlankId(String templateId) {
        return templateId == null || templateId.isBlank();
    }

    private String getRelease14TemplateId(EmailTemplate template) {
        if (templates == null || templates.isEmpty()) {
            throw new IllegalStateException("Notification templates are not configured");
        }

        String templateId = templates.get(template.getTemplateKey());
        if (templateId == null || templateId.isBlank()) {
            throw new IllegalArgumentException(
                "Missing release 1.4 template for key: " + template.getTemplateKey()
            );
        }

        return templateId;
    }

    private String getLegacyTemplateId(EmailTemplate template) {
        if (legacyTemplates == null || legacyTemplates.isEmpty()) {
            throw new IllegalStateException("Legacy notification templates are not configured");
        }

        String templateId = legacyTemplates.get(template.getTemplateKey());
        if (templateId == null || templateId.isBlank()) {
            throw new IllegalArgumentException(
                "Missing legacy template for key: " + template.getTemplateKey()
            );
        }

        return templateId;
    }
}
