package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Element;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.KeyValuePair;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Finds each {@link ScanField} among the key-value pairs Document Intelligence read, by comparing the printed label
 * with the field's known labels as normalised text. Position on the page plays no part, so a reflowed or re-issued
 * form still reads.
 */
@Component
public class ScanFieldMapper {

    public static final double LOW_CONFIDENCE_THRESHOLD = 0.8;

    static final double MATCH_THRESHOLD = 0.7;
    private static final double GENERIC_ALIAS_SCORE = 0.9;
    private static final double FUZZY_MIN_SIMILARITY = 0.8;
    private static final Pattern OPTIONAL_PLURAL = Pattern.compile("\\(s\\)");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^a-z0-9]+");

    public List<ExtractedField> map(AnalyzeResult result) {
        List<KeyValuePair> pairs = result == null || result.keyValuePairs() == null
            ? List.of() : result.keyValuePairs();

        return Arrays.stream(ScanField.values())
            .map(field -> extract(field, pairs))
            .toList();
    }

    private ExtractedField extract(ScanField field, List<KeyValuePair> pairs) {
        Optional<Match> best = pairs.stream()
            .filter(pair -> pair.key() != null && StringUtils.isNotBlank(pair.key().content()))
            .map(pair -> new Match(pair, score(field, pair.key().content())))
            .filter(match -> match.score() >= MATCH_THRESHOLD)
            .max(Comparator.comparingDouble(Match::score)
                     .thenComparingDouble(match -> confidenceOf(match.pair())));

        if (best.isEmpty()) {
            return ExtractedField.missing(field, null, null);
        }

        KeyValuePair pair = best.get().pair();
        String label = clean(pair.key().content());
        Integer page = pageOf(pair);
        String text = pair.value() == null ? null : StringUtils.trimToNull(pair.value().content());
        if (text == null) {
            return ExtractedField.missing(field, label, page);
        }

        Double confidence = pair.confidence();
        return new ExtractedField(field, label, text, confidence, page, outcomeFor(field, text, confidence));
    }

    private FieldOutcome outcomeFor(ScanField field, String text, Double confidence) {
        if (!field.applyTo(PCSCase.builder().build(), text)) {
            return FieldOutcome.UNREADABLE;
        }
        return confidence == null || confidence < LOW_CONFIDENCE_THRESHOLD
            ? FieldOutcome.LOW_CONFIDENCE : FieldOutcome.EXTRACTED;
    }

    static double score(ScanField field, String printedLabel) {
        String label = normalise(printedLabel);
        return field.getLabels().stream()
            .mapToDouble(alias -> similarity(label, normalise(alias)))
            .max()
            .orElse(0);
    }

    private static double similarity(String label, String alias) {
        if (label.isEmpty() || alias.isEmpty()) {
            return 0;
        }
        if (label.equals(alias)) {
            return alias.contains(" ") ? 1.0 : GENERIC_ALIAS_SCORE;
        }

        Set<String> labelTokens = new HashSet<>(Arrays.asList(label.split(" ")));
        Set<String> aliasTokens = new HashSet<>(Arrays.asList(alias.split(" ")));
        boolean aliasContained = labelTokens.containsAll(aliasTokens)
            && (aliasTokens.size() > 1 || labelTokens.size() <= 2);
        if (aliasContained) {
            return 0.6 + 0.4 * aliasTokens.size() / labelTokens.size();
        }

        int distance = StringUtils.getLevenshteinDistance(label, alias);
        double similarity = 1.0 - (double) distance / Math.max(label.length(), alias.length());
        return similarity >= FUZZY_MIN_SIMILARITY ? similarity * 0.95 : 0;
    }

    static String normalise(String text) {
        String lower = text.toLowerCase(Locale.UK).replace("'", "").replace("’", "");
        String withoutPlural = OPTIONAL_PLURAL.matcher(lower).replaceAll("");
        return NON_ALPHANUMERIC.matcher(withoutPlural).replaceAll(" ").trim();
    }

    private static double confidenceOf(KeyValuePair pair) {
        return pair.confidence() == null ? 0 : pair.confidence();
    }

    private static Integer pageOf(KeyValuePair pair) {
        return firstPage(pair.key()).or(() -> firstPage(pair.value())).orElse(null);
    }

    private static Optional<Integer> firstPage(Element element) {
        if (element == null || element.boundingRegions() == null) {
            return Optional.empty();
        }
        return element.boundingRegions().stream()
            .map(region -> region.pageNumber())
            .filter(page -> page != null)
            .findFirst();
    }

    private static String clean(String text) {
        return text.replaceAll("\\s*\\R\\s*", " ").trim();
    }

    private record Match(KeyValuePair pair, double score) {
    }
}
