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
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.RawWarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.WarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.riskassessment.RiskAssessmentRow;
import uk.gov.hmcts.reform.pcs.ccd.entity.BailiffNoteEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.renderer.model.BailiffNote;
import uk.gov.hmcts.reform.pcs.ccd.renderer.tabs.RiskAssessmentRenderer;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.PropertyAccessDetails.DIFFICULT_ACCESS_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.AdditionalInformation.ADDITIONAL_INFORMATION_SELECT_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.PeopleToEvict.EVICT_EVERYONE_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.RawWarrantDetails.SELECTED_DEFENDANTS_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.RawWarrantDetails.VULNERABLE_PEOPLE_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.WarrantDetails.DEFENDANTS_DOB_KNOWN_LABEL;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.WarrantDetails.RISK_TO_BAILIFF_LABEL;
import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

@Component
@RequiredArgsConstructor
public class RiskAssessmentView {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);
    private final RiskAssessmentRenderer renderer;
    private final EnforcementShowConditionsView enforcementShowConditionsView;
    private final UserRoleService userRoleService;

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity entity) {
        enforcementShowConditionsView.getRiskAssessmentApplication(entity)
            .ifPresent(application -> {
                Collection<String> roles = userRoleService.getCurrentUserCaseRoles(entity.getCaseReference()).roles();
                boolean claimantView = hasReadAccess(new RiskAssessmentClaimantAccess(), roles);
                if (claimantView || userRoleService.isCurrentUserInternal()) {
                    setRiskAssessment(pcsCase, application, claimantView);
                }
            });
    }

    private void setRiskAssessment(PCSCase pcsCase, EnforcementOrderEntity application, boolean claimantView) {
        String submittedDate = application.getStatementOfTruth().getCompletedDate()
            .atZone(ZoneOffset.UTC).withZoneSameInstant(UK_ZONE_ID).toLocalDate().format(DATE_FORMAT);
        List<RiskAssessmentRow> rows = buildRows(application.getEnforcementOrder());

        List<BailiffNote> bailiffNotes = getBailiffNotes(application, claimantView);

        pcsCase.setRiskAssessmentMarkdown(renderer.render(submittedDate, rows, bailiffNotes, claimantView));
    }

    private boolean hasReadAccess(HasAccessControl access, Collection<String> roles) {
        Set<String> profiles = access.getGrants().keySet().stream()
            .map(HasRole::getRole).collect(Collectors.toSet());
        return Arrays.stream(UserRole.values())
            .filter(role -> roles.contains(role.getRole()))
            .flatMap(role -> Arrays.stream(role.getAccessProfiles()))
            .anyMatch(profiles::contains);
    }

    private List<RiskAssessmentRow> buildRows(EnforcementOrder order) {
        List<RiskAssessmentRow> rows = new ArrayList<>();
        WarrantDetails warrant = order.getWarrantDetails();
        RawWarrantDetails raw = order.getRawWarrantDetails();
        if (warrant.getPeopleToEvict() != null) {
            VerticalYesNo evictEveryone = warrant.getPeopleToEvict().getEvictEveryone();
            addAnswer(rows, EVICT_EVERYONE_LABEL, evictEveryone, List.of());
            addSelectedDefendants(rows, raw, evictEveryone);
        }
        addAnswer(rows, DEFENDANTS_DOB_KNOWN_LABEL, warrant.getDefendantsDOBKnown(),
                  warrant.getDefendantsDOBKnown() == VerticalYesNo.YES && warrant.getDefendantsDOB() != null
                      ? details(warrant.getDefendantsDOB().getDefendantsDOBDetails()) : List.of());
        addAnswer(rows, RISK_TO_BAILIFF_LABEL,
                  warrant.getAnyRiskToBailiff(), selectedRisks(warrant));
        addVulnerability(rows, raw);
        if (warrant.getPropertyAccessDetails() != null) {
            var access = warrant.getPropertyAccessDetails();
            addAnswer(rows, DIFFICULT_ACCESS_LABEL, access.getIsDifficultToAccessProperty(),
                      access.getIsDifficultToAccessProperty() == VerticalYesNo.YES
                          ? details(access.getClarificationOnAccessDifficultyText()) : List.of());
        }
        if (warrant.getAdditionalInformation() != null) {
            var additional = warrant.getAdditionalInformation();
            addAnswer(rows, ADDITIONAL_INFORMATION_SELECT_LABEL,
                      additional.getAdditionalInformationSelect(),
                      additional.getAdditionalInformationSelect() == VerticalYesNo.YES
                          ? details(additional.getAdditionalInformationDetails()) : List.of());
        }
        return rows;
    }

    private void addSelectedDefendants(List<RiskAssessmentRow> rows, RawWarrantDetails raw,
                                       VerticalYesNo evictEveryone) {
        if (evictEveryone != VerticalYesNo.NO || raw == null || raw.getSelectedDefendants() == null
            || raw.getSelectedDefendants().getValue() == null) {
            return;
        }
        List<String> names = raw.getSelectedDefendants().getValue().stream()
            .map(DynamicStringListElement::getLabel)
            .filter(name -> name != null && !name.isBlank())
            .toList();
        if (!names.isEmpty()) {
            rows.add(new RiskAssessmentRow(SELECTED_DEFENDANTS_LABEL, names.getFirst(),
                                           names.subList(1, names.size())));
        }
    }

    private List<String> selectedRisks(WarrantDetails warrant) {
        if (warrant.getAnyRiskToBailiff() != YesNoNotSure.YES || warrant.getRiskCategories() == null) {
            return List.of();
        }
        List<String> risks = new ArrayList<>();
        Arrays.stream(RiskCategory.values())
            .filter(warrant.getRiskCategories()::contains)
            .forEach(category -> {
                risks.add(category.getLabel());
                risks.addAll(details(riskDescription(category, warrant.getRiskDetails())));
            });
        return risks;
    }

    private String riskDescription(RiskCategory category, RiskDetails riskDetails) {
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

    private void addVulnerability(List<RiskAssessmentRow> rows, RawWarrantDetails raw) {
        if (raw != null) {
            List<String> vulnerabilityDetails = new ArrayList<>();
            if (raw.getVulnerablePeoplePresent() == YesNoNotSure.YES && raw.getVulnerableAdultsChildren() != null) {
                var vulnerable = raw.getVulnerableAdultsChildren();
                if (vulnerable.getVulnerableCategory() != null) {
                    vulnerabilityDetails.add(vulnerable.getVulnerableCategory().getLabel());
                }
                vulnerabilityDetails.addAll(details(vulnerable.getVulnerableReasonText()));
            }
            addAnswer(rows, VULNERABLE_PEOPLE_LABEL, raw.getVulnerablePeoplePresent(),
                      vulnerabilityDetails);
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

    private List<BailiffNote> getBailiffNotes(EnforcementOrderEntity application, boolean claimantView) {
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
