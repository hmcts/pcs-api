package uk.gov.hmcts.reform.pcs.paperscan.review;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.exception.PaperScanConflictException;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Ground;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanFieldMapper;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Address;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Claimant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Extraction;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Field;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Page;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Region;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Scan;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanPrefillService;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanDocumentAccess;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanReviewService;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The review of a paper claim in pcs-frontend: what the review is sent, the validation and saving of the answers the
 * caseworker confirmed, and the creation of the case from the saved answers.
 */
@Service
@RequiredArgsConstructor
public class PaperClaimReviewService {

    public static final String STILL_BEING_READ = "The scan is still being read. Try again in a minute.";
    public static final String SCAN_NOT_FOUND = "The paper scan could not be found";
    public static final String EXPIRED = "The scan has expired. Upload it again.";
    public static final String ALREADY_CREATED = "A case has already been created from this scan";
    public static final String ANSWERS_NOT_SAVED = "Check the claim details before creating the case";

    /** The answers each field pre-fills, so the page can link a form input to where its value was read. */
    private static final Map<ScanField, List<String>> ANSWERS = Map.ofEntries(
        Map.entry(ScanField.PROPERTY_ADDRESS, List.of("propertyAddress")),
        Map.entry(ScanField.CLAIMANT_NAME, List.of("claimant", "additionalClaimants")),
        Map.entry(ScanField.DEFENDANT_NAMES, List.of("defendants")),
        Map.entry(ScanField.TENANCY_START_DATE, List.of("tenancy.startDate")),
        Map.entry(ScanField.RENT_AMOUNT, List.of("rent.amount")),
        Map.entry(ScanField.RENT_FREQUENCY, List.of("rent.frequency")),
        Map.entry(ScanField.DAILY_RENT, List.of("rent.dailyCharge", "dailyRate.onForm", "dailyRate.amended")),
        Map.entry(ScanField.TOTAL_ARREARS, List.of("arrearsTotal")),
        Map.entry(ScanField.POSSESSION_GROUNDS, List.of("grounds")),
        Map.entry(ScanField.FEE_NOT_INCLUDED,
                  List.of("fees.notIncludedReason", "fees.helpWithFeesReference", "fees.otherReason")),
        Map.entry(ScanField.FEE_PAYMENT_METHOD, List.of("fees.paymentMethod")),
        Map.entry(ScanField.FEE_ACCOUNT, List.of("fees.accountNumber", "fees.reference")),
        Map.entry(ScanField.STATEMENT_OF_TRUTH, List.of("statementOfTruth")),
        Map.entry(ScanField.CLAIMANT_ADDRESS, List.of("claimant.address", "additionalClaimants")),
        Map.entry(ScanField.DEFENDANT_ADDRESS, List.of("defendants")),
        Map.entry(ScanField.DOCUMENTS_CONTACT,
                  List.of("contact", "paperOnly.reference", "paperOnly.dxNumber")),
        Map.entry(ScanField.TENANCY_TYPE, List.of("tenancy.type", "tenancy.walesType")),
        Map.entry(ScanField.RESIDENTIAL_PROPERTY, List.of("paperOnly.includesResidentialProperty")),
        Map.entry(ScanField.HUMAN_RIGHTS_ACT, List.of("paperOnly.humanRightsAct")),
        Map.entry(ScanField.PERSONS_IN_POSSESSION, List.of("paperOnly.personsInPossession")),
        Map.entry(ScanField.LEGAL_COSTS, List.of("paperOnly.legalRepresentativeCosts")),
        Map.entry(ScanField.TOTAL_AMOUNT, List.of("paperOnly.totalAmount")),
        Map.entry(ScanField.GROUND_REASONS, List.of("particulars.groundReasons")),
        Map.entry(ScanField.ARREARS_RECOVERY, List.of("particulars.arrearsRecovery")),
        Map.entry(ScanField.NOTICE, List.of("particulars.notice")),
        Map.entry(ScanField.DEFENDANT_CIRCUMSTANCES, List.of("particulars.defendantCircumstances")),
        Map.entry(ScanField.CLAIMANT_CIRCUMSTANCES, List.of("particulars.claimantCircumstances")),
        Map.entry(ScanField.UNDERLESSEE_OR_MORTGAGEE, List.of("particulars.underlesseeOrMortgagee")),
        Map.entry(ScanField.ALTERNATIVES_TO_POSSESSION,
                  List.of("particulars.alternatives.demotion", "particulars.alternatives.suspension",
                          "particulars.alternatives.demotionHousingAct",
                          "particulars.alternatives.suspensionHousingAct", "claimantType")),
        Map.entry(ScanField.EXPRESS_TERMS, List.of("particulars.alternatives.expressTermsServed",
                                                    "particulars.alternatives.expressTermsDetails")),
        Map.entry(ScanField.ALTERNATIVES_REASON, List.of("particulars.alternatives.demotionReason",
                                                          "particulars.alternatives.suspensionReason")),
        Map.entry(ScanField.ARREARS_SCHEDULE, List.of("particulars.arrears")));

