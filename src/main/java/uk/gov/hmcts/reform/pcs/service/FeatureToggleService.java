package uk.gov.hmcts.reform.pcs.service;

import com.launchdarkly.sdk.LDContext;
import com.launchdarkly.sdk.LDValue;
import com.launchdarkly.sdk.server.LDClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.idam.IdamUserIds;
import uk.gov.hmcts.reform.pcs.idam.User;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.List;
import java.util.Optional;

@Service
public class FeatureToggleService {

    private static final String SERVICE_KEY = "pcs-api";

    private final LDClient ldClient;
    private final SecurityContextService securityContextService;
    private final LDContext context;

    public FeatureToggleService(LDClient ldClient,
                                SecurityContextService securityContextService,
                                @Value("${launchdarkly.env:default}") String environment) {
        this.ldClient = ldClient;
        this.securityContextService = securityContextService;
        this.context = context(environment);
    }

    /**
     * Evaluates the flag as pcs-api, or, for a per-user flag, as the signed-in user when there is one.
     * System identities and background work have no user to target, so they are evaluated as pcs-api.
     */
    public boolean isEnabled(FeatureFlag flag) {
        LDContext evaluated = flag.perUser()
            ? currentUser().map(this::userContext).orElse(context)
            : context;
        return ldClient.boolVariation(flag.key(), evaluated, flag.defaultValue());
    }

    public boolean isEnabledFor(FeatureFlag flag, String userId) {
        if (userId == null || userId.isBlank()) {
            return false;
        }
        return ldClient.boolVariation(flag.key(), userContext(userId, List.of()), flag.defaultValue());
    }

    private Optional<UserInfo> currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof User user)
            || securityContextService.isSystemUser() || securityContextService.isIdamSystemUser()) {
            return Optional.empty();
        }
        return Optional.ofNullable(user.getUserDetails())
            .filter(details -> details.getUid() != null && !details.getUid().isBlank());
    }

    private LDContext userContext(UserInfo user) {
        return userContext(IdamUserIds.normalise(user.getUid()), user.getRoles());
    }

    // Same shape as pcs-frontend's context (key = IDAM uid, roles under custom), so one targeting rule serves both.
    private LDContext userContext(String userId, List<String> roles) {
        var roleValues = LDValue.buildArray();
        if (roles != null) {
            roles.forEach(roleValues::add);
        }
        return LDContext.builder(userId)
            .set("environment", context.getValue("environment"))
            .set("custom", LDValue.buildObject().put("roles", roleValues.build()).build())
            .build();
    }

    // Anonymous service identity carrying the environment attribute for LD targeting; invariant, built once.
    private static LDContext context(String environment) {
        return LDContext.builder(SERVICE_KEY)
            .set("environment", environment)
            .anonymous(true)
            .build();
    }
}
