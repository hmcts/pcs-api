package uk.gov.hmcts.reform.pcs.paperscan.review;

import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FeeAccountReading;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5FeeReason;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5PaymentMethod;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Signer;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.StatementOfTruthReading;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Fees;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.StatementOfTruth;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;

import java.util.Optional;

/**
 * The answers about the court fee and the statement of truth that what was read from the N5's pages 6 and 7
 * pre-fills.
 */
final class PaperClaimScanReader {

    static final String LITIGATION_FRIEND_POSITION = "Litigation friend";

    private PaperClaimScanReader() {
    }

    static Fees fees(PaperScanSnapshot scan) {
        Optional<N5FeeReason.Reading> reason = text(scan, ScanField.FEE_NOT_INCLUDED).flatMap(N5FeeReason::read);
        Optional<N5PaymentMethod> method = text(scan, ScanField.FEE_PAYMENT_METHOD)
            .flatMap(N5PaymentMethod::fromDisplayName);
        Optional<FeeAccountReading> account = text(scan, ScanField.FEE_ACCOUNT).flatMap(FeeAccountReading::read);
        if (reason.isEmpty() && method.isEmpty() && account.isEmpty()) {
            return null;
        }
        return new Fees(
            reason.map(read -> read.reason().name()).orElse(null),
            reason.filter(read -> read.reason() == N5FeeReason.HWF_ONLINE).map(N5FeeReason.Reading::detail)
                .orElse(null),
            reason.filter(read -> read.reason() == N5FeeReason.OTHER).map(N5FeeReason.Reading::detail).orElse(null),
            method.map(Enum::name).orElse(null),
            account.map(FeeAccountReading::accountNumber).orElse(null),
            account.map(FeeAccountReading::reference).orElse(null));
    }

    static StatementOfTruth statementOfTruth(PaperScanSnapshot scan) {
        return text(scan, ScanField.STATEMENT_OF_TRUTH).flatMap(StatementOfTruthReading::read)
            .map(read -> new StatementOfTruth(
                read.signer() == null ? null : read.signer().getCompletedBy().name(),
                read.statement() == null ? null : read.statement().name(),
                read.fullName(),
                read.position() == null && read.signer() == N5Signer.LITIGATION_FRIEND
                    ? LITIGATION_FRIEND_POSITION : read.position(),
                read.firmName(),
                read.dateSigned() == null ? null : read.dateSigned().toString()))
            .orElse(null);
    }

    private static Optional<String> text(PaperScanSnapshot scan, ScanField field) {
        return scan.fields().stream()
            .filter(read -> read.field() == field && read.outcome().hasUsableValue())
            .map(ExtractedField::text)
            .findFirst();
    }
}
