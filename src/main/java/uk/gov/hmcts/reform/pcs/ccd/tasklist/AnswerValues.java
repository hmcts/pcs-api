package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * What counts as no answer, shared by everything that reads a draft: a missing or null value, text that is blank,
 * and an empty list or object.
 */
final class AnswerValues {

    private AnswerValues() {
    }

    static boolean isEmpty(JsonNode value) {
        return value == null
            || value.isNull()
            || (value.isTextual() && value.asText().isBlank())
            || ((value.isArray() || value.isObject()) && value.isEmpty());
    }
}
