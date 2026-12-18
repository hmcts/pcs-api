package uk.gov.hmcts.reform.pcs.ccd.accesscontrol;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.SetMultimap;
import uk.gov.hmcts.ccd.sdk.api.HasAccessControl;
import uk.gov.hmcts.ccd.sdk.api.HasRole;
import uk.gov.hmcts.ccd.sdk.api.Permission;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;

/**
 * The scan of a paper claim and what was read from it: internal users read it, the caseworkers who create a case from
 * a paper claim write it to upload the scan, and the creator of the case reads and updates it.
 */
public class PaperScanAccess implements HasAccessControl {

    @Override
    public SetMultimap<HasRole, Permission> getGrants() {
        SetMultimap<HasRole, Permission> grants = HashMultimap.create(AccessGrants.internalReadAccess());
        for (UserRole role : CASEWORKER_ROLES) {
            grants.putAll(role, Permission.CRU);
        }
        grants.putAll(UserRole.CREATOR, Permission.CRU);
        return grants;
    }
}
