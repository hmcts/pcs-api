package uk.gov.hmcts.reform.pcs.paperscan.review;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * What pcs-frontend is sent when the review of a paper claim starts: the scan with its pages, what was read from it
 * and where, the answers that read pre-filled, and the options the review offers.
 */
public record PaperClaimReviewStart(
    String scanId,
    Scan scan,
    Extraction extraction,
    List<Field> fields,
    PaperClaimReviewRequest answers,
    Options options,
    Refusal refusal) {

    public PaperClaimReviewStart(String scanId, Scan scan, Extraction extraction, List<Field> fields,
                                 PaperClaimReviewRequest answers, Options options) {
        this(scanId, scan, extraction, fields, answers, options, null);
    }

    public record Scan(String documentId, String fileName, List<Page> pages) {
    }

    public record Page(int number, String form, double width, double height, String unit) {
    }

    public record Extraction(String status, String failureReason) {
    }

    /**
     * Why the claim cannot be made from the scan. Present only then: a claim is made from the scan, and the review
     * of it can go ahead, only when it is absent.
     */
    public record Refusal(String code, String message, List<String> reasons) {
    }

    public record Field(String key, String label, String formLabel, String text, Double confidence, String outcome,
                        List<Region> regions, List<String> answers) {
    }

    public record Region(int page, List<Double> polygon) {
    }

    public record Option(String value, String label) {
    }

    public record GroundOption(String value, String label, String group, boolean rentArrears,
                               boolean needsDescription, boolean preselected) {
    }

    public record Options(Map<String, List<Option>> claimantTypes, List<Option> claimantKinds,
                          List<Option> tenancyTypes, List<Option> walesOccupationTypes,
                          List<Option> rentFrequencies, Map<String, BigDecimal> dailyRentDivisors,
                          Map<String, List<GroundOption>> groundSets, Map<String, String> groundSetFor,
                          List<Option> feeNotIncludedReasons, List<Option> paymentMethods,
                          List<Option> statementOfTruthSigners,
                          Map<String, List<Option>> statementOfTruthAgreements, List<Option> noticeTypes,
                          List<Option> noticeServiceMethods, Map<String, List<Option>> housingActs) {
    }
}
