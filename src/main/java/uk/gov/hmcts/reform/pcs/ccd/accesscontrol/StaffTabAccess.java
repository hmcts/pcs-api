package uk.gov.hmcts.reform.pcs.ccd.accesscontrol;

import com.google.common.collect.SetMultimap;
import uk.gov.hmcts.ccd.sdk.api.HasAccessControl;
import uk.gov.hmcts.ccd.sdk.api.HasRole;
import uk.gov.hmcts.ccd.sdk.api.Permission;

import java.util.Arrays;
import java.util.Collection;

/**
 * Read access for court staff only: hearing centre, CTSC and WLU admins and team leaders.
 */
public class StaffTabAccess implements HasAccessControl {

    public static boolean canRead(Collection<String> roles) {
        return Arrays.stream(AccessGrants.STAFF_READ_ROLES).anyMatch(role -> roles.contains(role.getRole()));
    }

    @Override
    public SetMultimap<HasRole, Permission> getGrants() {
        return AccessGrants.staffReadAccess();
    }
}
