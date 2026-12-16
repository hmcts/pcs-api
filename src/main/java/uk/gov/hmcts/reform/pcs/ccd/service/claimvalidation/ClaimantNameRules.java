package uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation;

import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactDetails;

import java.util.ArrayList;
import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.FieldChecks.maxLength;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.FieldChecks.requireText;

/**
 * The name of a claimant or additional claimant whose individual-or-organisation answer is given: a first and last
 * name for an individual, an organisation name otherwise.
 */
public final class ClaimantNameRules {

    public static final String FIRST_NAME = "firstName";
    public static final String LAST_NAME = "lastName";
    public static final String ORGANISATION_NAME = "organisationName";
    // The individual's "First Last", which the party's name column holds
    public static final String FULL_NAME = "name";

    private ClaimantNameRules() {
    }

    public static List<FieldProblem> check(ClaimantContactDetails claimant) {
        List<FieldProblem> problems = new ArrayList<>();
        if (claimant.isOrganisation()) {
            requireText(problems, ORGANISATION_NAME, claimant.getOrganisationName(), ClaimFieldLimits.NAME);
            return problems;
        }
        requireText(problems, FIRST_NAME, claimant.getFirstName(), ClaimFieldLimits.NAME);
        requireText(problems, LAST_NAME, claimant.getLastName(), ClaimFieldLimits.NAME);
        if (problems.isEmpty()) {
            maxLength(problems, FULL_NAME, claimant.getFirstName() + " " + claimant.getLastName(),
                      ClaimFieldLimits.NAME);
        }
        return problems;
    }
}