    private final PaperScanService paperScanService;
    private final ScanPrefillService scanPrefillService;
    private final PaperClaimAnswersMapper answersMapper;
    private final PaperClaimReviewValidator validator;
    private final ScanReviewService scanReviewService;
    private final ScanDocumentAccess documentAccess;

    /**
     * What the review of the scan starts with: the saved answers if there are any, else the ones the scan pre-filled.
     * Answers saved before the fees or the statement of truth were asked for have the one that is missing pre-filled.
     *
     * @throws PaperScanConflictException while the scan is being read, or once a case has been made from it
     */
    public PaperClaimReviewStart review(PaperScanSnapshot scan) {
        if (scan.status() == PaperScanStatus.CASE_CREATED) {
            throw new PaperScanConflictException(ALREADY_CREATED);
        }
        if (scan.status() == PaperScanStatus.EXPIRED) {
            throw new PaperScanConflictException(EXPIRED);
        }
        if (!scan.status().isExtractionFinished()) {
            throw new PaperScanConflictException(STILL_BEING_READ);
        }

        PaperClaimReviewRequest answers = scan.answers();
        if (answers == null) {
            PCSCase prefilled = PCSCase.builder().build();
            scanPrefillService.prefill(prefilled, scan);
            answers = partiesRead(answersMapper.answers(prefilled), scan)
                .withFeesAndStatementOfTruth(PaperClaimScanReader.fees(scan),
                                             PaperClaimScanReader.statementOfTruth(scan))
                .withContactAndPaperOnly(PaperClaimScanReader.contact(scan), PaperClaimScanReader.paperOnly(scan))
                .withParticulars(PaperClaimScanReader.particulars(scan));
            if (answers.claimantType() == null) {
                answers = answers.withClaimantType(PaperClaimScanReader.claimantTypeFromAlternatives(scan)
                                                       .orElse(null));
            }
        } else {
            answers = withMissingRead(answers, scan);
        }
        Set<N5Ground> ticked = ticksRead(scan);
        List<String> named = PaperClaimScanReader.namedGrounds(scan);
        boolean groundsFromReasons = answers.grounds() == null && groundsFromReasons(answers, ticked, named);
        answers = withNamedGrounds(PaperGroundReasons.keyed(answers, ticked, named), named);

        return new PaperClaimReviewStart(
            scan.id().toString(),
            new Scan(scan.documentId() == null ? null : scan.documentId().toString(), scan.documentFileName(),
                     scan.pages().stream().map(PaperClaimReviewService::page).toList()),
            new Extraction(scan.failureReason() != null ? PaperScanStatus.FAILED.name()
                : PaperScanStatus.EXTRACTED.name(),
                           scan.failureReason()),
            fields(scan, groundsFromReasons),
            answers,
            PaperClaimOptions.all(ticked, named),
            PaperClaimScanReader.refusal(scan).orElse(null));
    }

    private static List<Field> fields(PaperScanSnapshot scan, boolean groundsFromReasons) {
        List<Field> fields = new ArrayList<>(Arrays.stream(ScanField.values())
            .flatMap(field -> scan.fields().stream().filter(read -> read.field() == field))
            .map(PaperClaimReviewService::field)
            .toList());
        if (!groundsFromReasons) {
            return fields;
        }
        Optional<Field> read = fields.stream()
            .filter(field -> field.key().equals(ScanField.POSSESSION_GROUNDS.name())).findFirst();
        Field checking = read.map(field -> new Field(field.key(), field.label(), field.formLabel(), field.text(),
                                                     field.confidence(), FieldOutcome.LOW_CONFIDENCE.name(),
                                                     field.regions(), field.answers()))
            .orElseGet(() -> new Field(ScanField.POSSESSION_GROUNDS.name(),
                                       ScanField.POSSESSION_GROUNDS.getDisplayName(), null, null, null,
                                       FieldOutcome.LOW_CONFIDENCE.name(), reasonsRegions(fields),
                                       ANSWERS.get(ScanField.POSSESSION_GROUNDS)));
        if (read.isPresent()) {
            fields.set(fields.indexOf(read.get()), checking);
        } else {
            fields.add(insertionIndex(fields), checking);
        }
        return fields;
    }

