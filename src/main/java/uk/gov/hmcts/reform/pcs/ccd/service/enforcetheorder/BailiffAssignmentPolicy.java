package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public final class BailiffAssignmentPolicy {

    private static final Set<EnforcementState> PERMITTED_STATES = EnumSet.of(
        EnforcementState.AWAITING_BAILIFF_ALLOCATION,
        EnforcementState.JUDICIAL_REFERRAL,
        EnforcementState.HEARING_READINESS,
        EnforcementState.PREPARE_FOR_HEARING_CONDUCT_HEARING,
        EnforcementState.AWAITING_SCHEDULING,
        EnforcementState.AWAITING_PROPERTY_VISIT,
        EnforcementState.AWAITING_ENFORCEMENT_OUTCOME
    );

    private BailiffAssignmentPolicy() {
    }

    public static boolean isEligible(EnforcementApplicationEntity application) {
        return application != null && application.getState() != null
            && PERMITTED_STATES.contains(application.getState())
            && application.getWarrantDetails() != null && application.getWarrantOfRestitutionDetails() == null
            && application.getWritDetails() == null && application.getWritOfRestitutionDetails() == null;
    }

    public static List<EnforcementApplicationEntity> eligibleApplications(PcsCaseEntity pcsCase) {
        if (pcsCase == null || pcsCase.getEnforcementApplications() == null) {
            return List.of();
        }
        return pcsCase.getEnforcementApplications().stream().filter(BailiffAssignmentPolicy::isEligible).toList();
    }
}
