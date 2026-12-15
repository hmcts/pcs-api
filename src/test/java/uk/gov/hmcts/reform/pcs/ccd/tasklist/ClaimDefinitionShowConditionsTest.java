package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.CaseType;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Reads the definition written by {@code generateCCDConfig} and checks the evaluator understands every page show
 * condition in the make a claim event. Runs from the {@code definitionTest} task.
 */
@Tag("ccd-definition")
class ClaimDefinitionShowConditionsTest {

    private static final Path EVENT_FIELDS = Path.of(
        "build/definitions", CaseType.getCaseType(), "CaseEventToFields", "resumePossessionClaim.json");

    @Test
    void shouldUnderstandEveryPageShowConditionInTheGeneratedDefinition() throws IOException {
        assertThat(EVENT_FIELDS).as("run generateCCDConfig first").isRegularFile();

        Map<String, String> conditions = new TreeMap<>();
        for (JsonNode row : new ObjectMapper().readTree(EVENT_FIELDS.toFile())) {
            JsonNode condition = row.get("PageShowCondition");
            if (condition != null && !condition.asText().isBlank()) {
                conditions.put(row.get("PageID").asText(), condition.asText());
            }
        }

        assertThat(conditions).isNotEmpty();
        JsonNode noData = new ObjectMapper().createObjectNode();
        // evaluate and fieldReferences throw for a condition the evaluator cannot read, where isVisible would
        // quietly treat the page as shown
        conditions.forEach((page, condition) -> {
            assertThatCode(() -> ShowConditionEvaluator.evaluate(condition, noData))
                .as("page %s condition %s is understood", page, condition)
                .doesNotThrowAnyException();
            assertThat(ShowConditionEvaluator.fieldReferences(condition))
                .as("page %s condition %s names its fields", page, condition)
                .isNotEmpty();
        });
    }
}
