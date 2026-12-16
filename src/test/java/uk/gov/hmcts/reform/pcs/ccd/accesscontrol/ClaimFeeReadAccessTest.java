package uk.gov.hmcts.reform.pcs.ccd.accesscontrol;

import com.google.common.collect.SetMultimap;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.HasRole;
import uk.gov.hmcts.ccd.sdk.api.Permission;

import static org.assertj.core.api.Assertions.assertThat;

class ClaimFeeReadAccessTest {

    private final ClaimFeeReadAccess underTest = new ClaimFeeReadAccess();

    @Test
    void shouldGrantReadOnlyAccessToTheClaimantSideAndThePaymentHistoryStaff() {
        SetMultimap<HasRole, Permission> grants = underTest.getGrants();

        assertThat(grants.keySet()).containsExactlyInAnyOrder(
            UserRole.CREATOR, UserRole.CLAIMANT, UserRole.CLAIMANT_SOLICITOR, UserRole.GA_CLAIMANT_SOLICITOR,
            UserRole.JUDGE, UserRole.FEE_PAID_JUDGE, UserRole.CIRCUIT_JUDGE, UserRole.LEADERSHIP_JUDGE,
            UserRole.HEARING_CENTRE_TEAM_LEADER, UserRole.HEARING_CENTRE_ADMIN, UserRole.CTSC_TEAM_LEADER,
            UserRole.CTSC_ADMIN, UserRole.WLU_TEAM_LEADER, UserRole.WLU_ADMIN);
        assertThat(grants.values()).containsOnly(Permission.R);
    }

    @Test
    void shouldGiveTheDefendantsNoAccess() {
        SetMultimap<HasRole, Permission> grants = underTest.getGrants();

        assertThat(grants.keySet()).doesNotContain(UserRole.DEFENDANT, UserRole.DEFENDANT_SOLICITOR,
                                                   UserRole.GA_DEFENDANT_SOLICITOR, UserRole.CITIZEN,
                                                   UserRole.PCS_SOLICITOR);
    }
}
