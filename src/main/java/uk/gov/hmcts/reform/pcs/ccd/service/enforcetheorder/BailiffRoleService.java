package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.am.RoleAssignment;
import uk.gov.hmcts.reform.pcs.am.RoleAssignmentApi;
import uk.gov.hmcts.reform.pcs.am.RoleAssignmentResponse;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.exception.StaffLookupException;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;

/** Looks up the selected bailiff's role, not the current user's, using the system user token. */
@Service
@Slf4j
public class BailiffRoleService {

    private final RoleAssignmentApi roleAssignmentApi;
    private final AuthTokenGenerator serviceTokens;
    private final IdamTokenProvider systemTokens;
    private final Clock utcClock;

    public BailiffRoleService(RoleAssignmentApi roleAssignmentApi, AuthTokenGenerator serviceTokens,
                             @Qualifier("systemUpdateUserTokenProvider") IdamTokenProvider systemTokens,
                             Clock utcClock) {
        this.roleAssignmentApi = roleAssignmentApi;
        this.serviceTokens = serviceTokens;
        this.systemTokens = systemTokens;
        this.utcClock = utcClock;
    }

    public Optional<String> findRole(String idamId) {
        RoleAssignmentResponse response;
        try {
            response = roleAssignmentApi.getRoles(serviceTokens.generate(), systemTokens.getAuthToken(), idamId);
        } catch (RuntimeException ex) {
            log.warn("Unable to look up the selected staff role: {}", ex.getClass().getSimpleName());
            throw new StaffLookupException("Unable to retrieve the selected bailiff's role");
        }
        if (response == null || response.getRoleAssignment() == null) {
            return Optional.empty();
        }
        var now = LocalDateTime.ofInstant(utcClock.instant(), ZoneOffset.UTC);
        return response.getRoleAssignment().stream()
            .filter(Objects::nonNull)
            .filter(role -> idamId.equalsIgnoreCase(role.getActorId()))
            .filter(role -> "ORGANISATION".equals(role.getRoleType()))
            .filter(role -> "ADMIN".equals(role.getRoleCategory()))
            .filter(role -> "STANDARD".equals(role.getGrantType()) || "BASIC".equals(role.getGrantType()))
            .filter(role -> role.getAttributes() != null && "PCS".equals(role.getAttributes().getJurisdiction()))
            .filter(role -> role.getBeginTime() == null || !role.getBeginTime().isAfter(now))
            .filter(role -> role.getEndTime() == null || role.getEndTime().isAfter(now))
            .map(RoleAssignment::getRoleName)
            .filter(UserRole.BAILIFF_ADMIN.getRole()::equals)
            .findFirst();
    }
}
