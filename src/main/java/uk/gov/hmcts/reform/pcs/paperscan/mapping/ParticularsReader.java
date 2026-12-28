package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.BoundingRegion;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Cell;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Element;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.KeyValuePair;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Page;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.SelectionMark;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Span;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Word;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.AlternativesReading.ClaimantKind;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FormLayout.Item;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField.Box;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField.Source;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanFieldMapper.Found;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.WrittenTextReader.Written;

import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanFieldMapper.MATCH_THRESHOLD;

/**
 * Reads the answers of the N119's particulars of claim that are written or ticked under a question rather than in a
 * labelled box: the reasons, the steps taken to recover arrears, the notice, the information about the parties, the
 * underlessee or mortgagee, the claim in the alternative to possession, the arrears schedule that is attached, and
 * the parts of the Wales form that differ from the England one.
 */
final class ParticularsReader {

    private static final Pattern HAS_DIGIT = Pattern.compile("\\d");
    private static final Pattern HAS_LETTER_OR_DIGIT = Pattern.compile("[\\p{L}\\d]");
    private static final Pattern PLEASE_SPECIFY = Pattern.compile("(?i)^.*please\\s+specify\\)?[\\s:\\-]*");
    private static final Pattern WALES_TENANCY = Pattern.compile(
        "(?is)^\\s*3\\s*\\.?\\s*\\(a\\)\\s.*which began on\\s+(.*)$");
    private static final Pattern DATE_AND_TYPE = Pattern.compile("(?s)^(.*?)\\s*\\((.*)\\)\\s*\\.?\\s*$");
    private static final List<String> SERVED_LABELS = List.of(
        "was served on the defendant on", "on the defendant on", "was served on the defendants on");
    private static final Set<String> RENT_PERIODS = Set.of("week", "fortnight", "month", "other");
    private static final double MARK_ON_WORD = 0.5;
    private static final double MARK_OFF_WORD = 0.2;
    private static final String NOTICE_SECTION = "6";
    private static final String UNDERLESSEE_SECTION = "9.1";
    private static final List<String> NO_UNDERLESSEE = List.of("there is no underlessee or mortgagee");
    private static final List<String> HAS_UNDERLESSEE = List.of("give the name and address");
    private static final List<String> DEMOTION_CLAIM = List.of("demotion claim", "demotion of tenancy");
    private static final List<String> SUSPENSION_CLAIM = List.of("suspension claim",
                                                                  "an order suspending the right to buy");
    private static final String SECTION_11 = "11";
    private static final String SECTION_12 = "12";
    private static final String SECTION_13 = "13";
    private static final String SECTION_14 = "14";
    private static final Pattern EXPRESS_TERMS_HEADING = Pattern.compile("^\\s*13\\s*\\.");

    /**
     * The sections of the Housing Act the demotion and suspension claims can be made under.
     */
    private enum Act {
        SECTION_82A_2("section 82a 2 of the housing act 1985"),
        SECTION_6A_2("section 6a 2 of the housing act 1988"),
        SECTION_121A("section 121a of the housing act 1985");

        private final String label;

        Act(String label) {
            this.label = label;
        }
    }

    private ParticularsReader() {
    }

    /**
     * What was written under a question. The source's labels are the regular expression the printed heading starts
     * with, the words the form prints for it that Document Intelligence may merge with the writing (or an empty
     * string), and any other printed text under it.
     */
    static Optional<Found> written(Source source, FormLayout layout) {
        List<String> labels = source.labels();
        String printedHeading = labels.size() > 1 && !labels.get(1).isBlank() ? labels.get(1) : null;
        Set<String> printed = labels.stream().skip(2).map(ScanFieldMapper::normalise).collect(Collectors.toSet());
        return WrittenTextReader.read(layout, source.form(), Pattern.compile(labels.getFirst()), printedHeading,
                                      printed)
            .map(written -> new Found(ScanFieldMapper.clean(written.heading()), written.text(),
                                      ScanFieldMapper.minConfidence(written.items()), written.page(),
                                      written.items()));
    }

