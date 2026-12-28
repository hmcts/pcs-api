package uk.gov.hmcts.reform.pcs.paperscan.review;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.ClaimFieldLimits;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FeeAccountReading;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5FeeReason;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5PaymentMethod;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Fees;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.PaperOnly;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * The case note that keeps what the paper forms ask and the online claim has no field for, each answer the caseworker
 * confirmed on a line labelled as the form labels it. To keep another answer, add a function that makes its lines to
 * {@link #LINES}.
 */
public final class PaperClaimCaseNote {

    static final String HEADING = "Paper claim: answers with no online field";

    private static final int LIMIT = ClaimFieldLimits.MEDIUM_TEXT;
    // Room for the heading, and for " (9 of 9)" after it
    private static final int BODY_LIMIT = LIMIT - HEADING.length() - " (99 of 99):\n".length();

    private static final List<Function<PaperClaimReviewRequest, List<String>>> LINES = List.of(
        PaperClaimCaseNote::coverAndCostAnswers,
        PaperClaimCaseNote::legalAnswers,
        PaperClaimCaseNote::contactAnswers,
        PaperClaimCaseNote::occupierAnswers,
        PaperClaimCaseNote::feeAnswers);

    private PaperClaimCaseNote() {
    }

    /**
     * The notes to add to the case, each within the length a case note takes. None when there is nothing to keep.
     */
    public static List<String> notes(PaperClaimReviewRequest answers) {
        List<String> lines = new ArrayList<>();
        LINES.forEach(source -> lines.addAll(source.apply(answers)));
        List<String> bodies = bodies(lines);
        List<String> notes = new ArrayList<>();
        for (int i = 0; i < bodies.size(); i++) {
            String heading = bodies.size() == 1 ? HEADING : "%s (%d of %d)".formatted(HEADING, i + 1, bodies.size());
            notes.add(heading + ":\n" + bodies.get(i));
        }
        return notes;
    }

    private static List<String> bodies(List<String> lines) {
        List<String> bodies = new ArrayList<>();
        StringBuilder body = new StringBuilder();
        for (String line : lines) {
            for (String piece : pieces(line)) {
                if (!body.isEmpty() && body.length() + 1 + piece.length() > BODY_LIMIT) {
                    bodies.add(body.toString());
                    body.setLength(0);
                }
                body.append(body.isEmpty() ? "" : "\n").append(piece);
            }
        }
        if (!body.isEmpty()) {
            bodies.add(body.toString());
        }
        return bodies;
    }

    private static List<String> pieces(String line) {
        List<String> pieces = new ArrayList<>();
        String rest = line;
        while (rest.length() > BODY_LIMIT) {
            int cut = rest.lastIndexOf(' ', BODY_LIMIT);
            cut = cut <= 0 ? BODY_LIMIT : cut;
            pieces.add(rest.substring(0, cut).strip());
            rest = rest.substring(cut).strip();
        }
        pieces.add(rest);
        return pieces;
    }

    private static List<String> coverAndCostAnswers(PaperClaimReviewRequest answers) {
        List<String> lines = new ArrayList<>();
        paperOnly(answers).map(PaperOnly::includesResidentialProperty).ifPresent(includes -> lines.add(
            "N5 page 1, which includes / does not include residential property: "
                + (includes ? "Includes residential property" : "Does not include residential property")));
        paperOnly(answers).map(PaperOnly::legalRepresentativeCosts).filter(StringUtils::isNotBlank)
            .ifPresent(costs -> lines.add("N5 page 1, Legal representative's costs: " + pounds(costs)));
        paperOnly(answers).map(PaperOnly::totalAmount).filter(StringUtils::isNotBlank)
            .ifPresent(total -> lines.add("N5 page 1, Total amount: " + pounds(total)));
        return lines;
    }

    private static List<String> legalAnswers(PaperClaimReviewRequest answers) {
        String section = LegislativeCountry.WALES.name().equals(answers.legislativeCountry()) ? "3.4" : "3.5";
        return paperOnly(answers).map(PaperOnly::humanRightsAct)
            .map(issues -> List.of("N5 %s, Does, or will, the claim include any issues under the Human Rights Act "
                                       .formatted(section) + "1998?: " + (issues ? "Yes" : "No")))
            .orElse(List.of());
    }

    private static List<String> contactAnswers(PaperClaimReviewRequest answers) {
        List<String> lines = new ArrayList<>();
        paperOnly(answers).map(PaperOnly::reference).filter(StringUtils::isNotBlank)
            .ifPresent(reference -> lines.add("N5 page 8, Reference number: " + reference.strip()));
        paperOnly(answers).map(PaperOnly::dxNumber).filter(StringUtils::isNotBlank)
            .ifPresent(dx -> lines.add("N5 page 8, DX number: " + dx.strip()));
        return lines;
    }

    private static List<String> occupierAnswers(PaperClaimReviewRequest answers) {
        return paperOnly(answers).map(PaperOnly::personsInPossession).filter(StringUtils::isNotBlank)
            .map(persons -> List.of("N119 question 2, Persons in possession of the property: " + persons.strip()))
            .orElse(List.of());
    }

    /**
     * How the court fee is paid, other than Help with Fees applied for online, which the claim keeps as the online
     * claim does.
     */
    private static List<String> feeAnswers(PaperClaimReviewRequest answers) {
        Fees fees = answers.fees();
        List<String> lines = new ArrayList<>();
        if (fees == null) {
            return lines;
        }
        if (N5FeeReason.HWF_EX160.name().equals(fees.notIncludedReason())) {
            lines.add("N5 page 6, How to pay the court fee: I have not included payment because I am applying for "
                          + "Help with Fees, see attached form EX160");
        } else if (N5FeeReason.OTHER.name().equals(fees.notIncludedReason())) {
            lines.add("N5 page 6, How to pay the court fee: I have not included payment because (other): "
                          + StringUtils.defaultString(fees.otherReason()).strip());
        }
        Optional<N5PaymentMethod> method = Optional.ofNullable(fees.paymentMethod()).flatMap(name -> java.util.Arrays
            .stream(N5PaymentMethod.values()).filter(value -> value.name().equals(name)).findFirst());
        method.ifPresent(paid -> lines.add("N5 page 6, How to pay the court fee: " + paid.getDisplayName()));
        if (method.filter(paid -> paid == N5PaymentMethod.PBA).isPresent()) {
            lines.add("N5 page 6, Fee account details, Your account number: "
                          + FeeAccountReading.accountNumber(fees.accountNumber()));
            if (StringUtils.isNotBlank(fees.reference())) {
                lines.add("N5 page 6, Fee account details, Your reference: " + fees.reference().strip());
            }
        }
        return lines;
    }

    private static Optional<PaperOnly> paperOnly(PaperClaimReviewRequest answers) {
        return Optional.ofNullable(answers.paperOnly());
    }

    private static String pounds(String amount) {
        return "£" + new BigDecimal(amount).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }
}
