package uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantType;

import static org.assertj.core.api.Assertions.assertThat;

class ClaimantNameRulesTest {

    @Test
    void shouldNeedTheFirstAndLastNameOfAnIndividual() {
        ClientClaimantDetails claimant = ClientClaimantDetails.builder()
            .clientClaimantType(ClientClaimantType.INDIVIDUAL).firstName(" ").organisationName("Ignored").build();

        assertThat(ClaimantNameRules.check(claimant))
            .containsExactly(FieldProblem.required("firstName"), FieldProblem.required("lastName"));
    }

    @Test
    void shouldNeedTheNameOfAnOrganisation() {
        AdditionalClaimantDetails claimant = AdditionalClaimantDetails.builder()
            .claimantType(AdditionalClaimantType.ORGANISATION).firstName("Ignored").build();

        assertThat(ClaimantNameRules.check(claimant)).containsExactly(FieldProblem.required("organisationName"));
    }

    @Test
    void shouldRefuseANameLongerThanItsColumnAndAFullNameThatWouldNotFitTheNameColumn() {
        ClientClaimantDetails claimant = ClientClaimantDetails.builder()
            .clientClaimantType(ClientClaimantType.INDIVIDUAL).firstName("x".repeat(61)).lastName("Smith").build();

        assertThat(ClaimantNameRules.check(claimant)).containsExactly(FieldProblem.tooLong("firstName"));

        claimant.setFirstName("x".repeat(30));
        claimant.setLastName("y".repeat(30));
        assertThat(ClaimantNameRules.check(claimant)).containsExactly(FieldProblem.tooLong("name"));

        claimant.setLastName("y".repeat(29));
        assertThat(ClaimantNameRules.check(claimant)).isEmpty();
    }
}