    /**
     * The notice question: which notice is ticked, with the words written beside "other", and the day it was served.
     */
    static Optional<Found> notice(Source source, FormLayout layout) {
        Map<Item, NoticeReading.Type> options = new LinkedHashMap<>();
        ScanFieldMapper.items(layout, source.form())
            .filter(item -> NOTICE_SECTION.equals(item.section()) && ScanFieldMapper.isSelectionMark(item.value()))
            .forEach(item -> bestOf(NoticeReading.Type.values(), NoticeReading.Type::getLabels, item.label())
                .ifPresent(type -> options.put(item, type)));
        List<Item> ticked = options.keySet().stream()
            .filter(item -> ScanValueParser.SELECTED.equals(item.value())).toList();

        Optional<Item> served = ScanFieldMapper.items(layout, source.form())
            .filter(item -> NOTICE_SECTION.equals(item.section()) && item.value() != null
                && !ScanFieldMapper.isSelectionMark(item.value()) && HAS_DIGIT.matcher(item.value()).find()
                && ScanFieldMapper.labelScore(item.label(), SERVED_LABELS) >= MATCH_THRESHOLD)
            .findFirst();
        Optional<LocalDate> date = served.flatMap(item -> ScanValueParser.date(item.value()));

        List<Item> used = new ArrayList<>(ticked);
        served.ifPresent(used::add);
        if (used.isEmpty()) {
            return Optional.empty();
        }
        NoticeReading.Type type = ticked.size() == 1 ? options.get(ticked.getFirst()) : null;
        String other = type == NoticeReading.Type.OTHER ? otherNotice(layout, source.form()) : null;
        NoticeReading reading = new NoticeReading(type, other, date.orElse(null));
        boolean needsChecking = ticked.size() != 1 || date.isEmpty()
            || type == NoticeReading.Type.OTHER && StringUtils.isBlank(other);
        Item first = used.getFirst();
        return Optional.of(new Found("The appropriate notice", reading.text(), ScanFieldMapper.minConfidence(used),
                                     first.page(), needsChecking, used));
    }

    /**
     * What was written beside "other - please specify": the text that follows those words in the paragraph that
     * holds the question's options, which is where Document Intelligence puts it.
     */
    private static String otherNotice(FormLayout layout, Form form) {
        return layout.lines().stream()
            .filter(line -> line.form() == form && NOTICE_SECTION.equals(line.section())
                && line.label().contains(ScanValueParser.SELECTED + " other"))
            .map(line -> PLEASE_SPECIFY.matcher(ScanFieldMapper.clean(line.label())).replaceFirst(""))
            .map(text -> text.contains(ScanValueParser.SELECTED) || text.contains(ScanValueParser.UNSELECTED)
                ? "" : text)
            .map(StringUtils::trimToNull)
            .filter(java.util.Objects::nonNull)
            .findFirst().orElse(null);
    }

    /**
     * The underlessee or mortgagee entitled to claim relief against forfeiture, which question 9.1 either denies or
     * names and gives the address of.
     */
    static Optional<Found> underlessee(Source source, FormLayout layout) {
        List<Item> options = ScanFieldMapper.items(layout, source.form())
            .filter(item -> UNDERLESSEE_SECTION.equals(item.section())
                && ScanFieldMapper.isSelectionMark(item.value()))
            .toList();
        List<Item> none = ticked(options, NO_UNDERLESSEE);
        List<Item> has = ticked(options, HAS_UNDERLESSEE);
        Optional<Item> name = ScanFieldMapper.best(
            new Source(ScanField.Kind.VALUE, source.form(), UNDERLESSEE_SECTION, null, List.of("name")), layout,
            List.of("name"), HAS_LETTER_OR_DIGIT);
        Map<Box, Item> boxes = ScanFieldMapper.boxes(layout, source.form(), UNDERLESSEE_SECTION);
        boolean addressWritten = Stream.of(Box.FIRST_LINE, Box.SECOND_LINE, Box.TOWN, Box.COUNTY, Box.POSTCODE)
            .anyMatch(box -> !ScanFieldMapper.value(boxes, box).isBlank());

        List<Item> used = new ArrayList<>(none);
        used.addAll(has);
        name.ifPresent(used::add);
        if (addressWritten) {
            used.addAll(boxes.values());
        }
        if (used.isEmpty()) {
            return Optional.empty();
        }
        boolean written = name.isPresent() || addressWritten;
        Boolean present = !has.isEmpty() || written && none.isEmpty() ? Boolean.TRUE
            : !none.isEmpty() && !written ? Boolean.FALSE : null;
        String address = addressWritten ? ScanValueParser.addressBoxes(
            ScanFieldMapper.value(boxes, Box.FIRST_LINE), ScanFieldMapper.value(boxes, Box.SECOND_LINE),
            ScanFieldMapper.value(boxes, Box.TOWN), ScanFieldMapper.value(boxes, Box.COUNTY),
            ScanValueParser.tidyPostcode(ScanFieldMapper.value(boxes, Box.POSTCODE))) : null;
        UnderlesseeReading reading = new UnderlesseeReading(present, name.map(Item::value).orElse(null), address);
        boolean needsChecking = present == null || !none.isEmpty() && written || none.size() + has.size() > 1
            || addressWritten && (ScanValueParser.hasInvalidPostcodeBox(address)
            || ScanValueParser.hasBlankFirstLineBox(address));
        return Optional.of(new Found("Underlessee or mortgagee", reading.text(), ScanFieldMapper.minConfidence(used),
                                     used.getFirst().page(), needsChecking, used));
    }

