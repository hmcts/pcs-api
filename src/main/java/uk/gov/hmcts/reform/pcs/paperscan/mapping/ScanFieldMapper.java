package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.HelpWithFeesReference;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.BoundingRegion;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Element;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.KeyValuePair;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.Page;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FormLayout.Item;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField.Box;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField.Role;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField.Source;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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
    private static final double EXPLANATION_LINE = 0.04;
    private static final double GENERIC_ALIAS_SCORE = 0.9;
    private static final double FUZZY_MIN_SIMILARITY = 0.8;
    private static final int PARTY_BLOCKS = 3;
    private static final Pattern OPTIONAL_PLURAL = Pattern.compile("\\(s\\)");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^a-z0-9]+");
    private static final Pattern HAS_DIGIT = Pattern.compile("\\d");
    private static final Pattern HAS_LETTER_OR_DIGIT = Pattern.compile("[\\p{L}\\d]");
    private static final Pattern HWF_REFERENCE = Pattern.compile(
        "HWF-?[A-Z0-9]{3}-?[A-Z0-9]{3}", Pattern.CASE_INSENSITIVE);
    private static final Pattern PRINTED_QUESTION_NUMBER = Pattern.compile("^\\s*\\d{1,2}\\s*\\.\\s*");
    private static final Pattern NEXT_QUESTION = Pattern.compile("^\\s*\\d{1,2}\\s*\\.");
    private static final Pattern REAL_REFERENCE = Pattern.compile(
        "^(?!\\s*PBA\\s*$)[\\s\\S]*[\\p{L}\\d]", Pattern.CASE_INSENSITIVE);
    private static final List<String> REFERENCE_LABELS = List.of("reference number");
    private static final List<String> DX_LABELS = List.of("dx number");
    private static final List<String> EMAIL_LABELS = List.of("email", "email address");
    private static final List<String> PHONE_LABELS = List.of("phone number", "telephone number");
    private static final double SAME_LINE = 0.04;
    private static final List<Box> ADDRESS_BOXES = List.of(
        Box.FIRST_LINE, Box.SECOND_LINE, Box.TOWN, Box.COUNTY, Box.POSTCODE);
    private static final List<String> FEE_ACCOUNT_LABELS = List.of(
        "your account number", "pba account number", "fee account number", "pba");
    private static final List<String> FEE_REFERENCE_LABELS = List.of("your reference if applicable");
    private static final List<String> POSITION_LABELS = List.of(
        "If signing on behalf of firm or company, give position or office held", "position or office held");
    private static final List<String> FIRM_LABELS = List.of(
        "Name of claimant's legal representative's firm", "name of firm");
    private static final List<String> SIGNING_LABELS = Stream.of(
        List.of("date", "date signed", "day", "month", "year", "full name"), POSITION_LABELS, FIRM_LABELS)
        .flatMap(List::stream).toList();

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
                                          outcomeFor(field, value),
                                          regionsOf(withBoxes(outline(source, layout), value.items()), pages));
            }
        }
        List<Item> boxes = field.getSources().stream()
            .flatMap(source -> outline(source, layout).stream())
            .toList();
        return field.getSources().stream()
            .map(source -> unansweredLabel(source, layout))
            .flatMap(Optional::stream)
            .findFirst()
            .map(item -> ExtractedField.missing(field, clean(item.label()), item.page(), regionsOf(boxes, pages)))
            .orElseGet(() -> ExtractedField.missing(field, null, boxes.isEmpty() ? null : boxes.getFirst().page(),
                                                    regionsOf(boxes, pages)));
    }

    private static List<Item> withBoxes(List<Item> boxes, List<Item> read) {
        Set<Item> all = new LinkedHashSet<>(boxes);
        all.addAll(read);
        return List.copyOf(all);
    }

    private FieldOutcome outcomeFor(ScanField field, Found found) {
        if (!field.applyTo(PCSCase.builder().build(), found.text())) {
            return FieldOutcome.UNREADABLE;
        }
        return found.needsChecking() || hasPersonWithoutFirstName(field, found.text()) || found.confidence() == null
            || field == ScanField.GROUND_REASONS && !GroundReasonsReading.isSplit(found.text())
            || found.confidence() < LOW_CONFIDENCE_THRESHOLD
            ? FieldOutcome.LOW_CONFIDENCE : FieldOutcome.EXTRACTED;
    }

    private static boolean hasPersonWithoutFirstName(ScanField field, String text) {
        return field == ScanField.CLAIMANT_NAME && ScanValueParser.partyNames(text).stream().anyMatch(name -> {
            String first = StringUtils.trimToNull(name.firstName());
            String last = StringUtils.trimToNull(name.lastName());
            boolean organisation = first == null && ScanValueParser.looksLikeOrganisation(last)
                || last == null && ScanValueParser.looksLikeOrganisation(first);
            return !organisation && (first == null || last == null);
        });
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
            case FEE_REASON -> readFeeReason(source, layout);
            case FEE_METHOD -> readFeeMethod(source, layout);
            case FEE_ACCOUNT -> readFeeAccount(source, layout);
            case STATEMENT_OF_TRUTH -> readStatementOfTruth(source, layout);
            case PARTY_ADDRESSES -> readPartyAddresses(source, layout);
            case CONTACT -> readContact(source, layout);
            case TENANCY_TYPE -> readTenancyType(source, layout);
            case RESIDENTIAL -> readResidential(source, layout);
            case YES_NO -> readYesNo(source, layout);
            case FREE_TEXT -> readFreeText(source, layout);
            case WRITTEN -> ParticularsReader.written(source, layout);
            case NOTICE -> ParticularsReader.notice(source, layout);
            case UNDERLESSEE -> ParticularsReader.underlessee(source, layout);
            case ALTERNATIVES -> ParticularsReader.alternatives(source, layout);
            case EXPRESS_TERMS -> ParticularsReader.expressTerms(source, layout);
            case SCHEDULE -> ParticularsReader.schedule(layout);
            case SCHEDULE_TOTAL -> ParticularsReader.scheduleTotal(layout);
            case WALES_TENANCY_TYPE -> ParticularsReader.walesTenancyType(source, layout);
            case WALES_START_DATE -> ParticularsReader.walesStartDate(source, layout);
            case WALES_RENT_PERIOD -> ParticularsReader.walesRentPeriod(source, layout);
        };
    }

    /**
     * Every box a field is read from, ticked or not, so that the field is placed on its page even when nothing is
     * ticked. Fields that are not read from boxes have none.
     */
    private List<Item> outline(Source source, FormLayout layout) {
        return switch (source.kind()) {
            case TICKS -> boxesOf(layout, source.form(), N5Ground.values(), N5Ground::getLabels).keySet().stream()
                .toList();
            case FEE_REASON -> {
                List<Item> boxes = new ArrayList<>(boxesOf(layout, source.form(), N5FeeReason.values(),
                                                           N5FeeReason::getLabels).keySet());
                boxes.addAll(items(layout, source.form())
                                 .filter(item -> isSelectionMark(item.value())
                                     && labelScore(item.label(), List.of(N5FeeReason.PARENT_LABEL))
                                     >= MATCH_THRESHOLD).toList());
                yield boxes;
            }
            case FEE_METHOD -> List.copyOf(boxesOf(layout, source.form(), N5PaymentMethod.values(),
                                                   N5PaymentMethod::getLabels).keySet());
            case FEE_ACCOUNT -> items(layout, source.form())
                .filter(item -> labelScore(item.label(), FEE_ACCOUNT_LABELS) >= MATCH_THRESHOLD
                    || labelScore(item.label(), FEE_REFERENCE_LABELS) >= MATCH_THRESHOLD)
                .toList();
            case STATEMENT_OF_TRUTH -> statementOfTruthBoxes(layout, source.form());
            case PARTY_ADDRESSES -> partyAddressBoxes(layout, source);
            case CONTACT -> contactBoxes(layout, source.form());
            case RESIDENTIAL -> items(layout, source.form())
                .filter(item -> isSelectionMark(item.value()) && residentialOption(item) != null)
                .toList();
            default -> List.of();
        };
    }

    static Stream<Item> items(FormLayout layout, Form form) {
        return layout.items().stream().filter(item -> item.form() == form);
    }

    /**
     * The selection boxes that are printed with one of the options, each paired with the option whose labels it
     * matches best, in reading order.
     */
    private static <T> Map<Item, T> boxesOf(FormLayout layout, Form form, T[] options,
                                            Function<T, List<String>> labels) {
        Map<Item, T> boxes = new LinkedHashMap<>();
        items(layout, form)
            .filter(item -> isSelectionMark(item.value()))
            .forEach(item -> Arrays.stream(options)
                .map(option -> new ScoredOption<>(option, labelScore(item.label(), labels.apply(option))))
                .filter(scored -> scored.score() >= MATCH_THRESHOLD)
                .max(Comparator.comparingDouble(ScoredOption::score))
                .ifPresent(scored -> boxes.put(item, scored.option())));
        return boxes;
    }

    private Optional<Found> readFeeReason(Source source, FormLayout layout) {
        Map<Item, N5FeeReason> boxes = boxesOf(layout, source.form(), N5FeeReason.values(), N5FeeReason::getLabels);
        List<Map.Entry<Item, N5FeeReason>> ticked = boxes.entrySet().stream()
            .filter(box -> ScanValueParser.SELECTED.equals(box.getKey().value()))
            .toList();
        if (ticked.isEmpty()) {
            return Optional.empty();
        }
        Item box = ticked.getFirst().getKey();
        N5FeeReason reason = ticked.getFirst().getValue();
        List<Item> used = new ArrayList<>(List.of(box));
        String detail = null;
        if (reason == N5FeeReason.HWF_ONLINE) {
            Optional<Item> reference = items(layout, source.form())
                .filter(item -> item.page() == box.page() && HWF_REFERENCE.matcher(hwfText(item)).find())
                .findFirst();
            detail = reference.map(item -> HelpWithFeesReference.canonicalReference(
                firstMatch(HWF_REFERENCE, hwfText(item)))).orElse(null);
            reference.ifPresent(used::add);
        } else if (reason == N5FeeReason.OTHER) {
            List<Item> explanation = otherExplanation(layout, source.form(), box);
            detail = explanation.isEmpty() ? null : clean(explanation.stream()
                .map(Item::value).collect(Collectors.joining(" ")));
            used.addAll(explanation);
        }
        return Optional.of(new Found(clean(box.label()), reason.text(detail), minConfidence(used), box.page(),
                                     ticked.size() > 1, used));
    }

    /**
     * What the claimant wrote to explain why payment is not included: the value of a pair read for the "Other"
     * label, else the text printed after the box on its page, beside it or below it, up to the next option.
     */
    private static List<Item> otherExplanation(FormLayout layout, Form form, Item box) {
        List<Item> labelled = items(layout, form)
            .filter(item -> item.page() == box.page() && item.value() != null && !isSelectionMark(item.value())
                && labelScore(item.label(), N5FeeReason.OTHER.getLabels()) >= MATCH_THRESHOLD)
            .toList();
        if (!labelled.isEmpty()) {
            return List.of(labelled.getFirst());
        }
        double stop = items(layout, form)
            .filter(item -> item.page() == box.page() && isSelectionMark(item.value()) && !item.equals(box)
                && item.top() > box.top() + EXPLANATION_LINE)
            .mapToDouble(item -> item.top() - EXPLANATION_LINE)
            .min().orElse(Double.MAX_VALUE);
        Set<String> printed = items(layout, form)
            .filter(item -> item.page() == box.page())
            .map(item -> normalise(item.label()))
            .collect(Collectors.toSet());
        Set<String> optionLabels = items(layout, form)
            .filter(item -> item.page() == box.page() && isSelectionMark(item.value()))
            .map(item -> normalise(item.label()))
            .filter(StringUtils::isNotBlank)
            .collect(Collectors.toSet());
        return layout.lines().stream()
            .filter(line -> line.page() == box.page() && line.form() == form
                && line.top() >= box.top() - EXPLANATION_LINE && line.top() < stop)
            .filter(line -> !isSelectionMark(line.value()) && StringUtils.isNotBlank(line.value())
                && labelScore(line.label(), N5FeeReason.OTHER.getLabels()) < MATCH_THRESHOLD
                && !printed.contains(normalise(line.label()))
                && !hasPrintedOption(line.value(), optionLabels))
            .map(line -> new Item(line.page(), line.top(), line.left(), line.form(), null,
                                  new KeyValuePair(line.pair().key(), line.pair().value(), box.pair().confidence())))
            .toList();
    }

    private static boolean hasPrintedOption(String text, Set<String> optionLabels) {
        if (text.contains(ScanValueParser.SELECTED) || text.contains(ScanValueParser.UNSELECTED)) {
            return true;
        }
        String normalised = normalise(text);
        return optionLabels.stream().anyMatch(normalised::contains);
    }

    private Optional<Found> readFeeMethod(Source source, FormLayout layout) {
        List<Map.Entry<Item, N5PaymentMethod>> ticked = boxesOf(layout, source.form(), N5PaymentMethod.values(),
                                                                N5PaymentMethod::getLabels).entrySet().stream()
            .filter(box -> ScanValueParser.SELECTED.equals(box.getKey().value()))
            .toList();
        if (ticked.isEmpty()) {
            return Optional.empty();
        }
        // The card payment is the heading of the phone and email options beneath it, and ticked with one of them
        List<Map.Entry<Item, N5PaymentMethod>> others = ticked.stream()
            .filter(box -> box.getValue() != N5PaymentMethod.CARD).toList();
        boolean cardWithItsOption = others.size() == ticked.size() - 1 && !others.isEmpty() && others.stream()
            .allMatch(box -> box.getValue() == N5PaymentMethod.PHONE || box.getValue() == N5PaymentMethod.EMAIL);
        List<Map.Entry<Item, N5PaymentMethod>> chosen = cardWithItsOption ? others : ticked;
        Item box = chosen.getFirst().getKey();
        return Optional.of(new Found(clean(box.label()), chosen.getFirst().getValue().getDisplayName(),
                                     box.pair().confidence(), box.page(), chosen.size() > 1, List.of(box)));
    }

    private Optional<Found> readFeeAccount(Source source, FormLayout layout) {
        Optional<Item> account = best(source, layout, FEE_ACCOUNT_LABELS, HAS_DIGIT);
        Optional<Item> reference = best(source, layout, FEE_REFERENCE_LABELS, REAL_REFERENCE);
        if (account.isEmpty() && reference.isEmpty()) {
            return Optional.empty();
        }
        List<Item> used = Stream.of(account, reference).flatMap(Optional::stream).toList();
        String text = new FeeAccountReading(account.map(item -> FeeAccountReading.accountNumber(item.value()))
                                                .orElse(null),
                                            reference.map(Item::value).orElse(null)).text();
        return Optional.of(new Found("Fee account number and reference", text, minConfidence(used),
                                     used.getFirst().page(), used));
    }

    /**
     * The boxes of the statement of truth: the two statements, who signed, and the date, name, firm and position
     * boxes beneath them. They are all on the page of the statements.
     */
    private List<Item> statementOfTruthBoxes(FormLayout layout, Form form) {
        Map<Item, N5Statement> statements = statementBoxes(layout, form);
        if (statements.isEmpty()) {
            return List.of();
        }
        int page = statements.keySet().iterator().next().page();
        List<Item> boxes = new ArrayList<>(statements.keySet());
        boxes.addAll(signerBoxes(layout, form, page).keySet());
        boxes.addAll(items(layout, form)
                         .filter(item -> item.page() == page && !isSelectionMark(item.value()))
                         .filter(item -> labelScore(item.label(), SIGNING_LABELS) >= MATCH_THRESHOLD)
                         .toList());
        return boxes;
    }

    private static Map<Item, N5Statement> statementBoxes(FormLayout layout, Form form) {
        Map<Item, N5Statement> boxes = new LinkedHashMap<>();
        boxesOf(layout, form, N5Statement.values(), N5Statement::getLabels).forEach((item, statement) -> {
            boolean authorised = normalise(item.label()).contains("authorised");
            boxes.put(item, authorised ? N5Statement.AGREED : statement);
        });
        return boxes;
    }

    private static Map<Item, N5Signer> signerBoxes(FormLayout layout, Form form, int page) {
        Map<Item, N5Signer> boxes = new LinkedHashMap<>();
        boxesOf(layout, form, N5Signer.values(), N5Signer::getLabels).forEach((item, signer) -> {
            if (item.page() == page) {
                boxes.put(item, signer);
            }
        });
        return boxes;
    }

    /**
     * The statement of truth of the claim form, cross-checked with the one on the last page of the N119. The claim
     * form's wins, the N119's fills what it left out, and a disagreement between them is for the caseworker to check.
     */
    private Optional<Found> readStatementOfTruth(Source source, FormLayout layout) {
        Optional<SignedStatement> claimForm = signedStatement(layout, source.form());
        Optional<SignedStatement> particulars = source.form() == Form.N5 ? signedStatement(layout, Form.N119)
            : Optional.empty();
        if (claimForm.isEmpty() || particulars.isEmpty()) {
            return claimForm.or(() -> particulars).map(ScanFieldMapper::found);
        }
        StatementOfTruthReading first = claimForm.get().reading();
        StatementOfTruthReading second = particulars.get().reading();
        StatementOfTruthReading merged = new StatementOfTruthReading(
            first.statement() != null ? first.statement() : second.statement(),
            first.signer() != null ? first.signer() : second.signer(),
            first.fullName() != null ? first.fullName() : second.fullName(),
            first.position() != null ? first.position() : second.position(),
            first.firmName() != null ? first.firmName() : second.firmName(),
            first.dateSigned() != null ? first.dateSigned() : second.dateSigned());
        List<Item> used = new ArrayList<>(claimForm.get().used());
        boolean filled = !merged.equals(first);
        if (filled) {
            used.addAll(particulars.get().used());
        }
        boolean needsChecking = claimForm.get().needsChecking() || disagree(first, second)
            || filled && particulars.get().needsChecking();
        return Optional.of(new Found("Statement of truth", merged.text(), minConfidence(used),
                                     claimForm.get().page(), needsChecking, used));
    }

    private static boolean disagree(StatementOfTruthReading first, StatementOfTruthReading second) {
        return differ(first.statement(), second.statement()) || differ(first.signer(), second.signer())
            || differ(first.dateSigned(), second.dateSigned())
            || first.fullName() != null && second.fullName() != null
            && !normalise(first.fullName()).equals(normalise(second.fullName()));
    }

    private static boolean differ(Object first, Object second) {
        return first != null && second != null && !first.equals(second);
    }

    private static Found found(SignedStatement statement) {
        return new Found("Statement of truth", statement.reading().text(), minConfidence(statement.used()),
                         statement.page(), statement.needsChecking(), statement.used());
    }

    private record SignedStatement(StatementOfTruthReading reading, List<Item> used, int page,
                                   boolean needsChecking) {
    }

    private Optional<SignedStatement> signedStatement(FormLayout layout, Form form) {
        Map<Item, N5Statement> statements = statementBoxes(layout, form);
        if (statements.isEmpty()) {
            return Optional.empty();
        }
        int page = statements.keySet().iterator().next().page();
        List<Item> ticked = new ArrayList<>();
        List<Item> tickedStatements = statements.keySet().stream()
            .filter(item -> ScanValueParser.SELECTED.equals(item.value())).toList();
        Map<Item, N5Signer> signers = signerBoxes(layout, form, page);
        List<Item> tickedSigners = signers.keySet().stream()
            .filter(item -> ScanValueParser.SELECTED.equals(item.value())).toList();
        ticked.addAll(tickedStatements);
        ticked.addAll(tickedSigners);

        Optional<Item> name = signing(layout, form, page, List.of("full name"), HAS_LETTER_OR_DIGIT);
        Optional<Item> position = signing(layout, form, page, POSITION_LABELS, HAS_LETTER_OR_DIGIT);
        Optional<Item> firm = signing(layout, form, page, FIRM_LABELS, HAS_LETTER_OR_DIGIT);
        N5Signer signer = tickedSigners.isEmpty() ? null : signers.get(tickedSigners.getFirst());
        boolean nameInFirmBox = name.isEmpty() && firm.isPresent() && signer != null
            && signer != N5Signer.LEGAL_REPRESENTATIVE
            && ScanValueParser.looksLikePersonName(firm.get().value());
        if (nameInFirmBox) {
            name = firm;
            firm = Optional.empty();
        }
        Optional<DateRead> date = signedDate(layout, form, page);
        List<Item> used = new ArrayList<>(ticked);
        Stream.of(name, position, firm).flatMap(Optional::stream).forEach(used::add);
        date.ifPresent(read -> used.addAll(read.items()));
        if (used.isEmpty()) {
            return Optional.empty();
        }

        StatementOfTruthReading reading = new StatementOfTruthReading(
            tickedStatements.isEmpty() ? null : statements.get(tickedStatements.getFirst()), signer,
            name.map(Item::value).orElse(null), position.map(Item::value).orElse(null),
            firm.map(Item::value).orElse(null), date.map(DateRead::date).orElse(null));
        return Optional.of(new SignedStatement(reading, used, page,
                                               tickedStatements.size() > 1 || tickedSigners.size() > 1));
    }

    private Optional<Item> signing(FormLayout layout, Form form, int page, List<String> labels, Pattern realValue) {
        return items(layout, form)
            .filter(item -> item.page() == page && item.value() != null && !isSelectionMark(item.value())
                && !PrintedText.isPrinted(item.value()) && realValue.matcher(item.value()).find())
            .map(item -> new Scored(item, labelScore(item.label(), labels)))
            .filter(scored -> scored.score() >= MATCH_THRESHOLD)
            .max(Comparator.comparingDouble(Scored::score))
            .map(Scored::item);
    }

    private Optional<DateRead> signedDate(FormLayout layout, Form form, int page) {
        Optional<Item> whole = signing(layout, form, page, List.of("date", "date signed"), HAS_DIGIT);
        if (whole.isPresent()) {
            return ScanValueParser.date(whole.get().value())
                .map(date -> new DateRead(date, List.of(whole.get())));
        }
        Optional<Item> day = signing(layout, form, page, List.of("day"), HAS_DIGIT);
        Optional<Item> month = signing(layout, form, page, List.of("month"), HAS_DIGIT);
        Optional<Item> year = signing(layout, form, page, List.of("year"), HAS_DIGIT);
        if (day.isEmpty() || month.isEmpty() || year.isEmpty()) {
            return Optional.empty();
        }
        return ScanValueParser.date(day.get().value() + "/" + month.get().value() + "/" + year.get().value())
            .map(date -> new DateRead(date, List.of(day.get(), month.get(), year.get())));
    }

    private static String firstMatch(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group() : text;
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
            value(boxes, Box.COUNTY), ScanValueParser.tidyPostcode(value(boxes, Box.POSTCODE)));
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
                Stream.of(boxes.get(Box.FIRST_NAME), boxes.get(Box.LAST_NAME)).filter(Objects::nonNull)
                    .forEach(used::add);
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
        List<Item> used = new ArrayList<>(ticked);
        if (ticked.size() == 1 && "other".equals(text)) {
            List<Item> written = otherWriting(layout, source, ticked.getFirst());
            if (!written.isEmpty()) {
                text = "other: " + written.stream().map(Item::value).collect(Collectors.joining(" "));
                used.addAll(written);
            }
        }
        return Optional.of(new Found(clean(ticked.getFirst().label()), text, minConfidence(used),
                                     ticked.getFirst().page(), used));
    }

    /**
     * What was written beside or below a ticked "other - please specify" option: the text of the section after the
     * option, other than the printed options.
     */
    private static List<Item> otherWriting(FormLayout layout, Source source, Item option) {
        return layout.lines().stream()
            .filter(line -> inScope(line, source) && line.page() == option.page()
                && line.top() >= option.top() - SAME_LINE)
            .filter(line -> line.value() != null && !hasPrintedOption(line.value(), Set.of())
                && !PrintedText.isPrinted(line.value())
                && labelScore(line.label(), List.of("other please specify", "please specify")) < MATCH_THRESHOLD)
            .toList();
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

    private static String hwfText(Item item) {
        return StringUtils.deleteWhitespace(Objects.toString(item.value(), "") + " " + item.label());
    }

    private static List<Item> partyAddressBoxes(FormLayout layout, Source source) {
        String roleName = source.role().name().toLowerCase(Locale.UK);
        List<Item> boxes = new ArrayList<>();
        for (int block = 1; block <= PARTY_BLOCKS; block++) {
            String section = FormLayout.PARTY_SECTION.formatted(roleName, block);
            for (Box box : ADDRESS_BOXES) {
                items(layout, source.form())
                    .filter(item -> section.equals(item.section())
                        && labelScore(item.label(), box.getLabels()) >= MATCH_THRESHOLD)
                    .max(Comparator.comparingDouble((Item item) -> labelScore(item.label(), box.getLabels())))
                    .ifPresent(boxes::add);
            }
        }
        return boxes;
    }

    private Optional<Found> readPartyAddresses(Source source, FormLayout layout) {
        String roleName = source.role().name().toLowerCase(Locale.UK);
        List<String> lines = new ArrayList<>();
        List<Item> used = new ArrayList<>();
        boolean needsChecking = false;
        int named = 0;
        for (int block = 1; block <= PARTY_BLOCKS; block++) {
            Map<Box, Item> boxes = boxes(layout, source.form(), FormLayout.PARTY_SECTION.formatted(roleName, block));
            if ((value(boxes, Box.FIRST_NAME) + value(boxes, Box.LAST_NAME)).isBlank()) {
                continue;
            }
            named++;
            Map<Box, Item> address = new EnumMap<>(Box.class);
            ADDRESS_BOXES.stream().filter(boxes::containsKey).forEach(box -> address.put(box, boxes.get(box)));
            if (address.isEmpty()) {
                continue;
            }
            String text = ScanValueParser.addressBoxes(
                value(address, Box.FIRST_LINE), value(address, Box.SECOND_LINE), value(address, Box.TOWN),
                value(address, Box.COUNTY), ScanValueParser.tidyPostcode(value(address, Box.POSTCODE)));
            lines.add(ScanValueParser.partyAddressLine(named, text));
            used.addAll(address.values());
            needsChecking |= ScanValueParser.hasInvalidPostcodeBox(text) || ScanValueParser.hasBlankFirstLineBox(text);
        }
        if (lines.isEmpty()) {
            return Optional.empty();
        }
        String label = source.role() == Role.CLAIMANT ? "Claimant address(es)" : "Defendant address(es)";
        return Optional.of(new Found(label, String.join("\n", lines), minConfidence(used), used.getFirst().page(),
                                     needsChecking, used));
    }

    private static Stream<Item> documentsItems(FormLayout layout, Form form) {
        return items(layout, form).filter(item -> FormLayout.DOCUMENTS_SECTION.equals(item.section()));
    }

    private static List<Item> contactBoxes(FormLayout layout, Form form) {
        return documentsItems(layout, form)
            .filter(item -> ADDRESS_BOXES.stream().anyMatch(box -> labelScore(item.label(), box.getLabels())
                >= MATCH_THRESHOLD)
                || labelScore(item.label(), REFERENCE_LABELS) >= MATCH_THRESHOLD
                || labelScore(item.label(), DX_LABELS) >= MATCH_THRESHOLD
                || labelScore(item.label(), EMAIL_LABELS) >= MATCH_THRESHOLD
                || labelScore(item.label(), PHONE_LABELS) >= MATCH_THRESHOLD)
            .toList();
    }

    private static Optional<Item> documentsValue(FormLayout layout, Form form, List<String> labels) {
        return documentsItems(layout, form)
            .filter(item -> item.value() != null && !isSelectionMark(item.value())
                && !PrintedText.isPrinted(item.value()) && HAS_LETTER_OR_DIGIT.matcher(item.value()).find())
            .map(item -> new Scored(item, labelScore(item.label(), labels)))
            .filter(scored -> scored.score() >= MATCH_THRESHOLD)
            .max(Comparator.comparingDouble(Scored::score))
            .map(Scored::item);
    }

    private Optional<Found> readContact(Source source, FormLayout layout) {
        Map<Box, Item> boxes = new EnumMap<>(Box.class);
        Map<Box, Item> all = boxes(layout, source.form(), FormLayout.DOCUMENTS_SECTION);
        ADDRESS_BOXES.stream().filter(all::containsKey).forEach(box -> boxes.put(box, all.get(box)));
        Optional<Item> reference = documentsValue(layout, source.form(), REFERENCE_LABELS);
        Optional<Item> dx = documentsValue(layout, source.form(), DX_LABELS);
        Optional<Item> email = documentsValue(layout, source.form(), EMAIL_LABELS);
        Optional<Item> phone = documentsValue(layout, source.form(), PHONE_LABELS);
        List<Item> used = new ArrayList<>(boxes.values());
        Stream.of(reference, dx, email, phone).flatMap(Optional::stream).forEach(used::add);
        if (used.isEmpty()) {
            return Optional.empty();
        }
        String address = boxes.isEmpty() ? null : ScanValueParser.addressBoxes(
            value(boxes, Box.FIRST_LINE), value(boxes, Box.SECOND_LINE), value(boxes, Box.TOWN),
            value(boxes, Box.COUNTY), ScanValueParser.tidyPostcode(value(boxes, Box.POSTCODE)));
        DocumentsContactReading reading = new DocumentsContactReading(
            address, reference.map(Item::value).orElse(null), dx.map(Item::value).orElse(null),
            email.map(item -> StringUtils.deleteWhitespace(item.value())).orElse(null),
            phone.map(Item::value).orElse(null));
        boolean needsChecking = address != null && (ScanValueParser.hasInvalidPostcodeBox(address)
            || ScanValueParser.hasBlankFirstLineBox(address));
        return Optional.of(new Found("Address and contact details for documents", reading.text(),
                                     minConfidence(used), used.getFirst().page(), needsChecking, used));
    }

    /**
     * The type of tenancy as it is written: the text of question 3.1 after its printed heading, up to the start date.
     */
    private Optional<Found> readTenancyType(Source source, FormLayout layout) {
        List<Item> written = new ArrayList<>();
        for (Item line : layout.lines()) {
            if (line.form() != source.form() || !"3.1".equals(line.section())) {
                continue;
            }
            String normalised = normalise(line.label());
            if (normalised.startsWith("date tenancy started")) {
                break;
            }
            if (normalised.isEmpty() || normalised.contains("what type of tenancy")
                || normalised.equals("type of tenancy")) {
                continue;
            }
            written.add(line);
        }
        if (written.isEmpty()) {
            return Optional.empty();
        }
        String text = clean(written.stream().map(Item::label).collect(Collectors.joining(" ")));
        return Optional.of(new Found("Type of tenancy", text, minConfidence(written), written.getFirst().page(),
                                     TenancyTypeReading.match(text).isEmpty(), written));
    }

    private static Item residentialOption(Item item) {
        String label = normalise(item.label());
        return label.contains("residential property") ? item : null;
    }

    private Optional<Found> readResidential(Source source, FormLayout layout) {
        List<Item> options = items(layout, source.form())
            .filter(item -> isSelectionMark(item.value()) && residentialOption(item) != null)
            .toList();
        List<Item> ticked = options.stream().filter(item -> ScanValueParser.SELECTED.equals(item.value())).toList();
        if (ticked.isEmpty()) {
            return Optional.empty();
        }
        Item first = ticked.getFirst();
        String text = normalise(first.label()).startsWith("does not include")
            ? "Does not include residential property" : "Includes residential property";
        return Optional.of(new Found(clean(first.label()), text, minConfidence(ticked), first.page(),
                                     ticked.size() > 1, ticked));
    }

    private Optional<Found> readYesNo(Source source, FormLayout layout) {
        Optional<Item> heading = layout.lines().stream()
            .filter(line -> line.form() == source.form() && line.section() != null
                && normalise(line.label()).contains(source.labels().getFirst()))
            .findFirst();
        if (heading.isEmpty()) {
            return Optional.empty();
        }
        List<Item> ticked = items(layout, source.form())
            .filter(item -> heading.get().section().equals(item.section()) && item.page() == heading.get().page()
                && ScanValueParser.SELECTED.equals(item.value()))
            .filter(item -> Set.of("yes", "no").contains(normalise(item.label())))
            .toList();
        if (ticked.isEmpty()) {
            return Optional.empty();
        }
        Item first = ticked.getFirst();
        return Optional.of(new Found(clean(heading.get().label()),
                                     "yes".equals(normalise(first.label())) ? "Yes" : "No",
                                     minConfidence(ticked), first.page(), ticked.size() > 1, ticked));
    }

    /**
     * The text written in a box that is a paragraph below its printed heading: the paragraphs of the question's
     * section, with the printed heading taken out, up to the next numbered question.
     */
    private Optional<Found> readFreeText(Source source, FormLayout layout) {
        List<Item> written = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        boolean started = false;
        for (Item line : layout.lines()) {
            if (line.form() != source.form() || !source.section().equals(line.section())) {
                continue;
            }
            String content = line.label();
            boolean heading = labelScore(content, source.labels()) >= MATCH_THRESHOLD
                || normalise(content).contains(source.labels().getFirst());
            if (started && !heading && NEXT_QUESTION.matcher(content).find()) {
                break;
            }
            String rest = heading ? withoutPrintedHeading(content, source.labels().getFirst()) : content;
            started = true;
            if (StringUtils.isNotBlank(rest) && !PrintedText.isPrinted(rest)) {
                texts.add(clean(rest));
                written.add(line);
                if (heading) {
                    break;
                }
            }
        }
        if (texts.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Found(source.labels().getFirst(), String.join(" ", texts), minConfidence(written),
                                     written.getFirst().page(), written));
    }

    /**
     * What follows the printed words of a heading in the same paragraph, as the Wales form's answer does.
     */
    private static String withoutPrintedHeading(String content, String printed) {
        String[] words = printed.split(" ");
        String[] contentWords = PRINTED_QUESTION_NUMBER.matcher(content).replaceFirst("").trim().split("\\s+");
        int matched = 0;
        while (matched < contentWords.length && matched < words.length
            && normalise(contentWords[matched]).equals(words[matched])) {
            matched++;
        }
        if (matched < words.length) {
            return "";
        }
        return String.join(" ", Arrays.copyOfRange(contentWords, matched, contentWords.length));
    }

    static boolean isSelectionMark(String value) {
        return ScanValueParser.SELECTED.equals(value) || ScanValueParser.UNSELECTED.equals(value);
    }

    static Map<Box, Item> boxes(FormLayout layout, Form form, String section) {
        Map<Box, Item> boxes = new EnumMap<>(Box.class);
        for (Box box : Box.values()) {
            layout.items().stream()
                .filter(item -> item.form() == form && section.equals(item.section()) && item.value() != null
                    && !isPrintedLabelOf(item.value(), box))
                .filter(item -> labelScore(item.label(), box.getLabels()) >= MATCH_THRESHOLD)
                .max(Comparator.comparingDouble((Item item) -> labelScore(item.label(), box.getLabels())))
                .ifPresent(item -> boxes.put(box, item));
        }
        return boxes;
    }

    private static boolean isPrintedLabelOf(String value, Box box) {
        String normalised = normalise(value);
        return box.getLabels().stream().anyMatch(label -> normalise(label).equals(normalised));
    }

    static Optional<Item> best(Source source, FormLayout layout, List<String> labels, Pattern realValue) {
        return layout.items().stream()
            .filter(item -> inScope(item, source))
            .filter(item -> item.value() != null && realValue.matcher(item.value()).find())
            .filter(item -> !isSelectionMark(item.value()) && !PrintedText.isPrinted(item.value()))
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

    static String value(Map<Box, Item> boxes, Box box) {
        Item item = boxes.get(box);
        return item == null ? "" : item.value();
    }

    private static Double minConfidence(Item... items) {
        return minConfidence(Arrays.asList(items));
    }

    static Double minConfidence(Collection<Item> items) {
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

    static String clean(String text) {
        return text.replaceAll("\\s*\\R\\s*", " ").trim();
    }

    private record Scored(Item item, double score) {
    }

    private record ScoredGround(N5Ground ground, double score) {
    }

    private record ScoredOption<T>(T option, double score) {
    }

    private record DateRead(LocalDate date, List<Item> items) {
    }

    record Found(String label, String text, Double confidence, Integer page, boolean needsChecking,
                 List<Item> items) {

        Found(String label, String text, Double confidence, Integer page, List<Item> items) {
            this(label, text, confidence, page, false, items);
        }

        static Found of(Item item, String text) {
            return new Found(clean(item.label()), text, item.pair().confidence(), item.page(), List.of(item));
        }
    }
}
