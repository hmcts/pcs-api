package uk.gov.hmcts.reform.pcs.ccd.domain.order;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The judge's answer to court staff's query on an order they returned: how the judge dealt with it, and what they
 * wrote back. The make order page holds it in its form, as {@code query-outcome} and {@code query-answer}.
 */
public record QueryAnswer(Outcome outcome, String answer) {

    public static final String OUTCOME_FIELD = "query-outcome";
    public static final String ANSWER_FIELD = "query-answer";
    /** The page's fields for the answer, which a returned order leaves behind so its next query is answered afresh. */
    public static final Set<String> FIELDS = Set.of(OUTCOME_FIELD, ANSWER_FIELD);

    public enum Outcome {
        CHANGED("I have changed the order"),
        NO_CHANGE("No change is needed, the order is right as it is"),
        STAFF_TO_CHANGE("Court staff can make the change");

        private final String label;

        Outcome(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    /** The answer the page holds: an outcome it offers, with something written; otherwise none. */
    public static Optional<QueryAnswer> from(Map<String, Object> formData) {
        if (formData == null) {
            return Optional.empty();
        }
        Optional<Outcome> outcome = formData.get(OUTCOME_FIELD) instanceof String chosen
            ? Arrays.stream(Outcome.values()).filter(value -> value.name().equals(chosen)).findFirst()
            : Optional.empty();
        String answer = formData.get(ANSWER_FIELD) instanceof String written ? written.strip() : "";
        return outcome.isEmpty() || answer.isEmpty() ? Optional.empty()
            : Optional.of(new QueryAnswer(outcome.get(), answer));
    }

    /** As the Messages tab shows it: how the judge dealt with the query, then what they wrote. */
    public String body() {
        return outcome.getLabel() + ".\n\n" + answer;
    }
}
