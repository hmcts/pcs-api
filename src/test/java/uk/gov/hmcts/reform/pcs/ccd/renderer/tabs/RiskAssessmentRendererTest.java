package uk.gov.hmcts.reform.pcs.ccd.renderer.tabs;

import io.pebbletemplates.pebble.PebbleEngine;
import io.pebbletemplates.pebble.template.PebbleTemplate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.riskassessment.RiskAssessmentRow;
import uk.gov.hmcts.reform.pcs.ccd.renderer.model.BailiffNote;
import uk.gov.hmcts.reform.pcs.config.PebbleConfiguration;
import uk.gov.hmcts.reform.pcs.exception.TemplateRenderingException;

import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

@ExtendWith(MockitoExtension.class)
class RiskAssessmentRendererTest {

    @Captor
    private ArgumentCaptor<Map<String, Object>> contextMapCaptor;

    private final RiskAssessmentRenderer renderer =
        new RiskAssessmentRenderer(new PebbleConfiguration().pebbleEngine());

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldRenderTheRequestedAudienceOnly(boolean claimantView) {
        String html = renderer.render(Instant.parse("2026-10-10T12:00:00Z"), List.of(), List.of(), claimantView);

        assertThat(html).contains("10 October 2026", "govuk-section-break--visible")
            .doesNotContain("Print", "onclick=");
        if (claimantView) {
            assertThat(html).contains("Your risk assessment", "Information provided by you", "when you were")
                .doesNotContain("Bailiff note", "Risk assessment level", "not added yet", "not set yet",
                                "select action");
        } else {
            assertThat(html).contains("Bailiff note", "Risk assessment level", "Claimant risk assessment",
                "Information provided by the claimant", "when they were",
                "not added yet (click on the 'select action' button above)",
                "not set yet (click on the 'select action' button above)");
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
        String html = renderer.render(Instant.parse(submittedAt), List.of(), List.of(),true);

        assertThat(html).contains("Information provided by you on " + expectedDate + " when you were");
    }

    @Test
    void shouldRenderTheQuestionAnswerAndDetailsInOrder() {
        List<RiskAssessmentRow> rows = List.of(new RiskAssessmentRow(
            "Does anyone living at the property pose a risk to the bailiff?", "Yes",
            List.of("Violent or aggressive behaviour", "Police attended last week")));

        String html = renderer.render(Instant.parse("2026-10-10T12:00:00Z"), rows, List.of(),false);

        assertThat(html).containsSubsequence("<dt", "Does anyone living at the property pose a risk to the bailiff?",
            "<dd", ">Yes<", "Violent or aggressive behaviour", "Police attended last week");
    }

    @Test
    void shouldEscapeClaimantTextAndPreserveLineBreaksInSemanticMarkup() {
        List<RiskAssessmentRow> rows = List.of(new RiskAssessmentRow(
            "Is it difficult to access the property?", "Yes",
            List.of("First line\n<script>alert(1)</script>\nA & B < C ${caseTitleMarkdown}")));

        String html = renderer.render(Instant.parse("2026-10-10T12:00:00Z"), rows, List.of(), true);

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

        Instant testInstant = Instant.parse("2026-10-10T12:00:00Z");
        assertThatThrownBy(() -> failingRenderer.render(testInstant, List.of(), List.of(), false))
            .isInstanceOf(TemplateRenderingException.class)
            .hasCause(cause);
    }

    @Test
    void shouldRenderBailiffNotesForInternalUsers() throws IOException {
        // Given
        List<BailiffNote> bailiffNotes = List.of(mock(BailiffNote.class), mock(BailiffNote.class));

        PebbleEngine pebbleEngine = mock(PebbleEngine.class);
        PebbleTemplate pebbleTemplate = stubPebbleTemplate(pebbleEngine, "rendered template");

        RiskAssessmentRenderer testableRenderer = new RiskAssessmentRenderer(pebbleEngine);

        // When
        String html = testableRenderer.render(Instant.now(), List.of(), bailiffNotes, false);

        // Then
        assertThat(html).isEqualTo("rendered template");
        verify(pebbleTemplate).evaluate(isA(StringWriter.class), contextMapCaptor.capture(), eq(Locale.UK));
        Map<String, Object> contextMap = contextMapCaptor.getValue();
        assertThat(contextMap).containsEntry("bailiffNotes", bailiffNotes);
    }

    @SuppressWarnings("SameParameterValue")
    private PebbleTemplate stubPebbleTemplate(PebbleEngine pebbleEngine,
                                              String renderedContent) throws IOException {
        PebbleTemplate pebbleTemplate = mock(PebbleTemplate.class, withSettings().strictness(Strictness.LENIENT));
        when(pebbleEngine.getTemplate("tabs/risk-assessment")).thenReturn(pebbleTemplate);
        doAnswer(invocationOnMock -> {
            StringWriter stringWriter = invocationOnMock.getArgument(0);
            stringWriter.write(renderedContent);
            return null;
        }).when(pebbleTemplate).evaluate(isA(StringWriter.class), anyMap(), eq(Locale.UK));

        return pebbleTemplate;
    }
}