    /**
     * Whether the claim is also for a demotion of the tenancy or an order suspending the right to buy, as the N5
     * asks in 3.3 and 3.4 and the N119 in 10.2, 11 and 14, with the Housing Act section each is made under and the
     * kind of claimant that question 12 gives.
     */
    static Optional<Found> alternatives(Source source, FormLayout layout) {
        List<Item> used = new ArrayList<>();
        List<Boolean> demotion = new ArrayList<>();
        List<Boolean> suspension = new ArrayList<>();

        yesNo(layout, Form.N5, "claiming demotion of tenancy").ifPresent(read -> {
            demotion.add(read.answer());
            used.addAll(read.items());
        });
        yesNo(layout, Form.N5, "suspending the right to buy").ifPresent(read -> {
            suspension.add(read.answer());
            used.addAll(read.items());
        });
        yesNo(layout, source.form(), "make a demotion order").ifPresent(read -> {
            if (!read.answer()) {
                demotion.add(false);
                suspension.add(false);
            }
            used.addAll(read.items());
        });

        List<Item> section11 = options(layout, source.form(), SECTION_11);
        List<Item> section14 = options(layout, source.form(), SECTION_14);
        for (List<Item> section : List.of(section11, section14)) {
            List<Item> claims = ticked(section, DEMOTION_CLAIM);
            if (!claims.isEmpty()) {
                demotion.add(true);
                used.addAll(claims);
            }
            claims = ticked(section, SUSPENSION_CLAIM);
            if (!claims.isEmpty()) {
                suspension.add(true);
                used.addAll(claims);
            }
        }
        Map<Act, Item> acts = new EnumMap<>(Act.class);
        section11.stream().filter(item -> ScanValueParser.SELECTED.equals(item.value()))
            .forEach(item -> bestOf(Act.values(), act -> List.of(act.label), item.label())
                .ifPresent(act -> acts.putIfAbsent(act, item)));
        used.addAll(acts.values());

        List<Item> kinds = new ArrayList<>();
        Map<Item, ClaimantKind> kindOf = new LinkedHashMap<>();
        options(layout, source.form(), SECTION_12).forEach(item -> bestOf(ClaimantKind.values(),
                                                                          ClaimantKind::getLabels, item.label())
            .ifPresent(kind -> kindOf.put(item, kind)));
        kindOf.forEach((item, kind) -> {
            if (ScanValueParser.SELECTED.equals(item.value())) {
                kinds.add(item);
            }
        });
        used.addAll(kinds);
        if (used.isEmpty()) {
            return Optional.empty();
        }

        Boolean demotionClaimed = decided(demotion);
        Boolean suspensionClaimed = decided(suspension);
        boolean needsChecking = conflicting(demotion) || conflicting(suspension) || kinds.size() > 1;
        String demotionAct = null;
        String suspensionAct = null;
        if (!acts.isEmpty() && (Boolean.TRUE.equals(demotionClaimed) || Boolean.TRUE.equals(suspensionClaimed))) {
            Act[] chosen = acts.keySet().toArray(new Act[0]);
            boolean both = Boolean.TRUE.equals(demotionClaimed) && Boolean.TRUE.equals(suspensionClaimed);
            if (both) {
                demotionAct = acts.containsKey(Act.SECTION_82A_2) ? Act.SECTION_82A_2.name()
                    : acts.containsKey(Act.SECTION_6A_2) ? Act.SECTION_6A_2.name() : null;
                suspensionAct = acts.containsKey(Act.SECTION_121A) ? Act.SECTION_121A.name() : demotionAct;
                needsChecking |= chosen.length > 2 || demotionAct == null;
            } else if (chosen.length == 1 && (chosen[0] != Act.SECTION_121A
                || Boolean.TRUE.equals(suspensionClaimed))) {
                demotionAct = Boolean.TRUE.equals(demotionClaimed) ? chosen[0].name() : null;
                suspensionAct = Boolean.TRUE.equals(suspensionClaimed) ? chosen[0].name() : null;
            } else {
                needsChecking = true;
            }
        }
        ClaimantKind kind = kinds.size() == 1 ? kindOf.get(kinds.getFirst()) : null;
        AlternativesReading reading = new AlternativesReading(demotionClaimed, suspensionClaimed, demotionAct,
                                                              suspensionAct, kind);
        return Optional.of(new Found("Claim in the alternative to possession", reading.text(),
                                     ScanFieldMapper.minConfidence(used), used.getFirst().page(), needsChecking,
                                     List.copyOf(used)));
    }

