package uk.gov.hmcts.reform.pcs.ccd.renderer.tabs;

import io.pebbletemplates.pebble.PebbleEngine;
import io.pebbletemplates.pebble.template.PebbleTemplate;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.riskassessment.RiskAssessmentRow;
import uk.gov.hmcts.reform.pcs.config.PebbleConfiguration;
import uk.gov.hmcts.reform.pcs.exception.TemplateRenderingException;

import java.io.IOException;
import java.io.Writer;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RiskAssessmentRendererTest {

    private final RiskAssessmentRenderer renderer =
        new RiskAssessmentRenderer(new PebbleConfiguration().pebbleEngine());

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldRenderTheRequestedAudienceOnly(boolean claimantView) {
        String html = renderer.render(Instant.parse("2026-10-10T12:00:00Z"), List.of(), claimantView);

        assertThat(html).contains("10 October 2026")
            .doesNotContain("Print", "onclick=");
        if (claimantView) {
            assertThat(html).contains("Your risk assessment", "Information provided by you", "when you were")
                .doesNotContain("Bailiff note", "Risk assessment level", "No notes added yet", "Add a bailiff note",
                                "not set yet", "select action");
        } else {
            assertThat(html).contains("Bailiff note", "Risk assessment level", "Claimant risk assessment",
                "Information provided by the claimant", "when they were",
                "No notes added yet. (To add one, select ‘Add a bailiff note’ from the ‘Next step’ menu.)",
                "Not set yet (To set the risk level, select ‘Set risk level’ from the ‘Next step’ menu.)");
        }
    }

    @ParameterizedTest
    @CsvSource({
        "2026-10-10T12:00:00Z, 10 October 2026",
        "2026-06-09T23:30:00Z, 10 June 2026",
        "2026-11-09T23:30:00Z, 9 November 2026",
        "2026-03-29T00:30:00Z, 29 March 2026",
        "2026-03-29T23:30:00Z, 30 March 2026",
        "2026-10-24T23:30:00Z, 25 October 2026",
        "2026-10-25T23:30:00Z, 25 October 2026"
    })
    void shouldFormatTheDateInEnglishUsingUkTimeIncludingDst(String submittedAt, String expectedDate) {
        String html = renderer.render(Instant.parse(submittedAt), List.of(), true);

        assertThat(html).contains("Information provided by you on " + expectedDate + " when you were");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldSeparateQuestionsAndDivideTheValuesWithinEachAnswer(boolean claimantView) {
        List<RiskAssessmentRow> rows = List.of(
            new RiskAssessmentRow("Does anyone living at the property pose a risk to the bailiff?", "Yes", List.of()),
            new RiskAssessmentRow("What kind of risks do they pose to the bailiff?", "Violent or aggressive behaviour",
                                  List.of("Aggressive dogs or other animals")),
            new RiskAssessmentRow("How have they been violent or aggressive?", "Police attended last week", List.of()),
            new RiskAssessmentRow("Is anyone living at the property vulnerable?", "Yes", List.of("Support required")),
            new RiskAssessmentRow("Is it difficult to access the property?", "No", List.of()),
            new RiskAssessmentRow("Do you want to tell us anything else that could help with the eviction?",
                                  "Yes", List.of("Contact the caretaker")));

        Document document = Jsoup.parse(renderer.render(Instant.parse("2026-10-10T12:00:00Z"), rows, claimantView));
        var assessment = document.selectFirst("dl.govuk-summary-card");
        assertThat(assessment).isNotNull();
        var renderedRows = assessment.select(".govuk-summary-list__row");

        assertThat(renderedRows).hasSize(6);
        assertThat(renderedRows.get(1).selectFirst("dt").text())
            .isEqualTo("What kind of risks do they pose to the bailiff?");
        assertThat(renderedRows.get(1).select("dd p").eachText())
            .containsExactly("Violent or aggressive behaviour", "Aggressive dogs or other animals");
        assertThat(renderedRows.get(1).select("dd hr")).hasSize(1);
        assertThat(renderedRows.get(2).selectFirst("dt").text())
            .isEqualTo("How have they been violent or aggressive?");
        assertThat(renderedRows.get(3).select("dd p").eachText()).containsExactly("Yes", "Support required");
        assertThat(renderedRows.get(3).select("dd hr")).hasSize(1);
        assertThat(renderedRows.get(4).select("dd hr")).isEmpty();
        assertThat(renderedRows.get(5).select("dd hr")).hasSize(1);
        assertThat(assessment.select("dt[class~=govuk-!-width-one-half]")).hasSize(6);
        assertThat(assessment.select("dd[class~=govuk-!-width-one-half]")).hasSize(6);
    }

    @Test
    void shouldEscapeClaimantTextAndPreserveLineBreaksInSemanticMarkup() {
        List<RiskAssessmentRow> rows = List.of(new RiskAssessmentRow(
            "Is it difficult to access the property?", "Yes",
            List.of("First line\n<script>alert(1)</script>\nA & B < C ${caseTitleMarkdown}")));

        String html = renderer.render(Instant.parse("2026-10-10T12:00:00Z"), rows, true);

        assertThat(html)
            .contains("<h2", "<dl", "<dt", "<dd", "First line<br>", "&#60;script&#62;", "&#38;", "&#60;",
                      "&#36;&#123;caseTitleMarkdown&#125;")
            .doesNotContain("<script>", "Bailiff note", "Risk assessment level", "onclick=", "Print",
                            "${caseTitleMarkdown}");
    }

    @Test
    void shouldWrapTemplateEvaluationFailures() throws IOException {
        PebbleEngine engine = mock(PebbleEngine.class);
        PebbleTemplate template = mock(PebbleTemplate.class);
        IOException cause = new IOException("Unable to write template");
        when(engine.getTemplate("tabs/risk-assessment")).thenReturn(template);
        doThrow(cause).when(template).evaluate(any(Writer.class), anyMap(), eq(Locale.UK));
        RiskAssessmentRenderer failingRenderer = new RiskAssessmentRenderer(engine);

        assertThatThrownBy(() -> failingRenderer.render(Instant.parse("2026-10-10T12:00:00Z"), List.of(), false))
            .isInstanceOf(TemplateRenderingException.class)
            .hasCause(cause);
    }
}
