package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.BoundingRegion;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Element;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.KeyValuePair;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Span;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FormLayout.Item;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FormLayout.TextLine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reads what was written in the box under a question of the form: the paragraphs between the question's printed
 * heading and the next heading, without the printed text of the form or its tick boxes. Document Intelligence
 * returns writing inside a box as paragraphs, never as the value of the question, and sometimes merges the heading and
 * the writing into one paragraph, so the lines it read, which are finer, say where the writing is and what to outline.
 */
final class WrittenTextReader {

    private static final Pattern NEXT_HEADING = Pattern.compile(
        "^\\s*(?:\\d{1,2}[a-z]?\\s*\\.(?:\\d|\\s|$)|\\([a-z]\\)\\s)", Pattern.CASE_INSENSITIVE);
    private static final int ENDING_WORDS = 3;
    private static final int ROUGH_WORD_LENGTH = 5;

    /**
     * What was written under a question: its text, one paragraph to a line with a blank line between, and the lines
     * it was read from.
     */
    record Written(String heading, String text, List<Item> items, int page) {
    }

    private WrittenTextReader() {
    }

    /**
     * Reads what was written under the question whose printed heading starts a paragraph.
     *
     * @param heading the printed heading of the question, as it starts a paragraph
     * @param printedHeading all the words the form prints for the question, when Document Intelligence may have merged
     *                       them with the writing, else null
     * @param printed other text the form prints under the heading
     */
    static Optional<Written> read(FormLayout layout, Form form, Pattern heading, String printedHeading,
                                  Set<String> printed) {
        List<Item> paragraphs = layout.lines().stream().filter(item -> item.form() == form).toList();
        int start = -1;
        for (int i = 0; i < paragraphs.size() && start < 0; i++) {
            if (heading.matcher(clean(paragraphs.get(i).label())).find()) {
                start = i;
            }
        }
        if (start < 0) {
            return Optional.empty();
        }
        Item headingItem = paragraphs.get(start);
        List<Item> used = new ArrayList<>();
        List<String> texts = new ArrayList<>();

        String headingText = clean(headingItem.label());
        String remainder = printedHeading == null ? "" : remainderAfter(headingText, printedHeading);
        remainder = withoutPrinted(remainder, printed);
        if (!remainder.isBlank()) {
            texts.add(remainder);
            used.addAll(lineItems(layout, headingItem, offsetOfSuffix(headingItem, remainder, headingText)));
        }

        for (int i = start + 1; i < paragraphs.size(); i++) {
            Item paragraph = paragraphs.get(i);
            String content = clean(paragraph.label());
            if (!Objects.equals(paragraph.section(), headingItem.section()) || layout.isHeadingParagraph(paragraph)
                || NEXT_HEADING.matcher(content).find()
                || content.contains(ScanValueParser.SELECTED) || content.contains(ScanValueParser.UNSELECTED)) {
                break;
            }
            if (content.isBlank() || PrintedText.isPrinted(content) || isPrinted(content, printed)) {
                continue;
            }
            texts.add(content);
            used.addAll(lineItems(layout, paragraph, -1));
        }
        if (texts.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Written(headingText, String.join("\n\n", texts), List.copyOf(used),
                                       used.getFirst().page()));
    }

    private static boolean isPrinted(String content, Set<String> printed) {
        return printed.contains(ScanFieldMapper.normalise(content));
    }

    /**
     * The words that follow the printed heading in a paragraph, found by where the heading's last words end. When
     * those words are not found, a paragraph that is much longer than the heading is taken to hold the heading and
     * then the writing.
     */
    static String remainderAfter(String content, String printedHeading) {
        String[] words = content.split("\\s+");
        String[] printedWords = printedHeading.trim().split("\\s+");
        int ending = Math.min(ENDING_WORDS, printedWords.length);
        for (int end = ending - 1; end < words.length; end++) {
            boolean matches = true;
            for (int back = 0; back < ending && matches; back++) {
                matches = sameWord(words[end - back], printedWords[printedWords.length - 1 - back]);
            }
            if (matches) {
                return String.join(" ", Arrays.copyOfRange(words, end + 1, words.length));
            }
        }
        boolean merged = words.length > printedWords.length + ENDING_WORDS;
        return merged ? String.join(" ", Arrays.copyOfRange(words, printedWords.length + 1, words.length)) : "";
    }

    private static boolean sameWord(String first, String second) {
        String a = ScanFieldMapper.normalise(first);
        String b = ScanFieldMapper.normalise(second);
        if (a.equals(b)) {
            return true;
        }
        return a.length() >= ROUGH_WORD_LENGTH && b.length() >= ROUGH_WORD_LENGTH
            && StringUtils.getLevenshteinDistance(a, b) <= 1;
    }

    /**
     * The text with any printed paragraph that leads it taken off.
     */
    private static String withoutPrinted(String text, Set<String> printed) {
        String rest = text;
        boolean stripped = true;
        while (stripped && !rest.isBlank()) {
            stripped = false;
            for (String printedText : printed) {
                String normalised = ScanFieldMapper.normalise(rest);
                if (normalised.startsWith(printedText)) {
                    int words = printedText.split(" ").length;
                    String[] parts = rest.trim().split("\\s+");
                    rest = String.join(" ", Arrays.copyOfRange(parts, Math.min(words, parts.length), parts.length));
                    stripped = true;
                }
            }
        }
        return rest;
    }

    /**
     * Where in the text of the scan the last words of a paragraph start, for a paragraph whose first words are the
     * printed heading.
     */
    private static int offsetOfSuffix(Item paragraph, String suffix, String content) {
        Optional<Span> span = spans(paragraph).stream().findFirst();
        return span.map(first -> first.offset() + Math.max(0, content.lastIndexOf(suffix))).orElse(-1);
    }

    private static List<Span> spans(Item paragraph) {
        Element element = paragraph.pair().key();
        return element.spans() == null ? List.of() : element.spans().stream()
            .filter(span -> span.offset() != null && span.length() != null).toList();
    }

    /**
     * The lines a paragraph is made of, or the paragraph when there are none to tell. Only lines that end after
     * {@code from} are kept, which cuts off the printed heading of a merged paragraph.
     */
    private static List<Item> lineItems(FormLayout layout, Item paragraph, int from) {
        List<Span> spans = spans(paragraph);
        List<Item> items = new ArrayList<>();
        for (TextLine line : layout.textLines()) {
            boolean inside = line.page() == paragraph.page() && spans.stream()
                .anyMatch(span -> line.offset() >= span.offset() && line.end() <= span.offset() + span.length());
            if (inside && line.end() > from) {
                Element element = new Element(line.content(), List.of(new BoundingRegion(line.page(),
                                                                                           line.polygon())));
                items.add(new Item(line.page(), line.top(), line.left(), line.form(), paragraph.section(),
                                   new KeyValuePair(element, element, line.confidence())));
            }
        }
        return items.isEmpty() ? List.of(paragraph) : items;
    }

    private static String clean(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").trim();
    }
}
