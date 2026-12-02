package uk.gov.hmcts.reform.pcs.ccd.accesscontrol;

public final class BailiffRoles {

    public static final UserRole[] BAILIFF_ROLES = {
        UserRole.BAILIFF,
        UserRole.BAILIFF_ADMIN,
        UserRole.BAILIFF_MANAGER,
    };

    private BailiffRoles() {
    }
}
