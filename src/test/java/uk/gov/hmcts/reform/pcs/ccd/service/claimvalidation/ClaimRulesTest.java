package uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ClaimRulesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    @Test
    void shouldNeedATenancyToHaveBegunBeforeToday() {
        assertThat(TenancyRules.startDate("start", TODAY.minusDays(1), TODAY)).isEmpty();
        assertThat(TenancyRules.startDate("start", null, TODAY)).isEmpty();
        assertThat(TenancyRules.startDate("start", TODAY, TODAY)).containsExactly(FieldProblem.notInPast("start"));
        assertThat(TenancyRules.startDate("start", TODAY.plusDays(1), TODAY))
            .containsExactly(FieldProblem.notInPast("start"));
    }

    @Test
    void shouldNeedADocumentOnlyWhenTheClaimantCanUploadOne() {
        assertThat(DocumentRules.requiredWhen(true, "documents", List.of()))
            .containsExactly(FieldProblem.required("documents"));
        assertThat(DocumentRules.requiredWhen(true, "documents", List.of("a.pdf"))).isEmpty();
        assertThat(DocumentRules.requiredWhen(false, "documents", null)).isEmpty();
    }

    @Test
    void shouldNeedACountOfAtLeastOneAndAUnitForAFixedInterval() {
        assertThat(RentRules.fixedInterval(true, null, null)).containsExactly(
            FieldProblem.required("rentIntervalCount"), FieldProblem.required("rentIntervalUnit"));
        assertThat(RentRules.fixedInterval(false, null, null)).isEmpty();
        assertThat(RentRules.fixedInterval(false, 0, null)).containsExactly(FieldProblem.required("rentIntervalCount"));
        assertThat(RentRules.fixedInterval(true, 3, "WEEKS")).isEmpty();
    }

    @Test
    void shouldHoldEachTextLimitOnceForBothJourneys() {
        assertThat(TextAreaValidationService.EXTRA_SHORT_TEXT_LIMIT).isEqualTo(ClaimFieldLimits.NAME).isEqualTo(60);
        assertThat(TextAreaValidationService.SHORT_TEXT_LIMIT).isEqualTo(ClaimFieldLimits.SHORT_TEXT).isEqualTo(250);
        assertThat(TextAreaValidationService.MEDIUM_TEXT_LIMIT).isEqualTo(ClaimFieldLimits.MEDIUM_TEXT).isEqualTo(500);
        assertThat(TextAreaValidationService.LONG_TEXT_LIMIT).isEqualTo(ClaimFieldLimits.LONG_TEXT).isEqualTo(950);
        assertThat(TextAreaValidationService.EXTRA_LONG_TEXT_LIMIT).isEqualTo(ClaimFieldLimits.EXTRA_LONG_TEXT)
            .isEqualTo(6400);
    }

    @Test
    void shouldTreatTodayAsNotInThePast() {
        assertThat(FieldChecks.isTodayOrLater(TODAY, TODAY)).isTrue();
        assertThat(FieldChecks.isTodayOrLater(TODAY.minusDays(1), TODAY)).isFalse();
        assertThat(FieldChecks.isTodayOrLater(null, TODAY)).isFalse();
    }
}
