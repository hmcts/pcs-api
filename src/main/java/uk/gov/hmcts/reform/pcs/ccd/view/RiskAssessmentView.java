package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.HasAccessControl;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;
import uk.gov.hmcts.ccd.sdk.api.HasRole;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.RiskAssessmentClaimantAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.YesNoNotSure;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.riskassessment.RiskAssessmentRow;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.RiskProfileEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.SelectedDefendantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.renderer.tabs.RiskAssessmentRenderer;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.PropertyAccessDetails.DIFFICULT_ACCESS_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.AdditionalInformation.ADDITIONAL_INFORMATION_SELECT_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.PeopleToEvict.EVICT_EVERYONE_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.RawWarrantDetails.SELECTED_DEFENDANTS_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.RawWarrantDetails.VULNERABLE_PEOPLE_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.WarrantDetails.DEFENDANTS_DOB_KNOWN_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.WarrantDetails.RISK_TO_BAILIFF_LABEL;

@Component
@RequiredArgsConstructor
public class RiskAssessmentView {

    private final RiskAssessmentRenderer renderer;
    private final EnforcementShowConditionsView enforcementShowConditionsView;
    private final UserRoleService userRoleService;
    private final PartyService partyService;

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity entity) {
        enforcementShowConditionsView.getWarrantApplicationForRiskAssessment(entity)
            .ifPresent(application -> {
                Collection<String> roles = userRoleService.getCurrentUserCaseRoles(entity.getCaseReference()).roles();
                boolean claimantView = hasReadAccess(new RiskAssessmentClaimantAccess(), roles);
                if (claimantView || userRoleService.isCurrentUserInternal()) {
                    setRiskAssessment(pcsCase, application, claimantView);
                }
            });
    }

    private void setRiskAssessment(PCSCase pcsCase, EnforcementApplicationEntity application, boolean claimantView) {
        Instant submittedDate = application.getStatementOfTruth().getCompletedDate().toInstant(ZoneOffset.UTC);
        List<RiskAssessmentRow> rows = buildRows(application);
        pcsCase.setRiskAssessmentMarkdown(renderer.render(submittedDate, rows, claimantView));
    }

    private boolean hasReadAccess(HasAccessControl access, Collection<String> roles) {
        Set<String> profiles = access.getGrants().keySet().stream()
            .map(HasRole::getRole).collect(Collectors.toSet());
        return Arrays.stream(UserRole.values())
            .filter(role -> roles.contains(role.getRole()))
            .flatMap(role -> Arrays.stream(role.getAccessProfiles()))
            .anyMatch(profiles::contains);
    }

    private List<RiskAssessmentRow> buildRows(EnforcementApplicationEntity application) {
        List<RiskAssessmentRow> rows = new ArrayList<>();
        WarrantEntity warrant = application.getWarrantDetails();
        addAnswer(rows, EVICT_EVERYONE_LABEL, warrant.getEvictEveryone(), List.of());
        addSelectedDefendants(rows, application);
        addAnswer(rows, DEFENDANTS_DOB_KNOWN_LABEL, warrant.getDefendantsDOBKnown(), List.of());
        if (warrant.getDefendantsDOBKnown() == VerticalYesNo.YES) {
            addTextAnswer(rows, "What are the defendants’ dates of birth?", warrant.getDefendantsDOBDetails());
        }
        RiskProfileEntity risk = application.getRiskProfileDetails();
        if (risk != null) {
            addAnswer(rows, RISK_TO_BAILIFF_LABEL, risk.getAnyRiskToBailiff(), List.of());
            addRiskRows(rows, risk);
            addAnswer(rows, VULNERABLE_PEOPLE_LABEL, risk.getVulnerablePeoplePresent(),
                      risk.getVulnerablePeoplePresent() == YesNoNotSure.YES
                          ? details(risk.getVulnerableReasonText()) : List.of());
        }
        addAnswer(rows, DIFFICULT_ACCESS_LABEL, warrant.getIsDifficultToAccessProperty(),
                  warrant.getIsDifficultToAccessProperty() == VerticalYesNo.YES
                      ? details(warrant.getClarificationOnAccessDifficultyText()) : List.of());
        addAnswer(rows, ADDITIONAL_INFORMATION_SELECT_LABEL, warrant.getAdditionalInformationSelect(),
                  warrant.getAdditionalInformationSelect() == VerticalYesNo.YES
                      ? details(warrant.getAdditionalInformationDetails()) : List.of());
        return rows;
    }

    private void addSelectedDefendants(List<RiskAssessmentRow> rows, EnforcementApplicationEntity application) {
        if (application.getWarrantDetails().getEvictEveryone() != VerticalYesNo.NO) {
            return;
        }
        List<String> names = application.getSelectedDefendants().stream()
            .map(SelectedDefendantEntity::getParty)
            .map(partyService::getPartyName)
            .toList();
        if (!names.isEmpty()) {
            rows.add(new RiskAssessmentRow(SELECTED_DEFENDANTS_LABEL, names.getFirst(),
                                           names.subList(1, names.size())));
        }
    }

    private void addRiskRows(List<RiskAssessmentRow> rows, RiskProfileEntity risk) {
        if (risk.getAnyRiskToBailiff() != YesNoNotSure.YES || risk.getRiskCategories() == null) {
            return;
        }
        List<RiskCategory> categories = Arrays.stream(RiskCategory.values())
            .filter(risk.getRiskCategories()::contains)
            .toList();
        if (categories.isEmpty()) {
            return;
        }
        List<String> labels = categories.stream()
            .map(category -> category == RiskCategory.AGENCY_VISITS
                ? "Police or social services visits to the property" : category.getLabel())
            .toList();
        rows.add(new RiskAssessmentRow("What kind of risks do they pose to the bailiff?",
                                       labels.getFirst(), labels.subList(1, labels.size())));
        categories.forEach(category -> addTextAnswer(rows, category.getText(), riskDescription(category, risk)));
    }

    private String riskDescription(RiskCategory category, RiskProfileEntity riskDetails) {
        if (riskDetails == null) {
            return null;
        }
        return switch (category) {
            case VIOLENT_OR_AGGRESSIVE -> riskDetails.getViolentDetails();
            case FIREARMS_POSSESSION -> riskDetails.getFirearmsDetails();
            case CRIMINAL_OR_ANTISOCIAL -> riskDetails.getCriminalDetails();
            case VERBAL_OR_WRITTEN_THREATS -> riskDetails.getVerbalThreatsDetails();
            case PROTEST_GROUP_MEMBER -> riskDetails.getProtestGroupDetails();
            case AGENCY_VISITS -> riskDetails.getPoliceSocialServicesDetails();
            case AGGRESSIVE_ANIMALS -> riskDetails.getAnimalsDetails();
        };
    }

    private void addTextAnswer(List<RiskAssessmentRow> rows, String question, String answer) {
        if (answer != null && !answer.isBlank()) {
            rows.add(new RiskAssessmentRow(question, answer, List.of()));
        }
    }

    private void addAnswer(List<RiskAssessmentRow> rows, String question, HasLabel answer, List<String> details) {
        if (answer != null) {
            rows.add(new RiskAssessmentRow(question, answer.getLabel(), details));
        }
    }

    private List<String> details(String value) {
        return value == null || value.isBlank() ? List.of() : List.of(value);
    }
}
