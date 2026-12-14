package uk.gov.hmcts.reform.pcs.ccd.accesscontrol;

import java.util.Collection;
import java.util.Set;

/** Who uploads translations: the Welsh Language Unit, and hearing centre staff for it. */
public final class TranslationRoles {

    public static final UserRole[] UPLOADERS = {
        UserRole.WLU_ADMIN,
        UserRole.WLU_TEAM_LEADER,
        UserRole.HEARING_CENTRE_ADMIN,
        UserRole.HEARING_CENTRE_TEAM_LEADER,
    };

    private static final Set<String> UPLOADER_ROLES = Set.of(UserRole.WLU_ADMIN.getRole(),
        UserRole.WLU_TEAM_LEADER.getRole(), UserRole.HEARING_CENTRE_ADMIN.getRole(),
        UserRole.HEARING_CENTRE_TEAM_LEADER.getRole());

    private TranslationRoles() {
    }

    public static boolean mayUpload(Collection<String> roles) {
        return roles.stream().anyMatch(UPLOADER_ROLES::contains);
    }
}
