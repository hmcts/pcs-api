package uk.gov.hmcts.reform.pcs.ccd.accesscontrol;

import com.google.common.collect.SetMultimap;
import uk.gov.hmcts.ccd.sdk.api.HasAccessControl;
import uk.gov.hmcts.ccd.sdk.api.HasRole;
import uk.gov.hmcts.ccd.sdk.api.Permission;

/**
 * Read access to the claim fee for the claimant side (the claim's creator, citizen or legal representative, and
 * the claimant and claimant solicitor case roles) and the judges and court staff who see the payment history. The
 * defendants never see it, as it can hold the claimant's Help with Fees reference.
 */
public class ClaimFeeReadAccess implements HasAccessControl {

    @Override
    public SetMultimap<HasRole, Permission> getGrants() {
        return AccessGrants.claimFeeReadAccess();
    }
}
