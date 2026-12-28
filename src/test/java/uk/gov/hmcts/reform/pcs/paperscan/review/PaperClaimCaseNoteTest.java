package uk.gov.hmcts.reform.pcs.paperscan.review;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Alternatives;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Arrears;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.ArrearsSchedule;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Fees;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.GroundReason;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Information;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.PaperOnly;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Particulars;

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
    void shouldKeepTheReasonsThatAreForNoChosenGroundAndTheStepsToRecoverArrearsThatHaveNoTotalToGoWith() {
        // Given
        PaperClaimReviewRequest answers = withFees(PaperScanFixtures.validAnswers(), null).withParticulars(
            new Particulars(List.of(new GroundReason("GROUND_8", "Over two months."),
                                    new GroundReason("GROUND_14", "Noise.")),
                            new Information(true, "Letters were sent."), null, null, null, null, null, null,
                            List.of("The claimants rely on ground 8."), null));
        PaperClaimReviewRequest withoutTotal = new PaperClaimReviewRequest(answers.propertyAddress(),
            answers.legislativeCountry(), answers.claimant(), null, answers.claimantType(), answers.defendants(),
            answers.tenancy(), answers.rent(), answers.dailyRate(), "", answers.grounds(), null, null, null, null,
            null, answers.particulars());

        // When
        List<String> notes = PaperClaimCaseNote.notes(withoutTotal);

        // Then
        assertThat(notes).singleElement().isEqualTo("""
            Paper claim: answers with no online field:
            N119 4.1, reason not for a ground: The claimants rely on ground 8.
            N119 4.1, reason for ground %s, which was not chosen: Noise.
            N119 5, Steps already taken to recover any arrears: Letters were sent.""".strip().formatted(
            PaperGroundReasons.labelOf(PaperGrounds.Family.ASSURED_PRIVATE_LANDLORD, "GROUND_14")));
    }

    @Test
    void shouldSummariseTheScheduleOfArrearsWithoutItsRows() {
        // Given
        PaperClaimReviewRequest answers = withFees(PaperScanFixtures.validAnswers(), null).withParticulars(
            new Particulars(null, null, null, null, null, null, null,
                            new Arrears("2026-12-01", "4075.00", new ArrearsSchedule(
                                19, "2026-01-01", "2026-12-01", "10500.00", "4000.00", "6500.00", 18))));

        // When
        List<String> notes = PaperClaimCaseNote.notes(answers);

        // Then
        assertThat(notes).singleElement().isEqualTo("""
            Paper claim: answers with no online field:
            Schedule of rent arrears attached to the claim (scan page 18): 19 entries from 1 January 2026 to \
            1 December 2026, £10500.00 due, £4000.00 paid, balance £6500.00. Arrears when the notice was served: \
            £4075.00""".strip());
    }

    @Test
    void shouldKeepADemotionAndSuspensionOnlyWhenTheOnlineClaimDoesNotAskForOneForTheClaim() {
        // Given
        Particulars particulars = new Particulars(null, null, null, null, null, null,
            new Alternatives(true, true, "SECTION_82A_2", "SECTION_121A", true, "Handed over.", "Noise.", "Damage."),
            null);
        PaperClaimReviewRequest base = withFees(PaperScanFixtures.validAnswers(), null);
        PaperClaimReviewRequest privateLandlord = base.withParticulars(particulars);
        PaperClaimReviewRequest social = base.withClaimantType("PROVIDER_OF_SOCIAL_HOUSING")
            .withParticulars(particulars);

        // Then
        assertThat(PaperClaimCaseNote.notes(privateLandlord)).singleElement().isEqualTo("""
            Paper claim: answers with no online field:
            N119 11 and 14, Claim for demotion of tenancy, made under Section 82A(2) of the Housing Act 1985
            N119 13, Statement of express terms served: Yes. Handed over.
            N119 14, Demotion of tenancy, details of the conduct alleged: Noise.
            N119 11 and 14, Claim for an order suspending the right to buy, made under Section 121A of the Housing \
            Act 1985
            N119 14, Suspension of the right to buy, details of the conduct alleged: Damage.""".strip());
        assertThat(PaperClaimCaseNote.notes(social)).isEmpty();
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
