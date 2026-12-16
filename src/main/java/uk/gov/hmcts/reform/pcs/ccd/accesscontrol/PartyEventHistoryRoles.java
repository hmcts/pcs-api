package uk.gov.hmcts.reform.pcs.ccd.accesscontrol;

import org.apache.commons.lang3.ArrayUtils;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;

/**
 * Who sees events raised by the parties (claim, response, applications, enforcement) in the
 * History tab: judiciary and CTSC/WLU admins, plus hearing centre staff who work the case.
 */
public final class PartyEventHistoryRoles {

    public static final UserRole[] PARTY_EVENT_HISTORY_ROLES = ArrayUtils.addAll(
        JUDICIAL_HISTORY_ROLES,
        UserRole.HEARING_CENTRE_ADMIN,
        UserRole.HEARING_CENTRE_TEAM_LEADER
    );

    private PartyEventHistoryRoles() {
    }
}
