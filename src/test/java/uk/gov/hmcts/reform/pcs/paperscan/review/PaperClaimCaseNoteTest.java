package uk.gov.hmcts.reform.pcs.paperscan.review;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Fees;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.PaperOnly;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PaperClaimCaseNoteTest {

    @Test
    void shouldKeepNothingWhenNoAnswerHasNoOnlineField() {
        // Given
        PaperClaimReviewRequest answers = withFees(PaperScanFixtures.validAnswers(),
                                                   new Fees("HWF_ONLINE", "HWF-A1B-23C", null, null, null, null));

        // Then
        assertThat(PaperClaimCaseNote.notes(answers)).isEmpty();
    }

    @Test
    void shouldListEachPaperOnlyAnswerLabelledAsTheFormLabelsIt() {
        // Given
        PaperClaimReviewRequest answers = PaperScanFixtures.validAnswers().withContactAndPaperOnly(
            null, new PaperOnly(false, true, "Jasper Mockridge and his son", "79.5", "483.50", "RL/BW/2291",
                                "DX 700999 Fictionford 3"));

        // When
        List<String> notes = PaperClaimCaseNote.notes(withFees(answers, null));

        // Then
        assertThat(notes).singleElement().isEqualTo("""
            Paper claim: answers with no online field:
            N5 page 1, which includes / does not include residential property: Does not include residential property
            N5 page 1, Legal representative's costs: £79.50
            N5 page 1, Total amount: £483.50
            N5 3.5, Does, or will, the claim include any issues under the Human Rights Act 1998?: Yes
            N5 page 8, Reference number: RL/BW/2291
            N5 page 8, DX number: DX 700999 Fictionford 3
            N119 question 2, Persons in possession of the property: Jasper Mockridge and his son""".strip());
    }

    @Test
    void shouldNumberTheHumanRightsQuestionAsTheWalesFormDoes() {
        // Given
        PaperClaimReviewRequest answers = PaperScanFixtures.validAnswers().withContactAndPaperOnly(
            null, new PaperOnly(null, false, null, null, null, null, null));
        PaperClaimReviewRequest wales = new PaperClaimReviewRequest(
            answers.propertyAddress(), "WALES", answers.claimant(), null, answers.claimantType(),
            answers.defendants(), answers.tenancy(), answers.rent(), answers.dailyRate(), answers.arrearsTotal(),
            answers.grounds(), null, null, null, null, answers.paperOnly());

        // Then
        assertThat(PaperClaimCaseNote.notes(wales)).singleElement().asString()
            .contains("N5 3.4, Does, or will, the claim include any issues under the Human Rights Act 1998?: No");
    }

    @Test
    void shouldKeepTheFeeDetailsTheOnlineClaimCannotStore() {
        // Given
        PaperClaimReviewRequest base = PaperScanFixtures.validAnswers();

        // Then
        assertThat(PaperClaimCaseNote.notes(withFees(base, new Fees("HWF_EX160", null, null, null, null, null))))
            .singleElement().asString().endsWith("""
                N5 page 6, How to pay the court fee: I have not included payment because I am applying for Help \
                with Fees, see attached form EX160""");
        assertThat(PaperClaimCaseNote.notes(withFees(base, new Fees("OTHER", null, "Account being opened", null,
                                                                    null, null))))
            .singleElement().asString().endsWith(
                "N5 page 6, How to pay the court fee: I have not included payment because (other): "
                    + "Account being opened");
        assertThat(PaperClaimCaseNote.notes(withFees(base, new Fees(null, null, null, "PHONE", null, null))))
            .singleElement().asString().endsWith("N5 page 6, How to pay the court fee: Phone");
        assertThat(PaperClaimCaseNote.notes(withFees(base, new Fees(null, null, null, "PBA", "1234567", "CASE-42"))))
            .singleElement().asString().endsWith("""
                N5 page 6, How to pay the court fee: Fee account (PBA)
                N5 page 6, Fee account details, Your account number: PBA1234567
                N5 page 6, Fee account details, Your reference: CASE-42""");
    }

    @Test
    void shouldSplitWhatDoesNotFitOneCaseNoteAtTheLengthACaseNoteTakes() {
        // Given
        String persons = "Jasper Mockridge (tenant) and his son Felix, aged fourteen, ".repeat(8).strip();
        PaperClaimReviewRequest answers = PaperScanFixtures.validAnswers().withContactAndPaperOnly(
            null, new PaperOnly(true, false, persons, "79.50", "483.50", "RL/BW/2291", "DX 700999"));

        // When
        List<String> notes = PaperClaimCaseNote.notes(withFees(answers, null));

        // Then
        assertThat(notes).hasSizeGreaterThan(1).allSatisfy(note -> assertThat(note).hasSizeLessThanOrEqualTo(500));
        assertThat(notes.getFirst()).startsWith("Paper claim: answers with no online field (1 of %d):".formatted(
            notes.size()));
        String bodies = notes.stream().map(note -> note.substring(note.indexOf(":\n") + 1))
            .collect(java.util.stream.Collectors.joining(" "));
        assertThat(bodies.replaceAll("\\s+", " ")).contains(persons.replaceAll("\\s+", " "));
    }

    private static PaperClaimReviewRequest withFees(PaperClaimReviewRequest answers, Fees fees) {
        return answers.withFeesAndStatementOfTruth(fees, answers.statementOfTruth());
    }
}
