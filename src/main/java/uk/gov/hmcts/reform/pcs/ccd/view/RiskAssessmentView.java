package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.HasAccessControl;
import uk.gov.hmcts.ccd.sdk.api.HasRole;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.RiskAssessmentClaimantAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.enforcementorder.EnforcementOrderMediator;
import uk.gov.hmcts.reform.pcs.ccd.entity.BailiffNoteEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.renderer.model.BailiffNote;
import uk.gov.hmcts.reform.pcs.ccd.renderer.tabs.RiskAssessmentRenderer;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class RiskAssessmentView {

    private static final Set<EnforcementState> RISK_ASSESSMENT_STATES = EnumSet.of(
        EnforcementState.CASE_PROGRESSION,
        EnforcementState.BREATHING_SPACE,
        EnforcementState.AWAITING_ENFORCEMENT_OUTCOME,
        EnforcementState.AWAITING_PROPERTY_VISIT,
        EnforcementState.AWAITING_SCHEDULING,
        EnforcementState.AWAITING_BAILIFF_ALLOCATION,
        EnforcementState.JUDICIAL_REFERRAL,
        EnforcementState.HEARING_READINESS,
        EnforcementState.PREPARE_FOR_HEARING_CONDUCT_HEARING,
        EnforcementState.CLOSED,
        EnforcementState.CASE_STAYED
    );

    private final RiskAssessmentRenderer renderer;
    private final UserRoleService userRoleService;
    private final EnforcementOrderMediator enforcementOrderMediator;

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        enforcementOrderMediator.getEnforcementOrder(pcsCaseEntity)
            .filter(RiskAssessmentView::isRiskAssessmentApplicable)
            .ifPresent(application -> {
                Collection<String> roles
                    = userRoleService.getCurrentUserCaseRoles(pcsCaseEntity.getCaseReference()).roles();
                boolean claimantView = hasReadAccess(new RiskAssessmentClaimantAccess(), roles);
                if (claimantView || userRoleService.isCurrentUserInternal()) {
                    setRiskAssessment(pcsCase, application, claimantView);
                }
            });
    }

    private static boolean isRiskAssessmentApplicable(EnforcementApplicationEntity enforcementApplication) {
        return RISK_ASSESSMENT_STATES.contains(enforcementApplication.getState());
    }

    private void setRiskAssessment(PCSCase pcsCase, EnforcementApplicationEntity application, boolean claimantView) {
        List<BailiffNote> bailiffNotes = getBailiffNotes(application, claimantView);
        pcsCase.setRiskAssessmentMarkdown(renderer.render(bailiffNotes, claimantView));
    }

    private boolean hasReadAccess(HasAccessControl access, Collection<String> roles) {
        Set<String> profiles = access.getGrants().keySet().stream()
            .map(HasRole::getRole).collect(Collectors.toSet());
        return Arrays.stream(UserRole.values())
            .filter(role -> roles.contains(role.getRole()))
            .flatMap(role -> Arrays.stream(role.getAccessProfiles()))
            .anyMatch(profiles::contains);
    }

    private List<BailiffNote> getBailiffNotes(EnforcementApplicationEntity application, boolean claimantView) {
        if (claimantView) {
            // Save a further fetch as claimants don't get to see the bailiff notes
            return List.of();
        }

        return application.getBailiffNotes().stream()
            .sorted(Comparator.comparing(BailiffNoteEntity::getCreatedOn).reversed())
            .map(bailiffNoteEntity -> {
                return new BailiffNote(
                    bailiffNoteEntity.getNote(),
                    bailiffNoteEntity.getCreatedOn(),
                    bailiffNoteEntity.getUser().getName()
                );
            })
            .toList();
    }
}
