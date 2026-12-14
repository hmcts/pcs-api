package uk.gov.hmcts.reform.pcs.ccd.pebble;

import io.pebbletemplates.pebble.extension.Filter;
import io.pebbletemplates.pebble.template.EvaluationContext;
import io.pebbletemplates.pebble.template.PebbleTemplate;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public class InsetMarkdownFilter implements Filter {

    @Override
    public List<String> getArgumentNames() {
        return Collections.emptyList();
    }

    @Override
    public Object apply(Object input,
                        Map<String, Object> args,
                        PebbleTemplate self,
                        EvaluationContext context,
                        int lineNumber) {

        if (input == null) {
            return "";
        }

        if (!(input instanceof String text)) {
            throw new IllegalArgumentException(
                "InsetMarkdownFilter expects a String but received: " + input.getClass().getSimpleName()
            );
        }

        if (text.isBlank()) {
            return "";
        }

        return "^ " + text.replaceAll("\r\n|\r|\n", "\n^ ");

    }

}

