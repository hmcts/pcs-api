package uk.gov.hmcts.reform.pcs.ccd.accesscontrol;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import uk.gov.hmcts.ccd.sdk.api.Permission;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationsTabAccessTest {

    private final NotificationsTabAccess underTest = new NotificationsTabAccess();

    @ParameterizedTest(name = "{0} should have read access")
    @MethodSource("rolesWithNotificationsAccess")
    void grantsReadAccessToCourtStaffAndJudges(UserRole role) {
        assertThat(underTest.getGrants().get(role)).containsExactly(Permission.R);
        assertThat(NotificationsTabAccess.canRead(List.of(role.getRole()))).isTrue();
    }

    @Test
    void grantsNoOtherRoles() {
        assertThat(underTest.getGrants().keySet())
            .containsExactlyInAnyOrder(rolesWithNotificationsAccess().toArray(UserRole[]::new));
        assertThat(NotificationsTabAccess.canRead(List.of(UserRole.CITIZEN.getRole(),
                                                          UserRole.PCS_CASE_WORKER.getRole()))).isFalse();
    }

    private static Stream<UserRole> rolesWithNotificationsAccess() {
        return Stream.of(
            UserRole.JUDGE,
            UserRole.FEE_PAID_JUDGE,
            UserRole.CIRCUIT_JUDGE,
            UserRole.LEADERSHIP_JUDGE,
            UserRole.HEARING_CENTRE_ADMIN,
            UserRole.HEARING_CENTRE_TEAM_LEADER,
            UserRole.CTSC_ADMIN,
            UserRole.CTSC_TEAM_LEADER,
            UserRole.WLU_ADMIN,
            UserRole.WLU_TEAM_LEADER
        );
    }
}
