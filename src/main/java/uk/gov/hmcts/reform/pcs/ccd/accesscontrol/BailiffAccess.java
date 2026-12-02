package uk.gov.hmcts.reform.pcs.ccd.accesscontrol;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.SetMultimap;
import uk.gov.hmcts.ccd.sdk.api.HasAccessControl;
import uk.gov.hmcts.ccd.sdk.api.HasRole;
import uk.gov.hmcts.ccd.sdk.api.Permission;

import java.util.Arrays;

/** Reusable field policy; events must explicitly grant their own bailiff permissions. */
public class BailiffAccess implements HasAccessControl {

    @Override
    public SetMultimap<HasRole, Permission> getGrants() {
        SetMultimap<HasRole, Permission> grants = HashMultimap.create();
        Arrays.stream(BailiffRoles.BAILIFF_ROLES).forEach(
            userRole -> grants.putAll(userRole, Permission.CRU)
        );
        return grants;
    }
}
