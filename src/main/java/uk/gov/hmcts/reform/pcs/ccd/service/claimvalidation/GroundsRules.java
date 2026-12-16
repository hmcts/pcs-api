package uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation;

import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * The rules for the grounds of a claim: at least one ground, an estate management ground when section 160 is
 * claimed, and the details of an "Other" ground.
 */
public final class GroundsRules {

    public static final String GROUNDS = "grounds";
    public static final String ESTATE_MANAGEMENT_GROUNDS = "estateManagementGrounds";

    private GroundsRules() {
    }

    public static boolean hasAtLeastOneGround(Collection<?>... grounds) {
        return Stream.of(grounds).anyMatch(chosen -> !CollectionUtils.isEmpty(chosen));
    }

    /**
     * At least one ground, and an estate management ground with section 160. Nothing is checked after a missing
     * ground.
     */
    public static List<FieldProblem> walesGrounds(boolean anyGround, boolean section160,
                                                  Collection<?> estateManagementGrounds) {
        List<FieldProblem> problems = new ArrayList<>();
        if (!anyGround) {
            problems.add(FieldProblem.required(GROUNDS));
            return problems;
        }
        if (section160 && CollectionUtils.isEmpty(estateManagementGrounds)) {
            problems.add(FieldProblem.required(ESTATE_MANAGEMENT_GROUNDS));
        }
        return problems;
    }

    /**
     * The details of an "Other" ground: required when it is chosen, never longer than a reason.
     */
    public static List<FieldProblem> otherGroundDetails(String field, boolean otherChosen, String details) {
        List<FieldProblem> problems = new ArrayList<>();
        if (otherChosen) {
            FieldChecks.requireText(problems, field, details, ClaimFieldLimits.MEDIUM_TEXT);
        } else {
            FieldChecks.maxLength(problems, field, details, ClaimFieldLimits.MEDIUM_TEXT);
        }
        return problems;
    }

    /**
     * A reason for a ground that is asked for one.
     */
    public static List<FieldProblem> reason(String field, String reason) {
        List<FieldProblem> problems = new ArrayList<>();
        FieldChecks.requireText(problems, field, reason, ClaimFieldLimits.MEDIUM_TEXT);
        return problems;
    }

    public static boolean containsNull(Collection<?> chosen) {
        return chosen != null && chosen.stream().anyMatch(Objects::isNull);
    }
}
