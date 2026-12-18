package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.YesNoNotSure;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.RawWarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.WarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.RawWarrantRestDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.WarrantOfRestitutionDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.RiskProfileEntity;

import java.util.Set;

@Component
public class RiskDetailsMapper {

    public RiskProfileEntity toEntity(EnforcementApplicationEntity enforcementOrderEntity,
                                      EnforcementOrder enforcementOrder) {
        RiskProfileEntity riskProfileEntity = new RiskProfileEntity();
        riskProfileEntity.setEnfApplication(enforcementOrderEntity);

        SelectEnforcementType enforcementType =
                SelectEnforcementType.valueOf(
                        enforcementOrder.getChooseEnforcementType().getValueCode());
        switch (enforcementType) {
            case WARRANT -> {
                applyWarrantDetails(enforcementOrder.getWarrantDetails(), riskProfileEntity);
                applyRawWarrantDetails(enforcementOrder.getRawWarrantDetails(), riskProfileEntity);
            }
            case WARRANT_OF_RESTITUTION -> {
                applyWarrantOfRestitutionDetails(enforcementOrder.getWarrantOfRestitutionDetails(), riskProfileEntity);
                applyRawWarrantRestDetails(enforcementOrder.getRawWarrantRestDetails(), riskProfileEntity);
            }
            default -> {
            } // Not needed for other enforcement types
        }
        return riskProfileEntity;
    }

    private void applyWarrantDetails(WarrantDetails warrantDetails, RiskProfileEntity riskProfileEntity) {
        applyRisk(
            warrantDetails.getAnyRiskToBailiff(),
            warrantDetails.getRiskCategories(),
            warrantDetails.getRiskDetails(),
            riskProfileEntity
        );
    }

    private void applyRawWarrantDetails(RawWarrantDetails rawWarrantDetails, RiskProfileEntity entity) {
        if (rawWarrantDetails != null) {
            entity.setVulnerablePeoplePresent(rawWarrantDetails.getVulnerablePeoplePresent());
            if (rawWarrantDetails.getVulnerableAdultsChildren() != null) {
                entity.setVulnerableCategory(
                    rawWarrantDetails.getVulnerableAdultsChildren().getVulnerableCategory());
                entity.setVulnerableReasonText(
                    rawWarrantDetails.getVulnerableAdultsChildren().getVulnerableReasonText());
            }
        }
    }

    private void applyWarrantOfRestitutionDetails(WarrantOfRestitutionDetails details,
                                                  RiskProfileEntity riskProfileEntity) {
        applyRisk(
            details.getAnyRiskToBailiff(),
            details.getRiskCategories(),
            details.getRiskDetails(),
            riskProfileEntity
        );
    }

    private void applyRawWarrantRestDetails(RawWarrantRestDetails details, RiskProfileEntity entity) {
        if (details != null) {
            entity.setVulnerablePeoplePresent(details.getVulnerablePeoplePresentWarrantRest());
            if (details.getVulnerableAdultsChildrenWarrantRest() != null) {
                entity.setVulnerableCategory(
                        details.getVulnerableAdultsChildrenWarrantRest().getVulnerableCategory());
                entity.setVulnerableReasonText(
                        details.getVulnerableAdultsChildrenWarrantRest().getVulnerableReasonText());
            }
        }
    }

    /**
     * Risk categories and their details are only persisted when the user has said there is a risk
     * to the bailiff, and details are only persisted for the categories that are currently selected.
     * This stops stale text being saved when the user changes their answers.
     */
    private void applyRisk(YesNoNotSure anyRisk,
                           Set<RiskCategory> categories,
                           RiskDetails riskDetails,
                           RiskProfileEntity entity) {
        entity.setAnyRiskToBailiff(anyRisk);
        entity.getRiskCategories().clear();

        if (anyRisk != YesNoNotSure.YES || categories == null) {
            return;
        }

        entity.getRiskCategories().addAll(categories);

        if (riskDetails != null) {
            categories.forEach(category -> applyDetails(category, riskDetails, entity));
        }
    }

    private void applyDetails(RiskCategory category, RiskDetails details, RiskProfileEntity entity) {
        switch (category) {
            case VIOLENT_OR_AGGRESSIVE -> entity.setViolentDetails(details.getViolentDetails());
            case FIREARMS_POSSESSION -> entity.setFirearmsDetails(details.getFirearmsDetails());
            case CRIMINAL_OR_ANTISOCIAL -> entity.setCriminalDetails(details.getCriminalDetails());
            case VERBAL_OR_WRITTEN_THREATS -> entity.setVerbalThreatsDetails(details.getVerbalThreatsDetails());
            case PROTEST_GROUP_MEMBER -> entity.setProtestGroupDetails(details.getProtestGroupDetails());
            case AGENCY_VISITS -> entity.setPoliceSocialServicesDetails(details.getPoliceSocialServicesDetails());
            case AGGRESSIVE_ANIMALS -> entity.setAnimalsDetails(details.getAnimalsDetails());
            default -> {
                throw new IllegalArgumentException("Unexpected risk category: " + category);
            }
        }
    }
}
