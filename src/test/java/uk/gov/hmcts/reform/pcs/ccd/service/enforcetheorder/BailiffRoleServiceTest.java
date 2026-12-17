package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.am.RoleAssignment;
import uk.gov.hmcts.reform.pcs.am.RoleAssignmentApi;
import uk.gov.hmcts.reform.pcs.am.RoleAssignmentAttributes;
import uk.gov.hmcts.reform.pcs.am.RoleAssignmentResponse;
import uk.gov.hmcts.reform.pcs.exception.StaffLookupException;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BailiffRoleServiceTest {

    private static final String SELECTED_ID = "selected-bailiff";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 15, 12, 0);
    @Mock
    private RoleAssignmentApi api;
    @Mock
    private AuthTokenGenerator serviceTokens;
    @Mock
    private IdamTokenProvider systemTokens;
    private BailiffRoleService service;

    @BeforeEach
    void setUp() {
        service = new BailiffRoleService(api, serviceTokens, systemTokens,
            Clock.fixed(Instant.parse("2026-12-15T12:00:00Z"), ZoneOffset.UTC));
        when(serviceTokens.generate()).thenReturn("service-token");
        when(systemTokens.getAuthToken()).thenReturn("Bearer system-token");
    }

    @Test
    void resolvesTheSelectedPersonsActivePcsRoleWithSystemAuthentication() {
        var otherRole = validRole();
        otherRole.setRoleName("hmcts-admin");
        respond(List.of(otherRole, validRole()));
        assertThat(service.findRole(SELECTED_ID)).contains("bailiff-admin");
        verify(api).getRoles("service-token", "Bearer system-token", SELECTED_ID);
    }

    @ParameterizedTest
    @MethodSource("ineligibleAssignments")
    void doesNotUseAnotherPersonsExpiredOrUnrelatedRole(Consumer<RoleAssignment> change) {
        var role = validRole();
        change.accept(role);
        respond(List.of(role));
        assertThat(service.findRole(SELECTED_ID)).isEmpty();
    }

    static Stream<Consumer<RoleAssignment>> ineligibleAssignments() {
        return Stream.of(
            role -> role.setActorId("operator"),
            role -> role.setRoleType("CASE"),
            role -> role.setRoleCategory("JUDICIAL"),
            role -> role.setGrantType("SPECIFIC"),
            role -> role.getAttributes().setJurisdiction("CIVIL"),
            role -> role.setAttributes(null),
            role -> role.setBeginTime(NOW.plusSeconds(1)),
            role -> role.setEndTime(NOW),
            role -> role.setRoleName("bailiff-manager")
        );
    }

    @Test
    void acceptsAnAllocationRoleWithinItsEffectiveDates() {
        var role = validRole();
        role.setBeginTime(NOW);
        role.setEndTime(NOW.plusSeconds(1));
        respond(List.of(role));
        assertThat(service.findRole(SELECTED_ID)).contains("bailiff-admin");
    }

    @Test
    void missingAssignmentsHaveNoRole() {
        when(api.getRoles("service-token", "Bearer system-token", SELECTED_ID))
            .thenReturn(RoleAssignmentResponse.builder().build());
        assertThat(service.findRole(SELECTED_ID)).isEmpty();
    }

    @Test
    void doesNotExposeUpstreamErrorDetails() {
        when(api.getRoles("service-token", "Bearer system-token", SELECTED_ID))
            .thenThrow(new IllegalStateException("private upstream details"));
        assertThatThrownBy(() -> service.findRole(SELECTED_ID))
            .isInstanceOf(StaffLookupException.class).hasMessageNotContaining("private").hasNoCause();
    }

    private void respond(List<RoleAssignment> roles) {
        when(api.getRoles("service-token", "Bearer system-token", SELECTED_ID))
            .thenReturn(RoleAssignmentResponse.builder().roleAssignment(roles).build());
    }

    private static RoleAssignment validRole() {
        return RoleAssignment.builder().actorId(SELECTED_ID).roleType("ORGANISATION")
            .roleName("bailiff-admin").roleCategory("ADMIN").grantType("STANDARD")
            .attributes(RoleAssignmentAttributes.builder().jurisdiction("PCS").build()).build();
    }
}