    private static List<Region> reasonsRegions(List<Field> fields) {
        return fields.stream().filter(field -> field.key().equals(ScanField.GROUND_REASONS.name()))
            .findFirst().map(Field::regions).orElse(List.of());
    }

    private static int insertionIndex(List<Field> fields) {
        for (int i = 0; i < fields.size(); i++) {
            if (ScanField.valueOf(fields.get(i).key()).ordinal() > ScanField.POSSESSION_GROUNDS.ordinal()) {
                return i;
            }
        }
        return fields.size();
    }

    /**
     * Whether a ground is chosen from the reasons for possession and not from an N5 tick, or may be once the grounds
     * that apply are known.
     */
    private static boolean groundsFromReasons(PaperClaimReviewRequest answers, Set<N5Ground> ticked,
                                              List<String> named) {
        if (named.isEmpty()) {
            return false;
        }
        Optional<PaperGrounds.Family> family = PaperGroundReasons.family(answers);
        return family.isEmpty() || !PaperGrounds.ticks(family.get(), ticked)
            .containsAll(PaperGrounds.preselected(family.get(), ticked, named));
    }

    private static PaperClaimReviewRequest withNamedGrounds(PaperClaimReviewRequest answers, List<String> named) {
        PaperClaimReviewRequest.Particulars particulars = answers.particulars();
        if (particulars == null && named.isEmpty()) {
            return answers;
        }
        PaperClaimReviewRequest.Particulars base = particulars == null
            ? new PaperClaimReviewRequest.Particulars(null, null, null, null, null, null, null, null) : particulars;
        return answers.withParticulars(base.withNamedGrounds(named.isEmpty() ? null : named));
    }

    /**
     * Validates the answers and saves them on the scan.
     *
     * @return the reasons they were refused, which are empty once they are saved
     * @throws PaperScanConflictException while the scan is being read, or once a case has been made from it
     */
    public List<String> saveAnswers(PaperScanSnapshot scan, PaperClaimReviewRequest request) {
        if (PaperClaimScanReader.refusal(scan).isPresent()) {
            return List.of(PaperClaimScanReader.REFUSAL_MESSAGE);
        }
        PaperClaimReviewRequest answers = request == null ? null : request.withNormalisedLineBreaks();
        List<String> errors = validator.validate(answers);
        if (!errors.isEmpty()) {
            return errors;
        }
        return switch (paperScanService.saveAnswers(scan.id(), answers)) {
            case SAVED -> List.of();
            case ALREADY_CREATED -> throw new PaperScanConflictException(ALREADY_CREATED);
            case STILL_BEING_READ -> throw new PaperScanConflictException(STILL_BEING_READ);
            case EXPIRED -> throw new PaperScanConflictException(EXPIRED);
        };
    }

    /**
     * Makes the case from the answers saved on the scan, once it has been checked again, under the lock that stops
     * the scan making two cases. Nothing is thrown for a scan that is missing or someone else's, as that would mark the
     * surrounding transaction rollback-only: the reasons are returned.
     *
     * @return the reasons the case was refused, which are empty once it is created
     */
    @Transactional
    public List<String> createCase(long caseReference, UUID scanId, String userId) {
        Optional<PaperScanSnapshot> locked = paperScanService.lockForCaseCreation(scanId)
            .filter(found -> found.createdBy().equals(userId));
        if (locked.isEmpty()) {
            return List.of(SCAN_NOT_FOUND);
        }
        PaperScanSnapshot scan = locked.get();
        if (scan.answers() != null) {
            scan = scan.withAnswers(PaperGroundReasons.keyed(scan.answers().withNormalisedLineBreaks()));
        }
        if (scan.status() == PaperScanStatus.CASE_CREATED) {
            return List.of(ALREADY_CREATED);
        }
        if (scan.status() == PaperScanStatus.EXPIRED) {
            return List.of(EXPIRED);
        }
        if (scan.status() != PaperScanStatus.ANSWERS_SAVED || scan.answers() == null) {
            return List.of(ANSWERS_NOT_SAVED);
        }
        if (PaperClaimScanReader.refusal(scan).isPresent()) {
            return List.of(PaperClaimScanReader.REFUSAL_MESSAGE);
        }
        List<String> errors = validator.validate(scan.answers());
        if (!errors.isEmpty()) {
            return errors;
        }
        if (!documentAccess.documentStillHeld(scan.documentId())) {
            paperScanService.markExpired(scanId);
            return List.of(EXPIRED);
        }
        scanReviewService.createClaim(caseReference, scan, answersMapper.caseData(scan.answers()));
        return List.of();
    }

