package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.BoundingRegion;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Element;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.KeyValuePair;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Paragraph;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The key-value pairs of a scan in reading order, each placed in the form it is on and the section of that form it
 * follows. A section starts at the nearest preceding heading or paragraph that names it: "First claimant" and
 * "Second defendant (if applicable)" on the N5, a numbered question such as "3.2 The current rent is" on the N119.
 * Document Intelligence tags those headings inconsistently, as section headings, plain paragraphs or keys without a
 * value, so all three are read.
 */
final class FormLayout {

    static final String PARTY_SECTION = "%s#%d";
    static final String DOCUMENTS_SECTION = "documents";
    static final double MIN_SELECTION_CONFIDENCE = 0.5;

    private static final Pattern PARTY_HEADING = Pattern.compile(
        "^(first|second|third)\\s+(claimant|defendant)\\b.*", Pattern.CASE_INSENSITIVE);
    private static final Pattern DOCUMENTS_HEADING = Pattern.compile(
        "^claimant.?s or claimant.?s legal representative.?s address to which documents should be sent.*",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern QUESTION = Pattern.compile(
        "^(?:\\d{1,2}\\.\\d{1,2}|\\d{1,2}\\s*\\.)(?:\\s*\\.)*\\s+['\"‘’“”]?[A-Za-z].{12,}",
        Pattern.DOTALL);
    private static final Pattern QUESTION_ID = Pattern.compile("^(\\d{1,2}(?:\\.\\d{1,2})?)");
    private static final Map<String, Integer> ORDINALS = Map.of("first", 1, "second", 2, "third", 3);
    private static final double SAME_LINE = 0.04;

    record Item(int page, double top, double left, Form form, String section, KeyValuePair pair) {

        String label() {
            return pair.key().content();
        }

        String value() {
            return pair.value() == null ? null : StringUtils.trimToNull(pair.value().content());
        }
    }

    private final List<Item> items;
    private final List<Item> lines;
    private final Map<Integer, Form> formByPage;

    private FormLayout(List<Item> items, List<Item> lines, Map<Integer, Form> formByPage) {
        this.items = items;
        this.lines = lines;
        this.formByPage = formByPage;
    }

    Form formOfPage(int page) {
        return formByPage.getOrDefault(page, Form.OTHER);
    }

    List<Item> items() {
        return items;
    }

    /**
     * The paragraphs of the scan in reading order, each as an item whose label and value are its text.
     */
    List<Item> lines() {
        return lines;
    }

    static FormLayout of(AnalyzeResult result) {
        if (result == null) {
            return new FormLayout(List.of(), List.of(), Map.of());
        }
        List<Paragraph> paragraphs = result.paragraphs() == null ? List.of() : result.paragraphs();
        Set<Integer> unsure = unsureMarkOffsets(result);
        List<KeyValuePair> pairs = (result.keyValuePairs() == null ? List.<KeyValuePair>of() : result.keyValuePairs())
            .stream().filter(pair -> !isUnsureMark(pair, unsure)).toList();
        Map<Integer, Form> formByPage = formsByPage(paragraphs);

        List<Entry> entries = new ArrayList<>();
        for (Paragraph paragraph : paragraphs) {
            if (!isPageFurniture(paragraph) && StringUtils.isNotBlank(paragraph.content())) {
                entries.add(Entry.of(paragraph, formByPage));
            }
        }
        for (KeyValuePair pair : pairs) {
            if (pair.key() != null && StringUtils.isNotBlank(pair.key().content())) {
                entries.add(Entry.of(pair, formByPage));
            }
        }
        List<Entry> ordered = inReadingOrder(entries);
        List<Item> items = new ArrayList<>();
        List<Item> lines = new ArrayList<>();
        placeInSections(ordered, wordConfidences(result), writtenValues(pairs), items, lines);
        return new FormLayout(items, lines, formByPage);
    }

    /**
     * Where the selection marks Document Intelligence is not sure of start in the text of the scan. Dust and the cells
     * of a comb are read as marks at a fraction of the confidence of a real tick.
     */
    private static Set<Integer> unsureMarkOffsets(AnalyzeResult result) {
        Set<Integer> offsets = new HashSet<>();
        if (result.pages() == null) {
            return offsets;
        }
        result.pages().stream()
            .filter(page -> page.selectionMarks() != null)
            .flatMap(page -> page.selectionMarks().stream())
            .filter(mark -> mark.confidence() != null && mark.confidence() < MIN_SELECTION_CONFIDENCE
                && mark.span() != null && mark.span().offset() != null)
            .forEach(mark -> offsets.add(mark.span().offset()));
        return offsets;
    }

    private static boolean isUnsureMark(KeyValuePair pair, Set<Integer> unsure) {
        return pair.value() != null && pair.value().spans() != null
            && pair.value().spans().stream().anyMatch(span -> unsure.contains(span.offset()))
            && (":selected:".equals(pair.value().content()) || ":unselected:".equals(pair.value().content()));
    }

    /**
     * Orders entries by page and height, then groups those within {@link #SAME_LINE} of the first entry of a line as
     * one line, where a paragraph comes before a key-value pair and the leftmost comes first.
     */
    private static List<Entry> inReadingOrder(List<Entry> entries) {
        List<Entry> byHeight = new ArrayList<>(entries);
        byHeight.sort(Comparator.comparingInt(Entry::page).thenComparingDouble(Entry::top));

        List<Entry> ordered = new ArrayList<>();
        List<Entry> line = new ArrayList<>();
        for (Entry entry : byHeight) {
            if (!line.isEmpty() && (entry.page() != line.getFirst().page()
                || entry.top() - line.getFirst().top() > SAME_LINE)) {
                ordered.addAll(sortLine(line));
                line.clear();
            }
            line.add(entry);
        }
        ordered.addAll(sortLine(line));
        return ordered;
    }

    private static List<Entry> sortLine(List<Entry> line) {
        return line.stream()
            .sorted(Comparator.comparingInt((Entry entry) -> entry.pair() == null ? 0 : 1)
                        .thenComparingDouble(Entry::left))
            .toList();
    }

    /**
     * The confidence of each word of the scan against where it starts in the text, which is how a paragraph, that has
     * no confidence of its own, is given the lowest of its words'.
     */
    private static NavigableMap<Integer, Double> wordConfidences(AnalyzeResult result) {
        NavigableMap<Integer, Double> confidences = new TreeMap<>();
        if (result.pages() != null) {
            result.pages().stream()
                .filter(page -> page.words() != null)
                .flatMap(page -> page.words().stream())
                .filter(word -> word.span() != null && word.span().offset() != null && word.confidence() != null)
                .forEach(word -> confidences.put(word.span().offset(), word.confidence()));
        }
        return confidences;
    }

    private static Double confidenceOf(Paragraph paragraph, NavigableMap<Integer, Double> words) {
        if (paragraph.spans() == null || paragraph.spans().isEmpty()) {
            return null;
        }
        return paragraph.spans().stream()
            .filter(span -> span.offset() != null && span.length() != null)
            .flatMap(span -> words.subMap(span.offset(), true, span.offset() + span.length(), false).values()
                .stream())
            .min(Double::compare)
            .orElse(null);
    }

    /**
     * What was written in the boxes of the scan. A paragraph that is the same text is the answer to a box, even when
     * it starts like a numbered question, as the first line of an address does when it reads "41. High Street".
     */
    private static Set<String> writtenValues(List<KeyValuePair> pairs) {
        Set<String> values = new HashSet<>();
        pairs.stream()
            .filter(FormLayout::hasValue)
            .forEach(pair -> values.add(pair.value().content().trim().replaceAll("\\s+", " ")));
        return values;
    }

    private static void placeInSections(List<Entry> entries, NavigableMap<Integer, Double> words,
                                        Set<String> written, List<Item> items, List<Item> lines) {
        Form currentForm = null;
        String section = null;
        for (Entry entry : entries) {
            if (entry.form() != currentForm) {
                currentForm = entry.form();
                section = null;
            }
            Optional<String> marker = entry.pair() == null && written.contains(
                entry.paragraph().content().trim().replaceAll("\\s+", " ")) ? Optional.empty() : marker(entry);
            if (marker.isPresent()) {
                section = marker.get();
            } else if (entry.pair() != null) {
                items.add(new Item(entry.page(), entry.top(), entry.left(), entry.form(), section, entry.pair()));
            }
            if (entry.pair() == null) {
                Element text = new Element(entry.paragraph().content(), entry.paragraph().boundingRegions());
                lines.add(new Item(entry.page(), entry.top(), entry.left(), entry.form(), section,
                                   new KeyValuePair(text, text, confidenceOf(entry.paragraph(), words))));
            }
        }
    }

    private static Optional<String> marker(Entry entry) {
        String text = entry.pair() == null ? entry.paragraph().content() : entry.pair().key().content();
        if (entry.pair() != null && hasValue(entry.pair())) {
            return Optional.empty();
        }
        String line = text.trim().replaceAll("\\s+", " ");
        Matcher party = PARTY_HEADING.matcher(line);
        if (party.matches()) {
            return Optional.of(PARTY_SECTION.formatted(party.group(2).toLowerCase(Locale.UK),
                                                       ORDINALS.get(party.group(1).toLowerCase(Locale.UK))));
        }
        if (entry.pair() == null) {
            if (DOCUMENTS_HEADING.matcher(line).matches()) {
                return Optional.of(DOCUMENTS_SECTION);
            }
            Matcher question = QUESTION.matcher(line);
            if (question.matches()) {
                Matcher id = QUESTION_ID.matcher(line);
                return id.find() ? Optional.of(id.group(1)) : Optional.empty();
            }
        }
        return Optional.empty();
    }

    private static boolean hasValue(KeyValuePair pair) {
        return pair.value() != null && StringUtils.isNotBlank(pair.value().content());
    }

    private static Map<Integer, Form> formsByPage(List<Paragraph> paragraphs) {
        Map<Integer, Form> forms = new HashMap<>();
        for (Paragraph paragraph : paragraphs) {
            Form form = formOf(paragraph.content());
            if (form != Form.OTHER && paragraph.boundingRegions() != null && !paragraph.boundingRegions().isEmpty()) {
                int page = paragraph.boundingRegions().getFirst().pageNumber();
                if (isPageFurniture(paragraph) || !forms.containsKey(page)) {
                    forms.put(page, form);
                }
            }
        }
        return forms;
    }

    private static Form formOf(String content) {
        if (content == null) {
            return Form.OTHER;
        }
        String text = content.trim();
        if (text.startsWith("N119 ")) {
            return Form.N119;
        }
        if (text.startsWith("N5 ")) {
            return Form.N5;
        }
        return Form.OTHER;
    }

    private static boolean isPageFurniture(Paragraph paragraph) {
        return "pageFooter".equals(paragraph.role()) || "pageNumber".equals(paragraph.role())
            || "pageHeader".equals(paragraph.role());
    }

    private record Entry(int page, double top, double left, Form form, Paragraph paragraph, KeyValuePair pair) {

        static Entry of(Paragraph paragraph, Map<Integer, Form> formByPage) {
            BoundingRegion region = paragraph.boundingRegions().getFirst();
            return new Entry(region.pageNumber(), top(region), left(region),
                             formByPage.getOrDefault(region.pageNumber(), Form.OTHER), paragraph, null);
        }

        static Entry of(KeyValuePair pair, Map<Integer, Form> formByPage) {
            BoundingRegion region = pair.key().boundingRegions() == null || pair.key().boundingRegions().isEmpty()
                ? new BoundingRegion(0, List.of()) : pair.key().boundingRegions().getFirst();
            return new Entry(region.pageNumber() == null ? 0 : region.pageNumber(), top(region), left(region),
                             formByPage.getOrDefault(region.pageNumber(), Form.OTHER), null, pair);
        }

        private static double top(BoundingRegion region) {
            return coordinate(region, 1);
        }

        private static double left(BoundingRegion region) {
            return coordinate(region, 0);
        }

        private static double coordinate(BoundingRegion region, int offset) {
            List<Double> polygon = region.polygon();
            double min = Double.MAX_VALUE;
            for (int i = offset; polygon != null && i < polygon.size(); i += 2) {
                min = Math.min(min, polygon.get(i));
            }
            return min == Double.MAX_VALUE ? 0 : min;
        }
    }
}
