package uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation;

import org.apache.commons.lang3.StringUtils;

import java.time.LocalDate;
import java.util.List;

/**
 * The checks the claim rules are made of, each adding a {@link FieldProblem} when the answer fails it.
 */
public final class FieldChecks {

    private FieldChecks() {
    }

    public static void requireText(List<FieldProblem> problems, String field, String value, int max) {
        if (StringUtils.isBlank(value)) {
            problems.add(FieldProblem.required(field));
        } else {
            maxLength(problems, field, value, max);
        }
    }

    public static void requirePresent(List<FieldProblem> problems, String field, String value) {
        if (StringUtils.isBlank(value)) {
            problems.add(FieldProblem.required(field));
        }
    }

    public static void requireValue(List<FieldProblem> problems, String field, Object value) {
        if (value == null) {
            problems.add(FieldProblem.required(field));
        }
    }

    public static void maxLength(List<FieldProblem> problems, String field, String value, int max) {
        if (isTooLong(value, max)) {
            problems.add(FieldProblem.tooLong(field));
        }
    }

    public static boolean isTooLong(String value, int max) {
        return value != null && value.length() > max;
    }

    public static void requirePastDate(List<FieldProblem> problems, String field, LocalDate date, LocalDate today) {
        if (date == null) {
            problems.add(FieldProblem.required(field));
        } else {
            pastDate(problems, field, date, today);
        }
    }

    public static void pastDate(List<FieldProblem> problems, String field, LocalDate date, LocalDate today) {
        if (isTodayOrLater(date, today)) {
            problems.add(FieldProblem.notInPast(field));
        }
    }

    public static boolean isTodayOrLater(LocalDate date, LocalDate today) {
        return date != null && !date.isBefore(today);
    }
}
