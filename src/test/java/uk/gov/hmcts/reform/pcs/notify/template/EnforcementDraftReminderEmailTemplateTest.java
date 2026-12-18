package uk.gov.hmcts.reform.pcs.notify.template;

import io.pebbletemplates.pebble.PebbleEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.config.PebbleConfiguration;

import java.io.IOException;
import java.io.StringWriter;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WARRANT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WARRANT_OF_RESTITUTION;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WRIT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WRIT_OF_RESTITUTION;

/**
 * Renders the draft reminder's Pebble templates with the email engine the service uses, so a broken include or a
 * missing personalisation field fails here rather than in a sent email.
 */
class EnforcementDraftReminderEmailTemplateTest {

    private static final Map<String, Object> PERSONALISATION = Map.of(
        "firstName", "Sam",
        "lastName", "Saver",
        "caseNumber", "1234-5678-9012-3456",
        "caseName", "Jane Smith vs John Doe",
        "deletionDate", "5 January 2026",
        "deletionDateCy", "5 Ionawr 2026",
        "nextStepUrl", "https://manage-case.example/cases/case-details/PCS/PCS/1234567890123456"
    );

    private final PebbleEngine emailPebbleEngine = new PebbleConfiguration().emailPebbleEngine();

    @ParameterizedTest
    @MethodSource("templatesForTypes")
    void shouldUseTheWarrantOrWritReminderForTheEnforcementType(SelectEnforcementType type,
                                                                EnforcementDraftReminderEmailTemplate expected) {
        assertThat(EnforcementDraftReminderEmailTemplate.forType(type)).isEqualTo(expected);
    }

    private static Stream<Arguments> templatesForTypes() {
        return Stream.of(
            arguments(WARRANT, EnforcementDraftReminderEmailTemplate.WARRANT),
            arguments(WARRANT_OF_RESTITUTION, EnforcementDraftReminderEmailTemplate.WARRANT),
            arguments(WRIT, EnforcementDraftReminderEmailTemplate.WRIT),
            arguments(WRIT_OF_RESTITUTION, EnforcementDraftReminderEmailTemplate.WRIT)
        );
    }

    @ParameterizedTest
    @EnumSource(EnforcementDraftReminderEmailTemplate.class)
    void shouldRenderTheEnglishReminder(EnforcementDraftReminderEmailTemplate template) throws IOException {
        String email = render(EmailTemplateLanguage.ENGLISH, template);

        assertThat(email)
            .startsWith("Dear Sam Saver")
            .contains("Case number: 1234-5678-9012-3456")
            .contains("Case name: Jane Smith vs John Doe")
            .contains("HM Courts and Tribunals Service\nTelephone: 0300 123 7050")
            .contains("[Find out about call charges](https://www.gov.uk/call-charges)")
            .contains("Your application has been saved as a draft and will be deleted on 5 January 2026.")
            .contains("To continue your application, sign in to your account at: "
                          + "https://manage-case.example/cases/case-details/PCS/PCS/1234567890123456")
            .doesNotContain("Annwyl", "{{", "}}");
    }

    @ParameterizedTest
    @EnumSource(EnforcementDraftReminderEmailTemplate.class)
    void shouldRenderTheBilingualReminderEnglishFirst(EnforcementDraftReminderEmailTemplate template)
        throws IOException {
        String email = render(EmailTemplateLanguage.WELSH, template);

        assertThat(email)
            .startsWith("Dear Sam Saver")
            .contains("will be deleted on 5 January 2026.")
            .contains("Annwyl Sam Saver")
            .contains("Rhif yr achos: 1234-5678-9012-3456")
            .contains("Enw'r achos: Jane Smith vs John Doe")
            .contains("Gwasanaeth Llysoedd a Thribiwnlysoedd EF\nFfôn: 0300 123 7050")
            .contains("[Gwybodaeth am gostau galwadau](https://www.gov.uk/call-charges)")
            .contains("Mae eich cais wedi'i gadw fel drafft a bydd yn cael ei ddileu ar 5 Ionawr 2026.")
            .doesNotContain("{{", "}}");
        assertThat(email.indexOf("Dear Sam Saver")).isLessThan(email.indexOf("Annwyl Sam Saver"));
    }

    @Test
    void shouldTellWarrantClaimantsToLookUnderMoneyAndHousing() throws IOException {
        assertThat(render(EmailTemplateLanguage.WELSH, EnforcementDraftReminderEmailTemplate.WARRANT))
            .contains("select the 'Money' category and then the 'Housing' category")
            .contains("dewiswch y categori Arian ac yna'r categori Tai")
            .doesNotContain("High Court district registries");
    }

    @Test
    void shouldTellWritClaimantsToLookUnderHighCourtDistrictRegistries() throws IOException {
        assertThat(render(EmailTemplateLanguage.WELSH, EnforcementDraftReminderEmailTemplate.WRIT))
            .contains("select the 'High Court district registries' to find it")
            .contains("dewiswch y categori 'Cofrestrfeydd Dosbarth yr Uchel Lys'")
            .doesNotContain("'Money' category", "categori Arian");
    }

    private String render(EmailTemplateLanguage language, EnforcementDraftReminderEmailTemplate template)
        throws IOException {
        StringWriter writer = new StringWriter();
        emailPebbleEngine
            .getTemplate("notify/%s/%s".formatted(language.getFolderName(), template.getBodyTemplatePath()))
            .evaluate(writer, PERSONALISATION);
        return writer.toString();
    }
}