    /**
     * Question 13, which a demotion claim answers: whether the statement of express terms was served and the details
     * written under it.
     */
    static Optional<Found> expressTerms(Source source, FormLayout layout) {
        List<Item> yesNo = options(layout, source.form(), SECTION_13);
        List<Item> yes = yesNo.stream().filter(item -> ScanValueParser.SELECTED.equals(item.value())
            && ScanFieldMapper.normalise(item.label()).startsWith("yes")).toList();
        List<Item> no = yesNo.stream().filter(item -> ScanValueParser.SELECTED.equals(item.value())
            && ScanFieldMapper.normalise(item.label()).equals("no")).toList();
        Optional<Written> details = WrittenTextReader.read(layout, source.form(), EXPRESS_TERMS_HEADING, null,
                                                           Set.of());
        List<Item> used = new ArrayList<>(yes);
        used.addAll(no);
        details.ifPresent(written -> used.addAll(written.items()));
        if (used.isEmpty()) {
            return Optional.empty();
        }
        Boolean served = yes.isEmpty() && no.isEmpty() ? null : !yes.isEmpty();
        String text = details.map(written -> ScanFieldMapper.clean(written.text())).orElse(null);
        ExpressTermsReading reading = new ExpressTermsReading(served, text);
        return Optional.of(new Found("Statement of express terms", reading.text(),
                                     ScanFieldMapper.minConfidence(used), used.getFirst().page(),
                                     !yes.isEmpty() && !no.isEmpty() || served == null, used));
    }

    /**
     * The schedule of rent arrears attached to the claim, read from its table.
     */
    static Optional<Found> schedule(FormLayout layout) {
        return ArrearsScheduleTable.find(layout.tables()).map(found -> scheduleFound(layout, found,
            "Schedule of rent arrears", found.reading().text(), found.needsChecking()));
    }

    /**
     * The total arrears, which is the balance after the last row of the attached schedule. A balance in credit is
     * shown as it was read and flagged to be checked, and is not pre-filled.
     */
    static Optional<Found> scheduleTotal(FormLayout layout) {
        return ArrearsScheduleTable.find(layout.tables())
            .filter(found -> found.reading().closingBalance().isPresent())
            .map(found -> {
                BigDecimal closing = found.reading().closingBalance().get();
                return scheduleFound(layout, found, "Balance, last row of the schedule of rent arrears",
                                     closing.toPlainString(), found.needsChecking() || closing.signum() < 0);
            });
    }

    private static Found scheduleFound(FormLayout layout, ArrearsScheduleTable.Found found, String label,
                                       String text, boolean needsChecking) {
        Stream<Cell> cells = Stream.concat(
            found.table().cells().stream()
                .filter(cell -> cell.rowIndex() != null && cell.rowIndex() > found.headerRow()),
            found.continuations().stream().flatMap(table -> table.cells().stream()));
        Double confidence = cells
            .map(Cell::spans).map(layout::spanConfidence)
            .filter(java.util.Objects::nonNull)
            .min(Double::compare).orElse(null);
        BoundingRegion region = found.table().boundingRegions().getFirst();
        List<BoundingRegion> regions = Stream.concat(
            found.table().boundingRegions().stream(),
            found.continuations().stream().flatMap(table -> table.boundingRegions().stream())).toList();
        Element element = new Element(text, regions);
        Item item = new Item(found.page(), 0, 0, layout.formOfPage(found.page()), null,
                             new KeyValuePair(element, element, confidence));
        boolean unsure = needsChecking || region.pageNumber() == null;
        return new Found(label, text, confidence, found.page(), unsure, List.of(item));
    }

