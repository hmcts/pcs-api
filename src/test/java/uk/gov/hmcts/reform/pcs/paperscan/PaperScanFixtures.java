package uk.gov.hmcts.reform.pcs.paperscan;

import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PaperScanFixtures {

    public static final UUID SCAN_ID = UUID.fromString("0b9f6c0e-1f3f-4a52-9f0a-6a6a5c7c0e11");
    public static final String USER_ID = "caseworker-1";
    public static final UUID DOCUMENT_ID = UUID.fromString("6b5c7c0e-6a6a-4a52-9f0a-1f3f5a2b9d11");
    public static final String DOCUMENT_URL = "http://dm-store/documents/" + DOCUMENT_ID;

    private PaperScanFixtures() {
    }

    public static PaperClaimReviewRequest validAnswers() {
        return new PaperClaimReviewRequest(
            new PaperClaimReviewRequest.Address("14 Acacia Avenue", "", "", "Manchester", "", "M21 9TB"),
            "ENGLAND", new PaperClaimReviewRequest.Claimant("PERSON", "Priya", "Raman", null,
                new PaperClaimReviewRequest.Address("22 Mill Lane", "Heaton", "", "Leeds", "West Yorkshire",
                                                    "LS6 2QR")),
            null,
            "PRIVATE_LANDLORD",
            List.of(new PaperClaimReviewRequest.Defendant(true, "Tomasz", "Kowalski", true, true, null)),
            new PaperClaimReviewRequest.Tenancy("ASSURED_TENANCY", null, null, null, "2019-03-01"),
            new PaperClaimReviewRequest.Rent("650.00", "MONTHLY", null, null),
            new PaperClaimReviewRequest.DailyRate("21.37", true, null),
            "1250.50", List.of("GROUND_8"), null,
            new PaperClaimReviewRequest.Fees(null, null, null, "CARD", null, null),
            new PaperClaimReviewRequest.StatementOfTruth("CLAIMANT", "BELIEVE_TRUE", "Priya Raman", "Landlord", null,
                                                         "2026-12-10"));
    }

    public static Builder snapshot(PaperScanStatus status) {
        return new Builder(status);
    }

    public static final class Builder {
        private final PaperScanStatus status;
        private String operationLocation = "http://document-intelligence/analyzeResults/1";
        private String failureReason;
        private Long caseReference;
        private String createdBy = USER_ID;
        private List<ExtractedField> fields = List.of();
        private Instant submittedAt = Instant.parse("2026-12-17T09:59:00Z");
        private List<ScanPage> pages = List.of();
        private PaperClaimReviewRequest answers;

        private Builder(PaperScanStatus status) {
            this.status = status;
        }

        public Builder operationLocation(String value) {
            this.operationLocation = value;
            return this;
        }

        public Builder failureReason(String value) {
            this.failureReason = value;
            return this;
        }

        public Builder caseReference(Long value) {
            this.caseReference = value;
            return this;
        }

        public Builder createdBy(String value) {
            this.createdBy = value;
            return this;
        }

        public Builder fields(List<ExtractedField> value) {
            this.fields = value;
            return this;
        }

        public Builder submittedAt(Instant value) {
            this.submittedAt = value;
            return this;
        }

        public Builder pages(List<ScanPage> value) {
            this.pages = value;
            return this;
        }

        public Builder answers(PaperClaimReviewRequest value) {
            this.answers = value;
            return this;
        }

        public PaperScanSnapshot build() {
            return new PaperScanSnapshot(SCAN_ID, createdBy, status, operationLocation, failureReason, caseReference,
                                         DOCUMENT_URL, DOCUMENT_URL + "/binary", "paper-claim-N5-N119.pdf", "hash",
                                         fields, submittedAt, pages, answers);
        }
    }
}
