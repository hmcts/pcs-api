package uk.gov.hmcts.reform.pcs.ccd.renderer.tabs;

import io.pebbletemplates.pebble.PebbleEngine;
import io.pebbletemplates.pebble.template.PebbleTemplate;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.config.PebbleConfiguration;
import uk.gov.hmcts.reform.pcs.exception.TemplateRenderingException;

import java.io.IOException;
import java.io.Writer;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RiskAssessmentRendererTest {

    @Test
    void shouldWrapTemplateEvaluationFailures() throws IOException {
        PebbleEngine engine = mock(PebbleEngine.class);
        PebbleTemplate template = mock(PebbleTemplate.class);
        IOException cause = new IOException("Unable to write template");
        when(engine.getTemplate("tabs/risk-assessment")).thenReturn(template);
        doThrow(cause).when(template).evaluate(any(Writer.class), anyMap());
        RiskAssessmentRenderer renderer = new RiskAssessmentRenderer(engine);

        assertThatThrownBy(() -> renderer.render(List.of(), false))
            .isInstanceOf(TemplateRenderingException.class)
            .hasCause(cause);
    }
}
