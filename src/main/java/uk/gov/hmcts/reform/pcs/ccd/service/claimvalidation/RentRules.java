package uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation;

import java.util.ArrayList;
import java.util.List;

/**
 * The rules for rent paid at fixed intervals ("every 3 weeks"): a count of at least one, and the unit, whenever
 * the interval is needed.
 */
public final class RentRules {

    public static final String INTERVAL_COUNT = "rentIntervalCount";
    public static final String INTERVAL_UNIT = "rentIntervalUnit";

    private RentRules() {
    }

    /**
     * The interval of rent paid at fixed intervals. The daily rent is worked out from any count given, so a count
     * under 1 is refused even when the interval is not needed.
     */
    public static List<FieldProblem> fixedInterval(boolean intervalNeeded, Integer count, Object unit) {
        List<FieldProblem> problems = new ArrayList<>();
        if (intervalNeeded && count == null || count != null && count < 1) {
            problems.add(FieldProblem.required(INTERVAL_COUNT));
        }
        if (intervalNeeded && unit == null) {
            problems.add(FieldProblem.required(INTERVAL_UNIT));
        }
        return problems;
    }
}
