package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.tasklist.ShowConditionEvaluator;
import uk.gov.hmcts.reform.pcs.ccd.CaseType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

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

    private static final Path EVENT_COMPLEX_TYPES = Path.of(
        "build/definitions", CaseType.getCaseType(), "CaseEventToComplexTypes", "resumePossessionClaim");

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

    @Test
    void shouldUnderstandEveryFieldShowConditionInTheGeneratedDefinition() throws IOException {
        assertThat(EVENT_FIELDS).as("run generateCCDConfig first").isRegularFile();

        Map<String, String> conditions = new TreeMap<>();
        collectFieldConditions(EVENT_FIELDS, conditions);
        try (Stream<Path> complexTypes = Files.list(EVENT_COMPLEX_TYPES)) {
            for (Path file : complexTypes.filter(path -> path.toString().endsWith(".json")).toList()) {
                collectFieldConditions(file, conditions);
            }
        }

        assertThat(conditions).isNotEmpty();
        JsonNode noData = new ObjectMapper().createObjectNode();
        conditions.forEach((field, condition) -> {
            assertThatCode(() -> ShowConditionEvaluator.evaluate(condition, noData))
                .as("field %s condition %s is understood", field, condition)
                .doesNotThrowAnyException();
        });
    }

    private static void collectFieldConditions(Path file, Map<String, String> conditions) throws IOException {
        for (JsonNode row : new ObjectMapper().readTree(file.toFile())) {
            JsonNode condition = row.get("FieldShowCondition");
            if (condition != null && !condition.asText().isBlank()) {
                String field = row.has("ListElementCode") ? row.get("ListElementCode").asText()
                    : row.get("CaseFieldID").asText();
                conditions.put(file.getFileName() + ":" + field + ":" + condition.asText(), condition.asText());
            }
        }
    }
}
