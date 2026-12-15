package uk.gov.hmcts.reform.pcs.ccd.accesscontrol;

import com.google.common.collect.SetMultimap;
import uk.gov.hmcts.ccd.sdk.api.HasAccessControl;
import uk.gov.hmcts.ccd.sdk.api.HasRole;
import uk.gov.hmcts.ccd.sdk.api.Permission;

/**
 * Read access to the claim fee for everyone who reads the case: the parties, including a citizen claimant as the
 * case's creator, and the judges and court staff who see the payment history.
 */
public class ClaimFeeReadAccess implements HasAccessControl {

    @Override
    public SetMultimap<HasRole, Permission> getGrants() {
        return AccessGrants.claimFeeReadAccess();
    }
}