    private static PaperClaimReviewRequest withMissingRead(PaperClaimReviewRequest saved, PaperScanSnapshot scan) {
        PaperClaimReviewRequest answers = saved;
        if (answers.fees() == null || answers.statementOfTruth() == null) {
            answers = answers.withFeesAndStatementOfTruth(
                answers.fees() == null ? PaperClaimScanReader.fees(scan) : answers.fees(),
                answers.statementOfTruth() == null ? PaperClaimScanReader.statementOfTruth(scan)
                    : answers.statementOfTruth());
        }
        if (answers.contact() == null || answers.paperOnly() == null) {
            answers = answers.withContactAndPaperOnly(
                answers.contact() == null ? PaperClaimScanReader.contact(scan) : answers.contact(),
                answers.paperOnly() == null ? PaperClaimScanReader.paperOnly(scan) : answers.paperOnly());
        }
        if (answers.particulars() == null || hasMissingParticulars(answers.particulars())) {
            answers = answers.withParticulars(
                PaperClaimScanReader.withMissingParticulars(answers.particulars(), scan));
        }
        return withMissingClaimantAddresses(answers, scan);
    }

    private static boolean hasMissingParticulars(PaperClaimReviewRequest.Particulars particulars) {
        return particulars.groundReasons() == null || particulars.arrearsRecovery() == null
            || particulars.notice() == null || particulars.defendantCircumstances() == null
            || particulars.claimantCircumstances() == null || particulars.underlesseeOrMortgagee() == null
            || particulars.alternatives() == null || particulars.arrears() == null;
    }

    private static PaperClaimReviewRequest withMissingClaimantAddresses(PaperClaimReviewRequest answers,
                                                                         PaperScanSnapshot scan) {
        List<Claimant> read = PaperClaimScanReader.claimants(scan);
        if (read.isEmpty()) {
            return answers;
        }
        Claimant first = answers.claimant();
        boolean firstMissing = first != null && first.address() == null && read.getFirst().address() != null;
        if (firstMissing) {
            first = first.withAddress(read.getFirst().address());
        }
        List<Claimant> others = answers.additionalClaimants();
        boolean othersChanged = false;
        if (others != null) {
            List<Claimant> filled = new ArrayList<>();
            for (int i = 0; i < others.size(); i++) {
                Claimant other = others.get(i);
                Address address = i + 1 < read.size() ? read.get(i + 1).address() : null;
                if (other != null && other.address() == null && address != null) {
                    other = other.withAddress(address);
                    othersChanged = true;
                }
                filled.add(other);
            }
            others = filled;
        }
        return firstMissing || othersChanged ? answers.withClaimants(first, others) : answers;
    }

    private static PaperClaimReviewRequest partiesRead(PaperClaimReviewRequest answers, PaperScanSnapshot scan) {
        PaperClaimReviewRequest read = answers.withDefendants(
            PaperClaimScanReader.defendants(scan, answers.defendants(), answers.propertyAddress()));
        List<Claimant> claimants = PaperClaimScanReader.claimants(scan);
        if (claimants.isEmpty()) {
            return read;
        }
        return read.withClaimants(claimants.getFirst(),
                                  claimants.size() > 1 ? claimants.subList(1, claimants.size()) : null);
    }

    private static Set<N5Ground> ticksRead(PaperScanSnapshot scan) {
        return scan.fields().stream()
            .filter(read -> read.field() == ScanField.POSSESSION_GROUNDS && read.outcome().hasUsableValue())
            .flatMap(read -> Arrays.stream(read.text().split(ScanFieldMapper.GROUND_SEPARATOR)))
            .map(N5Ground::fromDisplayName)
            .flatMap(Optional::stream)
            .collect(Collectors.toCollection(() -> EnumSet.noneOf(N5Ground.class)));
    }

    private static Page page(ScanPage page) {
        return new Page(page.number(), page.form().name(), page.width(), page.height(), page.unit());
    }

    private static Field field(ExtractedField field) {
        return new Field(field.field().name(), field.field().getDisplayName(), field.printedLabel(), field.text(),
                         field.confidence(), field.outcome().name(),
                         field.regions().stream().map(region -> new Region(region.page(), region.polygon())).toList(),
                         ANSWERS.get(field.field()));
    }
}
