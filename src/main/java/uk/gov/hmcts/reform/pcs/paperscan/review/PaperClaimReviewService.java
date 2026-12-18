package uk.gov.hmcts.reform.pcs.paperscan.review;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalRejection;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Extraction;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Field;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Page;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Region;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Scan;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanPrefillService;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanReviewService;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * The review of a paper claim in pcs-frontend: what it is sent when it starts, and the validation and saving of what
 * the caseworker confirmed when they submit.
 */
@Service
@RequiredArgsConstructor
public class PaperClaimReviewService {

    public static final String NOT_A_PAPER_CASE = "This case was not created from a paper claim";
    public static final String STILL_BEING_READ = "The scan is still being read. Try again in a minute.";
    public static final String ALREADY_REVIEWED = "This claim has already been reviewed";

    /** The answers each field pre-fills, so the page can link a form input to where its value was read. */
    private static final Map<ScanField, List<String>> ANSWERS = Map.of(
        ScanField.PROPERTY_ADDRESS, List.of("propertyAddress"),
        ScanField.CLAIMANT_NAME, List.of("claimantName"),
        ScanField.DEFENDANT_NAMES, List.of("defendants"),
        ScanField.TENANCY_START_DATE, List.of("tenancy.startDate"),
        ScanField.RENT_AMOUNT, List.of("rent.amount"),
        ScanField.RENT_FREQUENCY, List.of("rent.frequency"),
        ScanField.DAILY_RENT, List.of("rent.dailyCharge", "dailyRate.onForm", "dailyRate.amended"),
        ScanField.TOTAL_ARREARS, List.of("arrearsTotal"));

    private final PcsCaseService pcsCaseService;
    private final PaperScanService paperScanService;
    private final ScanPrefillService scanPrefillService;
    private final PaperClaimAnswersMapper answersMapper;
    private final PaperClaimReviewValidator validator;
    private final ScanReviewService scanReviewService;

    public PaperClaimReviewStart start(long caseReference) {
        PcsCaseEntity pcsCase = pcsCaseService.loadCase(caseReference);
        PaperScanSnapshot scan = paperScanService.snapshotOf(pcsCase)
            .orElseThrow(() -> ExternalRejection.because(NOT_A_PAPER_CASE));
        if (scan.status() == PaperScanStatus.REVIEWED) {
            throw ExternalRejection.because(ALREADY_REVIEWED);
        }
        if (!scan.status().isExtractionFinished()) {
            throw ExternalRejection.because(STILL_BEING_READ);
        }

        PCSCase prefilled = PCSCase.builder().build();
        scanPrefillService.prefill(prefilled, scan);

        return new PaperClaimReviewStart(
            String.valueOf(caseReference),
            new Scan(scan.documentId() == null ? null : scan.documentId().toString(), scan.documentFileName(),
                     scan.pages().stream().map(PaperClaimReviewService::page).toList()),
            new Extraction(scan.status().name(), scan.failureReason()),
            Arrays.stream(ScanField.values())
                .flatMap(field -> scan.fields().stream().filter(read -> read.field() == field))
                .map(PaperClaimReviewService::field)
                .toList(),
            answersMapper.answers(prefilled),
            PaperClaimOptions.all());
    }

    /**
     * Validates what the caseworker confirmed, then saves the claim from it.
     *
     * @return the reasons it was refused, which are empty once the claim is saved
     */
    public List<String> submit(long caseReference, PaperClaimReviewRequest request) {
        List<String> errors = validator.validate(request);
        if (!errors.isEmpty()) {
            return errors;
        }
        if (!scanReviewService.applyReviewedClaim(caseReference, answersMapper.caseData(request))) {
            return List.of(ALREADY_REVIEWED);
        }
        return List.of();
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
