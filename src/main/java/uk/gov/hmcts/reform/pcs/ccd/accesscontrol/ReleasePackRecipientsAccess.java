package uk.gov.hmcts.reform.pcs.ccd.accesscontrol;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.SetMultimap;
import uk.gov.hmcts.ccd.sdk.api.HasAccessControl;
import uk.gov.hmcts.ccd.sdk.api.HasRole;
import uk.gov.hmcts.ccd.sdk.api.Permission;

import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;

/**
 * Lets court staff tick and untick recipients, but not add or remove pack sections: CCD shows Add new for create
 * and Remove for delete, so neither is granted. ExUI checks IDAM roles, not AM roles, before letting a user edit an
 * existing collection item, so caseworker-pcs needs update as well.
 */
public class ReleasePackRecipientsAccess implements HasAccessControl {

    private static final Set<Permission> READ_UPDATE = Set.of(Permission.R, Permission.U);

    @Override
    public SetMultimap<HasRole, Permission> getGrants() {
        SetMultimap<HasRole, Permission> grants = HashMultimap.create();
        for (UserRole role : CASEWORKER_ROLES) {
            grants.putAll(role, READ_UPDATE);
        }
        grants.putAll(UserRole.PCS_CASE_WORKER, READ_UPDATE);
        return grants;
    }
}
