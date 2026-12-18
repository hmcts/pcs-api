package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.BoundingRegion;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Element;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Page;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FormLayout.Item;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField.Box;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField.Role;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField.Source;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Reads each {@link ScanField} from a scan by placing the key-value pairs in the form and section they are printed
 * in (see {@link FormLayout}) and matching their labels, as normalised text, with the labels of the field's
 * {@link Source}s. Nothing is read that is not on the scan: a field with no value is reported missing.
 */
@Component
public class ScanFieldMapper {

    public static final double LOW_CONFIDENCE_THRESHOLD = 0.8;
    public static final String GROUND_SEPARATOR = "; ";

    static final double MATCH_THRESHOLD = 0.7;
    private static final double REGION_PRECISION = 10000.0;
    private static final double GENERIC_ALIAS_SCORE = 0.9;
    private static final double FUZZY_MIN_SIMILARITY = 0.8;
    private static final int PARTY_BLOCKS = 3;
    private static final Pattern OPTIONAL_PLURAL = Pattern.compile("\\(s\\)");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^a-z0-9]+");
    private static final Pattern HAS_DIGIT = Pattern.compile("\\d");
    private static final Pattern HAS_LETTER_OR_DIGIT = Pattern.compile("[\\p{L}\\d]");

    public List<ExtractedField> map(AnalyzeResult result) {
        FormLayout layout = FormLayout.of(result);
        Map<Integer, Page> pages = pagesByNumber(result);
        return Arrays.stream(ScanField.values())
            .map(field -> extract(field, layout, pages))
            .toList();
    }

    /**
     * The pages that were read, in order, each with the form it belongs to and the size its regions are measured in.
     */
    public List<ScanPage> pages(AnalyzeResult result) {
        FormLayout layout = FormLayout.of(result);
        return pagesByNumber(result).values().stream()
            .filter(page -> page.width() != null && page.height() != null)
            .map(page -> new ScanPage(page.pageNumber(), layout.formOfPage(page.pageNumber()), page.width(),
                                      page.height(), page.unit()))
            .toList();
    }

    private static Map<Integer, Page> pagesByNumber(AnalyzeResult result) {
        Map<Integer, Page> pages = new TreeMap<>();
        if (result != null && result.pages() != null) {
            result.pages().stream().filter(page -> page.pageNumber() != null)
                .forEach(page -> pages.put(page.pageNumber(), page));
        }
        return pages;
    }

    private static List<ScanRegion> regionsOf(List<Item> items, Map<Integer, Page> pages) {
        List<ScanRegion> regions = new ArrayList<>();
        for (Item item : items) {
            Element element = item.pair().value() != null && item.pair().value().boundingRegions() != null
                && !item.pair().value().boundingRegions().isEmpty() ? item.pair().value() : item.pair().key();
            for (BoundingRegion region : element.boundingRegions() == null ? List.<BoundingRegion>of()
                : element.boundingRegions()) {
                normaliseRegion(region, pages).ifPresent(regions::add);
            }
        }
        return regions;
    }

    private static Optional<ScanRegion> normaliseRegion(BoundingRegion region, Map<Integer, Page> pages) {
        Page page = region.pageNumber() == null ? null : pages.get(region.pageNumber());
        if (page == null || page.width() == null || page.height() == null || region.polygon() == null
            || region.polygon().isEmpty() || region.polygon().size() % 2 != 0) {
            return Optional.empty();
        }
        List<Double> polygon = new ArrayList<>();
        for (int i = 0; i < region.polygon().size(); i++) {
            double extent = i % 2 == 0 ? page.width() : page.height();
            polygon.add(Math.round(region.polygon().get(i) / extent * REGION_PRECISION) / REGION_PRECISION);
        }
        return Optional.of(new ScanRegion(region.pageNumber(), polygon));
    }

    private ExtractedField extract(ScanField field, FormLayout layout, Map<Integer, Page> pages) {
        for (Source source : field.getSources()) {
            Optional<Found> found = read(source, layout);
            if (found.isPresent()) {
                Found value = found.get();
                return new ExtractedField(field, value.label(), value.text(), value.confidence(), value.page(),
                                          outcomeFor(field, value), regionsOf(value.items(), pages));
            }
        }
        return field.getSources().stream()
            .map(source -> unansweredLabel(source, layout))
            .flatMap(Optional::stream)
            .findFirst()
            .map(item -> ExtractedField.missing(field, clean(item.label()), item.page()))
            .orElseGet(() -> ExtractedField.missing(field, null, null));
    }

    private FieldOutcome outcomeFor(ScanField field, Found found) {
        if (!field.applyTo(PCSCase.builder().build(), found.text())) {
            return FieldOutcome.UNREADABLE;
        }
        return found.needsChecking() || hasPersonWithoutFirstName(field, found.text()) || found.confidence() == null
            || found.confidence() < LOW_CONFIDENCE_THRESHOLD
            ? FieldOutcome.LOW_CONFIDENCE : FieldOutcome.EXTRACTED;
    }

    private static boolean hasPersonWithoutFirstName(ScanField field, String text) {
        return field == ScanField.CLAIMANT_NAME && ScanValueParser.partyNames(text).stream()
            .anyMatch(name -> name.firstName() == null && !ScanValueParser.looksLikeOrganisation(name.lastName()));
    }

    private Optional<Found> read(Source source, FormLayout layout) {
        return switch (source.kind()) {
            case VALUE -> readValue(source, layout, HAS_LETTER_OR_DIGIT);
            case MONEY -> readValue(source, layout, HAS_DIGIT);
            case DATE -> readDate(source, layout);
            case ADDRESS_BOXES -> readAddress(source, layout);
            case PARTIES -> readParties(source, layout);
            case SELECTION -> readSelection(source, layout);
            case TICKS -> readTicks(source, layout);
        };
    }

    private Optional<Found> readValue(Source source, FormLayout layout, Pattern realValue) {
        return best(source, layout, source.labels(), realValue)
            .map(item -> Found.of(item, item.value()));
    }

    private Optional<Found> readDate(Source source, FormLayout layout) {
        Optional<Found> whole = readValue(source, layout, HAS_DIGIT);
        if (whole.isPresent()) {
            return whole;
        }
        Optional<Item> day = best(source, layout, List.of("day"), HAS_DIGIT);
        Optional<Item> monthYear = best(source, layout, List.of("month year"), HAS_DIGIT);
        if (day.isEmpty() || monthYear.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Found(source.labels().getFirst(), day.get().value() + " " + monthYear.get().value(),
                                     minConfidence(day.get(), monthYear.get()), day.get().page(),
                                     List.of(day.get(), monthYear.get())));
    }

    private Optional<Found> readAddress(Source source, FormLayout layout) {
        Map<Box, Item> boxes = boxes(layout, source.form(), source.section());
        if (boxes.isEmpty()) {
            return Optional.empty();
        }
        String text = ScanValueParser.addressBoxes(
            value(boxes, Box.FIRST_LINE), value(boxes, Box.SECOND_LINE), value(boxes, Box.TOWN),
            value(boxes, Box.COUNTY), value(boxes, Box.POSTCODE));
        return Optional.of(new Found("Address", text, minConfidence(boxes.values()),
                                     boxes.values().iterator().next().page(),
                                     ScanValueParser.hasInvalidPostcodeBox(text)
                                         || ScanValueParser.hasBlankFirstLineBox(text),
                                     List.copyOf(boxes.values())));
    }

    private Optional<Found> readParties(Source source, FormLayout layout) {
        List<String> names = new ArrayList<>();
        List<Item> used = new ArrayList<>();
        String roleName = source.role().name().toLowerCase(Locale.UK);
        for (int block = 1; block <= PARTY_BLOCKS; block++) {
            Map<Box, Item> boxes = boxes(layout, source.form(), FormLayout.PARTY_SECTION.formatted(roleName, block));
            String first = value(boxes, Box.FIRST_NAME);
            String last = value(boxes, Box.LAST_NAME);
            if (!(first + last).isBlank()) {
                names.add(ScanValueParser.partyLine(first, last));
                used.addAll(List.of(boxes.get(Box.FIRST_NAME), boxes.get(Box.LAST_NAME)).stream()
                                .filter(Objects::nonNull).toList());
            }
        }
        if (names.isEmpty()) {
            return Optional.empty();
        }
        String label = source.role() == Role.CLAIMANT ? "Claimant name(s)" : "Defendant name(s)";
        return Optional.of(new Found(label, String.join("\n", names), minConfidence(used), used.getFirst().page(),
                                     used));
    }

    private Optional<Found> readSelection(Source source, FormLayout layout) {
        List<Item> options = layout.items().stream()
            .filter(item -> inScope(item, source))
            .filter(item -> isSelectionMark(item.value()))
            .toList();
        if (options.isEmpty()) {
            return Optional.empty();
        }
        List<Item> ticked = options.stream()
            .filter(item -> ScanValueParser.SELECTED.equals(item.value()))
            .toList();
        if (ticked.isEmpty()) {
            return Optional.empty();
        }
        String text = ticked.stream().map(item -> optionName(item.label()))
            .collect(Collectors.joining(", "));
        return Optional.of(new Found(clean(ticked.getFirst().label()), text, minConfidence(ticked),
                                     ticked.getFirst().page(), ticked));
    }

    private Optional<Found> readTicks(Source source, FormLayout layout) {
        Map<N5Ground, Item> ticked = new EnumMap<>(N5Ground.class);
        layout.items().stream()
            .filter(item -> item.form() == source.form() && ScanValueParser.SELECTED.equals(item.value()))
            .forEach(item -> Arrays.stream(N5Ground.values())
                .map(ground -> new ScoredGround(ground, labelScore(item.label(), ground.getLabels())))
                .filter(scored -> scored.score() >= MATCH_THRESHOLD)
                .max(Comparator.comparingDouble(ScoredGround::score))
                .ifPresent(scored -> ticked.merge(scored.ground(), item,
                    (kept, other) -> confidenceOf(kept) >= confidenceOf(other) ? kept : other)));
        if (ticked.isEmpty()) {
            return Optional.empty();
        }
        List<Item> items = List.copyOf(ticked.values());
        String names = ticked.keySet().stream().map(N5Ground::getDisplayName)
            .collect(Collectors.joining(GROUND_SEPARATOR));
        return Optional.of(new Found("Grounds for possession", names, minConfidence(items), items.getFirst().page(),
                                     items));
    }

    private static String optionName(String label) {
        return clean(label).split(" ")[0].toLowerCase(Locale.UK);
    }

    private static boolean isSelectionMark(String value) {
        return ScanValueParser.SELECTED.equals(value) || ScanValueParser.UNSELECTED.equals(value);
    }

    private Map<Box, Item> boxes(FormLayout layout, Form form, String section) {
        Map<Box, Item> boxes = new EnumMap<>(Box.class);
        for (Box box : Box.values()) {
            layout.items().stream()
                .filter(item -> item.form() == form && section.equals(item.section()) && item.value() != null)
                .filter(item -> labelScore(item.label(), box.getLabels()) >= MATCH_THRESHOLD)
                .max(Comparator.comparingDouble((Item item) -> labelScore(item.label(), box.getLabels())))
                .ifPresent(item -> boxes.put(box, item));
        }
        return boxes;
    }

    private Optional<Item> best(Source source, FormLayout layout, List<String> labels, Pattern realValue) {
        return layout.items().stream()
            .filter(item -> inScope(item, source))
            .filter(item -> item.value() != null && realValue.matcher(item.value()).find())
            .filter(item -> !isSelectionMark(item.value()))
            .map(item -> new Scored(item, labelScore(item.label(), labels)))
            .filter(scored -> scored.score() >= MATCH_THRESHOLD)
            .max(Comparator.comparingDouble(Scored::score)
                     .thenComparingDouble(scored -> confidenceOf(scored.item())))
            .map(Scored::item);
    }

    private Optional<Item> unansweredLabel(Source source, FormLayout layout) {
        if (source.labels().isEmpty()) {
            return Optional.empty();
        }
        return layout.items().stream()
            .filter(item -> inScope(item, source) && labelScore(item.label(), source.labels()) >= MATCH_THRESHOLD)
            .findFirst();
    }

    private static boolean inScope(Item item, Source source) {
        return item.form() == source.form()
            && (source.section() == null || source.section().equals(item.section()));
    }

    private static String value(Map<Box, Item> boxes, Box box) {
        Item item = boxes.get(box);
        return item == null ? "" : item.value();
    }

    private static Double minConfidence(Item... items) {
        return minConfidence(Arrays.asList(items));
    }

    private static Double minConfidence(Collection<Item> items) {
        return items.stream()
            .map(item -> item.pair().confidence())
            .map(confidence -> confidence == null ? Double.valueOf(0) : confidence)
            .min(Double::compare)
            .orElse(null);
    }

    private static double confidenceOf(Item item) {
        return item.pair().confidence() == null ? 0 : item.pair().confidence();
    }

    static double labelScore(String printedLabel, List<String> aliases) {
        String label = normalise(printedLabel);
        return aliases.stream()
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
        if (aliasTokens.size() > 1 && labelTokens.containsAll(aliasTokens)) {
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

    private static String clean(String text) {
        return text.replaceAll("\\s*\\R\\s*", " ").trim();
    }

    private record Scored(Item item, double score) {
    }

    private record ScoredGround(N5Ground ground, double score) {
    }

    private record Found(String label, String text, Double confidence, Integer page, boolean needsChecking,
                         List<Item> items) {

        Found(String label, String text, Double confidence, Integer page, List<Item> items) {
            this(label, text, confidence, page, false, items);
        }

        static Found of(Item item, String text) {
            return new Found(clean(item.label()), text, item.pair().confidence(), item.page(), List.of(item));
        }
    }
}
