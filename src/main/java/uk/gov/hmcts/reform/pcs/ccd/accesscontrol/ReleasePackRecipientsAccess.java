package uk.gov.hmcts.reform.pcs.ccd.accesscontrol;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.SetMultimap;
import uk.gov.hmcts.ccd.sdk.api.HasAccessControl;
import uk.gov.hmcts.ccd.sdk.api.HasRole;
import uk.gov.hmcts.ccd.sdk.api.Permission;

/**
 * Lets court staff tick and untick recipients. ExUI checks IDAM roles, not AM roles, before letting a user edit
 * an existing collection item, so the event grants alone leave the recipient lists read-only.
 */
public class ReleasePackRecipientsAccess implements HasAccessControl {

    @Override
    public SetMultimap<HasRole, Permission> getGrants() {
        SetMultimap<HasRole, Permission> grants = HashMultimap.create();
        grants.put(UserRole.PCS_CASE_WORKER, Permission.R);
        grants.put(UserRole.PCS_CASE_WORKER, Permission.U);
        return grants;
    }
}
