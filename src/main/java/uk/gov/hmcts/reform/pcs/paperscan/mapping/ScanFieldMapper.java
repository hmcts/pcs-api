package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Element;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.KeyValuePair;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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

    /**
     * Gives each field the best matching pair that has a value. A pair fills one field only, the closest label
     * winning, so a label that suits two fields goes to the one it matches better.
     */
    public List<ExtractedField> map(AnalyzeResult result) {
        List<KeyValuePair> pairs = result == null || result.keyValuePairs() == null
            ? List.of() : result.keyValuePairs().stream()
            .filter(pair -> pair.key() != null && StringUtils.isNotBlank(pair.key().content()))
            .toList();

        List<Candidate> candidates = new ArrayList<>();
        for (ScanField field : ScanField.values()) {
            for (KeyValuePair pair : pairs) {
                double score = score(field, pair.key().content());
                if (score >= MATCH_THRESHOLD) {
                    candidates.add(new Candidate(field, pair, score));
                }
            }
        }

        Map<ScanField, KeyValuePair> assigned = new EnumMap<>(ScanField.class);
        Set<KeyValuePair> claimed = Collections.newSetFromMap(new IdentityHashMap<>());
        candidates.stream()
            .filter(candidate -> hasValue(candidate.pair()))
            .sorted(Comparator.comparingDouble(Candidate::score).reversed()
                        .thenComparing(Comparator.comparingDouble(
                            (Candidate candidate) -> confidenceOf(candidate.pair())).reversed()))
            .forEach(candidate -> {
                if (!assigned.containsKey(candidate.field()) && claimed.add(candidate.pair())) {
                    assigned.put(candidate.field(), candidate.pair());
                }
            });

        return Arrays.stream(ScanField.values())
            .map(field -> assigned.containsKey(field)
                ? extract(field, assigned.get(field))
                : missing(field, candidates))
            .toList();
    }

    private ExtractedField extract(ScanField field, KeyValuePair pair) {
        String text = StringUtils.trimToNull(pair.value().content());
        Double confidence = pair.confidence();
        return new ExtractedField(field, clean(pair.key().content()), text, confidence, pageOf(pair),
                                  outcomeFor(field, text, confidence));
    }

    private ExtractedField missing(ScanField field, List<Candidate> candidates) {
        return candidates.stream()
            .filter(candidate -> candidate.field() == field)
            .max(Comparator.comparingDouble(Candidate::score))
            .map(candidate -> ExtractedField.missing(field, clean(candidate.pair().key().content()),
                                                     pageOf(candidate.pair())))
            .orElseGet(() -> ExtractedField.missing(field, null, null));
    }

    private static boolean hasValue(KeyValuePair pair) {
        return pair.value() != null && StringUtils.isNotBlank(pair.value().content());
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
        boolean aliasContained = aliasTokens.size() > 1 && labelTokens.containsAll(aliasTokens);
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

    private record Candidate(ScanField field, KeyValuePair pair, double score) {
    }
}