    /**
     * The Wales form's question 3(a), which gives when the occupation contract began and, in brackets, what kind it
     * is. The type is returned as written.
     */
    static Optional<Found> walesTenancyType(Source source, FormLayout layout) {
        return walesTenancy(source, layout).map(tenancy -> {
            Matcher parts = DATE_AND_TYPE.matcher(tenancy.text());
            if (!parts.matches() || StringUtils.isBlank(parts.group(2))) {
                return Optional.<Found>empty();
            }
            String type = parts.group(2).replaceAll("\\s+", " ").trim();
            return Optional.of(new Found("3(a) occupation contract", type, tenancy.item().pair().confidence(),
                                         tenancy.item().page(), TenancyTypeReading.matchWales(type).isEmpty(),
                                         List.of(tenancy.item())));
        }).flatMap(Function.identity());
    }

    static Optional<Found> walesStartDate(Source source, FormLayout layout) {
        return walesTenancy(source, layout).map(tenancy -> {
            Matcher parts = DATE_AND_TYPE.matcher(tenancy.text());
            String date = parts.matches() ? parts.group(1) : tenancy.text();
            return ScanValueParser.date(date).map(read -> new Found("3(a) occupation contract began on",
                                                                    date.trim(), tenancy.item().pair().confidence(),
                                                                    tenancy.item().page(),
                                                                    List.of(tenancy.item())));
        }).flatMap(Function.identity());
    }

    private record WalesTenancy(Item item, String text) {
    }

    private static Optional<WalesTenancy> walesTenancy(Source source, FormLayout layout) {
        return layout.lines().stream()
            .filter(line -> line.form() == source.form())
            .map(line -> new WalesTenancy(line, tenancyText(line)))
            .filter(tenancy -> tenancy.text() != null)
            .findFirst();
    }

    private static String tenancyText(Item line) {
        Matcher matcher = WALES_TENANCY.matcher(ScanFieldMapper.clean(line.label()));
        return matcher.matches() ? matcher.group(1).trim() : null;
    }

    /**
     * How often the Wales form's rent is paid. The form prints "(week) (fortnight) (month) (other)" with one mark for
     * the whole label, so the option is the one that mark sits on. When it cannot be told which, the text read is
     * returned for the caseworker to decide.
     */
    static Optional<Found> walesRentPeriod(Source source, FormLayout layout) {
        Optional<Item> label = layout.lines().stream()
            .filter(line -> line.form() == source.form()
                && ScanFieldMapper.normalise(line.label()).contains("is payable each"))
            .findFirst();
        if (label.isEmpty()) {
            return Optional.empty();
        }
        Item paragraph = label.get();
        List<Span> spans = paragraph.pair().key().spans() == null ? List.of() : paragraph.pair().key().spans();
        Optional<Page> page = layout.pages().stream()
            .filter(candidate -> candidate.pageNumber() != null && candidate.pageNumber() == paragraph.page())
            .findFirst();
        List<SelectionMark> marks = page.map(candidate -> selectedMarks(candidate, spans)).orElse(List.of());
        if (marks.isEmpty()) {
            return Optional.empty();
        }
        String text = ScanFieldMapper.clean(paragraph.label());
        Optional<String> period = marks.size() == 1 ? periodUnder(page.get(), spans, marks.getFirst())
            : Optional.empty();
        return Optional.of(new Found("(b) payable each", period.orElse(text), paragraph.pair().confidence(),
                                     paragraph.page(), period.isEmpty(), List.of(paragraph)));
    }

    private static List<SelectionMark> selectedMarks(Page page, List<Span> spans) {
        if (page.selectionMarks() == null) {
            return List.of();
        }
        return page.selectionMarks().stream()
            .filter(mark -> "selected".equals(mark.state()) && mark.span() != null && mark.span().offset() != null
                && (mark.confidence() == null || mark.confidence() >= FormLayout.MIN_SELECTION_CONFIDENCE)
                && inside(mark.span().offset(), spans) && mark.polygon() != null && !mark.polygon().isEmpty())
            .toList();
    }

    private static boolean inside(int offset, List<Span> spans) {
        return spans.stream().anyMatch(span -> span.offset() != null && span.length() != null
            && offset >= span.offset() && offset < span.offset() + span.length());
    }

