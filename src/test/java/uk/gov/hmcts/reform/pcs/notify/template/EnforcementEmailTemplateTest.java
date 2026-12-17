package uk.gov.hmcts.reform.pcs.notify.template;

import io.pebbletemplates.pebble.PebbleEngine;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import uk.gov.hmcts.reform.pcs.config.PebbleConfiguration;

import java.io.IOException;
import java.io.StringWriter;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EnforcementEmailTemplateTest {

    private final PebbleEngine engine = new PebbleConfiguration().emailPebbleEngine();

    @ParameterizedTest
    @EnumSource(EnforcementEmailTemplate.class)
    void shouldRenderEnglishAndWelshBodiesWithTheCaseDetails(EnforcementEmailTemplate template) throws IOException {
        for (EmailTemplateLanguage language : EmailTemplateLanguage.values()) {
            String body = render("notify/%s/%s".formatted(language.getFolderName(), template.getBodyTemplatePath()));

            assertThat(body).contains("Dear Claimant Name", "1234-5678-1234-5678", "CLAIMANT V DEFENDANT");
        }
        assertThat(template.getEnglishSubject()).isNotBlank();
        assertThat(template.getWelshSubject()).isNotBlank();
    }

    private String render(String path) throws IOException {
        StringWriter writer = new StringWriter();
        engine.getTemplate(path).evaluate(writer, Map.of(
            "salutationName", "Claimant Name",
            "caseNumber", "1234-5678-1234-5678",
            "caseName", "Claimant v Defendant"
        ));
        return writer.toString();
    }
}
