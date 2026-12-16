package uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The rules for the tenancy, licence or occupation contract: it began before today.
 */
public final class TenancyRules {

    private TenancyRules() {
    }

    public static List<FieldProblem> startDate(String field, LocalDate startDate, LocalDate today) {
        List<FieldProblem> problems = new ArrayList<>();
        FieldChecks.pastDate(problems, field, startDate, today);
        return problems;
    }
}
