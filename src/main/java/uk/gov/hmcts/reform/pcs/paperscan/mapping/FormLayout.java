package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.BoundingRegion;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Element;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.KeyValuePair;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Line;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Page;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Paragraph;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Span;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Table;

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
        "^(?:\\d{1,2}\\.\\d{1,2}|\\d{1,2}[a-z]?\\s*\\.)(?:\\s*\\.)*\\s+(?:\\([a-z]\\)\\s+)?[·•]?\\s*"
            + "['\"‘’“”]?(?::(?:un)?selected:\\s*)?[A-Za-z].{12,}",
        Pattern.DOTALL);
    private static final Pattern NUMBERED_HEADING = Pattern.compile("^\\d{1,2}\\.\\s+[A-Za-z].*", Pattern.DOTALL);
    private static final Pattern QUESTION_ID = Pattern.compile("^(\\d{1,2}(?:\\.\\d{1,2}|[a-z])?)");
    static final String STATEMENT_OF_TRUTH_SECTION = "statement-of-truth";
    private static final String LAST_PAGE_TEXT = "Find out how HM Courts";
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

    /**
     * A line of text of a page, where it sits in the text of the scan, and how sure Document Intelligence is of it.
     */
    record TextLine(int page, double top, double left, Form form, String content, List<Double> polygon, int offset,
                    int length, Double confidence) {

        int end() {
            return offset + length;
        }
    }

    private final List<Item> items;
    private final List<Item> lines;
    private final List<TextLine> textLines;
    private final Map<Integer, Form> formByPage;
    private final Set<Item> headings;
    private final List<Table> tables;
    private final List<Page> pages;
    private final NavigableMap<Integer, Double> words;

    private FormLayout(List<Item> items, List<Item> lines, List<TextLine> textLines, Map<Integer, Form> formByPage,
                       Set<Item> headings, List<Table> tables, List<Page> pages,
                       NavigableMap<Integer, Double> words) {
        this.items = items;
        this.lines = lines;
        this.textLines = textLines;
        this.formByPage = formByPage;
        this.headings = headings;
        this.tables = tables;
        this.pages = pages;
        this.words = words;
    }

    /**
     * Whether the paragraph is a heading of the form, which is where the writing under the question before it ends.
     */
    boolean isHeadingParagraph(Item paragraph) {
        return headings.contains(paragraph);
    }

    /**
     * The pages as Document Intelligence read them, with their words and selection marks.
     */
    List<Page> pages() {
        return pages;
    }

    /**
     * The tables of the scan in the order Document Intelligence found them.
     */
    List<Table> tables() {
        return tables;
    }

    /**
     * How sure Document Intelligence is of the text of the spans of the scan: the lowest confidence of their words.
     */
    Double spanConfidence(List<Span> spans) {
        return confidenceOf(spans, words);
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

    /**
     * The lines Document Intelligence read, in reading order, which are finer than the paragraphs when it merges
     * printed text and writing into one.
     */
    List<TextLine> textLines() {
        return textLines;
    }

    static FormLayout of(AnalyzeResult result) {
        if (result == null) {
            return new FormLayout(List.of(), List.of(), List.of(), Map.of(), Set.of(), List.of(),
                                  List.of(), new TreeMap<>());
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
        NavigableMap<Integer, Double> words = wordConfidences(result);
        Set<Item> headings = new HashSet<>();
        placeInSections(ordered, words, writtenValues(pairs), items, lines, headings);
        return new FormLayout(items, lines, readTextLines(result, words, formByPage), formByPage, headings,
                              result.tables() == null ? List.of() : result.tables(),
                              result.pages() == null ? List.of() : result.pages(), words);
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
        return confidenceOf(paragraph.spans(), words);
    }

    static Double confidenceOf(List<Span> spans, NavigableMap<Integer, Double> words) {
        if (spans == null || spans.isEmpty()) {
            return null;
        }
        return spans.stream()
            .filter(span -> span.offset() != null && span.length() != null)
            .flatMap(span -> words.subMap(span.offset(), true, span.offset() + span.length(), false).values()
                .stream())
            .min(Double::compare)
            .orElse(null);
    }

    private static List<TextLine> readTextLines(AnalyzeResult result, NavigableMap<Integer, Double> words,
                                            Map<Integer, Form> formByPage) {
        List<TextLine> lines = new ArrayList<>();
        if (result.pages() == null) {
            return lines;
        }
        for (Page page : result.pages()) {
            if (page.pageNumber() == null || page.lines() == null) {
                continue;
            }
            for (Line line : page.lines()) {
                if (line.spans() == null || line.spans().isEmpty() || line.spans().getFirst().offset() == null
                    || line.spans().getFirst().length() == null || StringUtils.isBlank(line.content())
                    || line.polygon() == null || line.polygon().size() < 2) {
                    continue;
                }
                Span span = line.spans().getFirst();
                lines.add(new TextLine(page.pageNumber(), Entry.coordinate(line.polygon(), 1),
                                       Entry.coordinate(line.polygon(), 0),
                                       formByPage.getOrDefault(page.pageNumber(), Form.OTHER), line.content(),
                                       line.polygon(), span.offset(), span.length(),
                                       confidenceOf(line.spans(), words)));
            }
        }
        lines.sort(Comparator.comparingInt(TextLine::offset));
        return lines;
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
                                        Set<String> written, List<Item> items, List<Item> lines,
                                        Set<Item> headings) {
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
                Element text = new Element(entry.paragraph().content(), entry.paragraph().boundingRegions(),
                                           entry.paragraph().spans());
                Item line = new Item(entry.page(), entry.top(), entry.left(), entry.form(), section,
                                     new KeyValuePair(text, text, confidenceOf(entry.paragraph(), words)));
                lines.add(line);
                if (isHeading(entry.paragraph())) {
                    headings.add(line);
                }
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
            if (isHeading(entry.paragraph()) && StringUtils.equalsIgnoreCase(line, "Statement of truth")) {
                return Optional.of(STATEMENT_OF_TRUTH_SECTION);
            }
            Matcher question = QUESTION.matcher(line);
            boolean numberedHeading = isHeading(entry.paragraph()) && NUMBERED_HEADING.matcher(line).matches();
            if (question.matches() && PrintedQuestions.isPrinted(line) || numberedHeading) {
                Matcher id = QUESTION_ID.matcher(line);
                return id.find() ? Optional.of(id.group(1)) : Optional.empty();
            }
        }
        return Optional.empty();
    }

    private static boolean isHeading(Paragraph paragraph) {
        return "sectionHeading".equals(paragraph.role()) || "title".equals(paragraph.role());
    }

    private static boolean hasValue(KeyValuePair pair) {
        return pair.value() != null && StringUtils.isNotBlank(pair.value().content());
    }

    private static Map<Integer, Form> formsByPage(List<Paragraph> paragraphs) {
        Map<Integer, Form> forms = new HashMap<>();
        TreeMap<Integer, Boolean> pages = new TreeMap<>();
        for (Paragraph paragraph : paragraphs) {
            if (paragraph.boundingRegions() == null || paragraph.boundingRegions().isEmpty()
                || paragraph.boundingRegions().getFirst().pageNumber() == null) {
                continue;
            }
            int page = paragraph.boundingRegions().getFirst().pageNumber();
            boolean closing = paragraph.content() != null && paragraph.content().contains(LAST_PAGE_TEXT);
            pages.merge(page, closing, Boolean::logicalOr);
            Form form = formOf(paragraph.content());
            if (form != Form.OTHER && (isPageFurniture(paragraph) || !forms.containsKey(page))) {
                forms.put(page, form);
            }
        }
        withPagesWithoutFooter(forms, pages);
        return forms;
    }

    /**
     * A page of a form that prints no footer, as the middle pages of the Wales N119 do, is of the form of the page
     * before it, up to the page that has the personal information notice every form ends with.
     */
    private static void withPagesWithoutFooter(Map<Integer, Form> forms, Map<Integer, Boolean> pages) {
        Form current = null;
        List<Integer> pending = new ArrayList<>();
        for (Map.Entry<Integer, Boolean> page : pages.entrySet()) {
            Form known = forms.get(page.getKey());
            if (known != null) {
                current = known;
                pending.clear();
            } else if (current != null) {
                pending.add(page.getKey());
                if (page.getValue()) {
                    Form form = current;
                    pending.forEach(unknown -> forms.put(unknown, form));
                    pending.clear();
                    current = null;
                }
            }
        }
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
            return coordinate(region.polygon(), offset);
        }

        private static double coordinate(List<Double> polygon, int offset) {
            double min = Double.MAX_VALUE;
            for (int i = offset; polygon != null && i < polygon.size(); i += 2) {
                min = Math.min(min, polygon.get(i));
            }
            return min == Double.MAX_VALUE ? 0 : min;
        }
    }
}
