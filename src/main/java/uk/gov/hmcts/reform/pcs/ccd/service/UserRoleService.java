package uk.gov.hmcts.reform.pcs.ccd.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.ccd.client.CaseAssignmentApi;
import uk.gov.hmcts.reform.ccd.client.model.CaseAssignmentUserRole;
import uk.gov.hmcts.reform.ccd.client.model.CaseAssignmentUserRolesResource;
import uk.gov.hmcts.reform.pcs.am.RoleAssignment;
import uk.gov.hmcts.reform.pcs.am.RoleAssignmentApi;
import uk.gov.hmcts.reform.pcs.am.RoleAssignmentResponse;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.time.Duration;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.BailiffRoles.BAILIFF_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;

@Service
public class UserRoleService {

    private static final Set<String> INTERNAL_ROLES = Stream.of(
        CASEWORKER_ROLES,
        JUDICIAL_HISTORY_ROLES,
        BAILIFF_ROLES
    ).flatMap(Arrays::stream).map(UserRole::getRole).collect(Collectors.toUnmodifiableSet());

    private static final Duration RAS_ROLE_CACHE_TTL = Duration.ofMinutes(1);

    /** Judges as IDAM and their role assignments name them. */
    private static final Set<String> JUDGE_ROLES = Set.of("judiciary", UserRole.JUDGE.getRole(),
        UserRole.FEE_PAID_JUDGE.getRole(), UserRole.CIRCUIT_JUDGE.getRole(), UserRole.LEADERSHIP_JUDGE.getRole());

    private final SecurityContextService securityContextService;
    private final AuthTokenGenerator authTokenGenerator;
    private final CaseAssignmentApi caseAssignmentApi;
    private final RoleAssignmentApi roleAssignmentApi;
    private final Cache<CacheKey, Set<String>> caseRoleCache;
    private final Cache<String, Set<String>> organisationalRoleCache;

    public UserRoleService(SecurityContextService securityContextService,
                           AuthTokenGenerator authTokenGenerator,
                           CaseAssignmentApi caseAssignmentApi,
                           RoleAssignmentApi roleAssignmentApi) {
        this.securityContextService = securityContextService;
        this.authTokenGenerator = authTokenGenerator;
        this.caseAssignmentApi = caseAssignmentApi;
        this.roleAssignmentApi = roleAssignmentApi;
        this.caseRoleCache = Caffeine.newBuilder()
            .expireAfterWrite(RAS_ROLE_CACHE_TTL)
            .build();
        this.organisationalRoleCache = Caffeine.newBuilder()
            .expireAfterWrite(RAS_ROLE_CACHE_TTL)
            .build();
    }

    public UserRoles getCurrentUserCaseRoles(long caseReference) {
        UserInfo currentUserDetails = securityContextService.getCurrentUserDetails();
        String currentUserId = currentUserDetails.getUid();

        Set<String> roles = new LinkedHashSet<>(safeRoles(currentUserDetails.getRoles()));
        if (!securityContextService.isSystemUser()) {
            roles.addAll(caseRoleCache.get(
                new CacheKey(caseReference, currentUserId),
                key -> getCaseRoles(key.caseReference(), key.userId())
            ));
            roles.addAll(getOrganisationalRoles(currentUserId));
        }

        return new UserRoles(securityContextService.toUserId(currentUserId), List.copyOf(roles));
    }

    /**
     * IDAM roles plus the current user's AM organisational role assignments, with no case in scope.
     * Callers that need to know what kind of user this is - rather than what they can do on one case
     * - can use this without paying for the per-case lookup.
     */
    public UserRoles getCurrentUserOrganisationalRoles() {
        UserInfo currentUserDetails = securityContextService.getCurrentUserDetails();
        String currentUserId = currentUserDetails.getUid();

        Set<String> roles = new LinkedHashSet<>(safeRoles(currentUserDetails.getRoles()));
        if (!securityContextService.isSystemUser()) {
            roles.addAll(getOrganisationalRoles(currentUserId));
        }

        return new UserRoles(securityContextService.toUserId(currentUserId), List.copyOf(roles));
    }

    public boolean isCurrentUserInternal() {
        return isInternalUser(getCurrentUserOrganisationalRoles().roles());
    }

    public static boolean isInternalUser(Collection<String> roles) {
        if (roles == null || roles.isEmpty()) {
            return false;
        }
        return Arrays.stream(UserRole.values())
            .filter(role -> roles.contains(role.getRole()))
            .flatMap(role -> Arrays.stream(role.getAccessProfiles()))
            .anyMatch(INTERNAL_ROLES::contains);
    }

    public boolean isJudge() {
        return getCurrentUserOrganisationalRoles().roles().stream().anyMatch(JUDGE_ROLES::contains);
    }

    private Set<String> getOrganisationalRoles(String userId) {
        return organisationalRoleCache.get(userId, this::getRoleAssignments);
    }

    private Set<String> getCaseRoles(Long caseId, String userId) {
        CaseAssignmentUserRolesResource caseAssignedUserRoles = caseAssignmentApi.getUserRoles(
            securityContextService.getCurrentUserAuthToken(),
            authTokenGenerator.generate(),
            List.of(String.valueOf(caseId)),
            List.of(userId)
        );

        if (caseAssignedUserRoles == null || caseAssignedUserRoles.getCaseAssignmentUserRoles() == null) {
            return Set.of();
        }

        return caseAssignedUserRoles.getCaseAssignmentUserRoles().stream()
            .map(CaseAssignmentUserRole::getCaseRole)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private Set<String> getRoleAssignments(String userId) {
        RoleAssignmentResponse roleAssignmentResponse = roleAssignmentApi.getRoles(
            authTokenGenerator.generate(),
            securityContextService.getCurrentUserAuthToken(),
            userId
        );

        if (roleAssignmentResponse == null || CollectionUtils.isEmpty(roleAssignmentResponse.getRoleAssignment())) {
            return Set.of();
        }

        return roleAssignmentResponse.getRoleAssignment().stream()
            .filter(UserRoleService::isNotSpecificGrantType)
            .map(RoleAssignment::getRoleName)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static Collection<String> safeRoles(Collection<String> roles) {
        return roles != null ? roles : List.of();
    }

    private static boolean isNotSpecificGrantType(RoleAssignment roleAssignment) {
        return !Objects.equals(roleAssignment.getGrantType(), "SPECIFIC");
    }

    private record CacheKey(long caseReference, String userId) {
    }
}
