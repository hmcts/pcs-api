package uk.gov.hmcts.reform.pcs.ccd.accesscontrol;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.SetMultimap;
import uk.gov.hmcts.ccd.sdk.api.HasRole;
import uk.gov.hmcts.ccd.sdk.api.Permission;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseNoteRoles.CASE_NOTE_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.BAILIFF;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.BAILIFF_ADMIN;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.BAILIFF_MANAGER;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.CITIZEN;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.CIRCUIT_JUDGE;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.CLAIMANT;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.CLAIMANT_SOLICITOR;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.CTSC_TEAM_LEADER;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.CREATOR;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.CTSC_ADMIN;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.DEFENDANT;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.DEFENDANT_SOLICITOR;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.FEE_PAID_JUDGE;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.GA_CLAIMANT_SOLICITOR;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.GA_DEFENDANT_SOLICITOR;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.HEARING_CENTRE_ADMIN;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.HEARING_CENTRE_TEAM_LEADER;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.JUDGE;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.LEADERSHIP_JUDGE;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.PCS_SOLICITOR;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.SYSTEM_USER;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.WLU_ADMIN;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole.WLU_TEAM_LEADER;

final class AccessGrants {

    static final UserRole[] PARTY_VISIBLE_ROLES = {
        CITIZEN,
        DEFENDANT,
        GA_DEFENDANT_SOLICITOR,
        PCS_SOLICITOR,
        CLAIMANT,
        GA_CLAIMANT_SOLICITOR,
        JUDGE,
        FEE_PAID_JUDGE,
        CIRCUIT_JUDGE,
        LEADERSHIP_JUDGE,
        HEARING_CENTRE_ADMIN,
        CTSC_ADMIN,
        WLU_ADMIN
    };

    static final UserRole[] JUDICIAL_READ_ROLES = {
        JUDGE,
        FEE_PAID_JUDGE,
        CIRCUIT_JUDGE,
        LEADERSHIP_JUDGE
    };

    // Court staff: hearing centre, CTSC and WLU admins and team leaders.
    static final UserRole[] STAFF_READ_ROLES = {
        HEARING_CENTRE_ADMIN,
        HEARING_CENTRE_TEAM_LEADER,
        CTSC_ADMIN,
        CTSC_TEAM_LEADER,
        WLU_ADMIN,
        WLU_TEAM_LEADER
    };

    static final UserRole[] NOTIFICATIONS_READ_ROLES = {
        JUDGE,
        FEE_PAID_JUDGE,
        CIRCUIT_JUDGE,
        LEADERSHIP_JUDGE,
        HEARING_CENTRE_ADMIN,
        HEARING_CENTRE_TEAM_LEADER,
        CTSC_ADMIN,
        CTSC_TEAM_LEADER,
        WLU_ADMIN,
        WLU_TEAM_LEADER
    };

    static final UserRole[] INTERNAL_READ_ROLES = {
        JUDGE,
        FEE_PAID_JUDGE,
        CIRCUIT_JUDGE,
        LEADERSHIP_JUDGE,
        HEARING_CENTRE_ADMIN,
        CTSC_ADMIN,
        WLU_ADMIN
    };

    static final UserRole[] PAYMENT_HISTORY_READ_ROLES = {
        JUDGE,
        FEE_PAID_JUDGE,
        CIRCUIT_JUDGE,
        LEADERSHIP_JUDGE,
        HEARING_CENTRE_TEAM_LEADER,
        HEARING_CENTRE_ADMIN,
        CTSC_TEAM_LEADER,
        CTSC_ADMIN,
        WLU_TEAM_LEADER,
        WLU_ADMIN
    };

    // The claimant side only: the claim's creator (the citizen claimant or the legal representative who made it)
    // and the claimant and claimant solicitor case roles
    static final UserRole[] CLAIM_FEE_CLAIMANT_ROLES = {
        CREATOR,
        CLAIMANT,
        CLAIMANT_SOLICITOR,
        GA_CLAIMANT_SOLICITOR
    };

    private AccessGrants() {
    }

    static SetMultimap<HasRole, Permission> partyVisibleReadAccess() {
        return readAccess(PARTY_VISIBLE_ROLES);
    }

    static SetMultimap<HasRole, Permission> judicialReadAccess() {
        return readAccess(JUDICIAL_READ_ROLES);
    }

    static SetMultimap<HasRole, Permission> internalReadAccess() {
        return readAccess(INTERNAL_READ_ROLES);
    }

    static SetMultimap<HasRole, Permission> internalUserReadAccess() {
        SetMultimap<HasRole, Permission> grants = internalReadAccess();
        addReadAccess(grants, BAILIFF, BAILIFF_ADMIN, BAILIFF_MANAGER);
        return grants;
    }

    static SetMultimap<HasRole, Permission> caseNoteReadAccess() {
        return readAccess(CASE_NOTE_ROLES);
    }

    static SetMultimap<HasRole, Permission> documentAccess() {
        SetMultimap<HasRole, Permission> grants = HashMultimap.create();
        grants.putAll(PCS_SOLICITOR, Permission.CR);
        grants.putAll(CITIZEN, Permission.CR);
        grants.putAll(DEFENDANT, Permission.CR);
        grants.putAll(CLAIMANT, Permission.CR);
        grants.putAll(CLAIMANT_SOLICITOR, Permission.CR);
        grants.putAll(GA_CLAIMANT_SOLICITOR, Permission.CR);
        grants.putAll(DEFENDANT_SOLICITOR, Permission.CR);
        grants.putAll(GA_DEFENDANT_SOLICITOR, Permission.CR);
        addReadAccess(grants, INTERNAL_READ_ROLES);
        grants.putAll(new InternalDocumentMoveAccess().getGrants());
        return grants;
    }

    static SetMultimap<HasRole, Permission> systemDocumentAccess() {
        return readAccess(SYSTEM_USER);
    }

    static SetMultimap<HasRole, Permission> caseLinkingAccess() {
        return internalReadAccess();
    }

    static SetMultimap<HasRole, Permission> claimFeeReadAccess() {
        SetMultimap<HasRole, Permission> grants = readAccess(CLAIM_FEE_CLAIMANT_ROLES);
        addReadAccess(grants, PAYMENT_HISTORY_READ_ROLES);
        return grants;
    }

    static SetMultimap<HasRole, Permission> paymentHistoryReadAccess() {
        return readAccess(PAYMENT_HISTORY_READ_ROLES);
    }

    static SetMultimap<HasRole, Permission> hearingTabReadAccess() {
        return readAccess(STAFF_READ_ROLES);
    }

    static SetMultimap<HasRole, Permission> notificationsTabReadAccess() {
        return readAccess(NOTIFICATIONS_READ_ROLES);
    }

    private static SetMultimap<HasRole, Permission> readAccess(UserRole... roles) {
        SetMultimap<HasRole, Permission> grants = HashMultimap.create();
        addReadAccess(grants, roles);
        return grants;
    }

    private static void addReadAccess(SetMultimap<HasRole, Permission> grants, UserRole... roles) {
        for (UserRole role : roles) {
            grants.put(role, Permission.R);
        }
    }
}