    /**
     * The option whose word the mark is drawn over: the one word of the label that the mark covers, with no other
     * word covered.
     */
    private static Optional<String> periodUnder(Page page, List<Span> spans, SelectionMark mark) {
        if (page.words() == null) {
            return Optional.empty();
        }
        Map<String, Double> covered = new LinkedHashMap<>();
        for (Word word : page.words()) {
            String option = word.content() == null ? "" : ScanFieldMapper.normalise(word.content());
            if (RENT_PERIODS.contains(option) && word.span() != null && word.span().offset() != null
                && inside(word.span().offset(), spans) && word.polygon() != null && !word.polygon().isEmpty()) {
                covered.merge(option, overlap(mark.polygon(), word.polygon()), Math::max);
            }
        }
        List<String> on = covered.entrySet().stream().filter(entry -> entry.getValue() >= MARK_ON_WORD)
            .map(Map.Entry::getKey).toList();
        boolean others = covered.entrySet().stream()
            .anyMatch(entry -> entry.getValue() > MARK_OFF_WORD && entry.getValue() < MARK_ON_WORD);
        return on.size() == 1 && !others ? Optional.of(on.getFirst()) : Optional.empty();
    }

    /**
     * How much of the word the mark covers, from 0 to 1, from the bounding boxes of their polygons.
     */
    private static double overlap(List<Double> mark, List<Double> word) {
        double[] markBox = box(mark);
        double[] wordBox = box(word);
        double width = Math.min(markBox[2], wordBox[2]) - Math.max(markBox[0], wordBox[0]);
        double height = Math.min(markBox[3], wordBox[3]) - Math.max(markBox[1], wordBox[1]);
        double area = (wordBox[2] - wordBox[0]) * (wordBox[3] - wordBox[1]);
        return width <= 0 || height <= 0 || area <= 0 ? 0 : width * height / area;
    }

    private static double[] box(List<Double> polygon) {
        double[] box = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (int i = 0; i + 1 < polygon.size(); i += 2) {
            box[0] = Math.min(box[0], polygon.get(i));
            box[1] = Math.min(box[1], polygon.get(i + 1));
            box[2] = Math.max(box[2], polygon.get(i));
            box[3] = Math.max(box[3], polygon.get(i + 1));
        }
        return box;
    }

    private static List<Item> options(FormLayout layout, Form form, String section) {
        return ScanFieldMapper.items(layout, form)
            .filter(item -> section.equals(item.section()) && ScanFieldMapper.isSelectionMark(item.value()))
            .toList();
    }

    private static List<Item> ticked(List<Item> options, List<String> labels) {
        return options.stream()
            .filter(item -> ScanValueParser.SELECTED.equals(item.value())
                && ScanFieldMapper.labelScore(item.label(), labels) >= MATCH_THRESHOLD)
            .toList();
    }

    private static <T> Optional<T> bestOf(T[] values, Function<T, Collection<String>> labels, String label) {
        return Stream.of(values)
            .map(value -> Map.entry(value, ScanFieldMapper.labelScore(label, List.copyOf(labels.apply(value)))))
            .filter(scored -> scored.getValue() >= MATCH_THRESHOLD)
            .max(Comparator.comparingDouble(Map.Entry::getValue))
            .map(Map.Entry::getKey);
    }

    private record YesNo(boolean answer, List<Item> items) {
    }

    /**
     * The yes or no ticked under the question whose paragraph has the words, when exactly one is.
     */
    private static Optional<YesNo> yesNo(FormLayout layout, Form form, String heading) {
        Optional<Item> question = layout.lines().stream()
            .filter(line -> line.form() == form && line.section() != null
                && ScanFieldMapper.normalise(line.label()).contains(heading))
            .findFirst();
        if (question.isEmpty()) {
            return Optional.empty();
        }
        List<Item> ticked = ScanFieldMapper.items(layout, form)
            .filter(item -> question.get().section().equals(item.section()) && item.page() == question.get().page()
                && ScanValueParser.SELECTED.equals(item.value()))
            .filter(item -> Set.of("yes", "no").contains(ScanFieldMapper.normalise(item.label())))
            .toList();
        if (ticked.size() != 1) {
            return Optional.empty();
        }
        return Optional.of(new YesNo("yes".equals(ScanFieldMapper.normalise(ticked.getFirst().label())), ticked));
    }

    private static Boolean decided(List<Boolean> answers) {
        return answers.contains(true) ? Boolean.TRUE : answers.contains(false) ? Boolean.FALSE : null;
    }

    private static boolean conflicting(List<Boolean> answers) {
        return answers.contains(true) && answers.contains(false);
    }

}
