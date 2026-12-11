package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper;

import org.modelmapper.ModelMapper;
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
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.RiskProfileEntity;

import java.util.Set;

@Component
public class RiskDetailsMapper {

    private final ModelMapper modelMapper;

    public RiskDetailsMapper(ModelMapper modelMapper) {
        this.modelMapper = modelMapper;
    }

    public RiskProfileEntity toEntity(EnforcementOrderEntity enforcementOrderEntity,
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
        riskProfileEntity.setAnyRiskToBailiff(warrantDetails.getAnyRiskToBailiff());
        applyRiskCategories(
            warrantDetails.getAnyRiskToBailiff(), warrantDetails.getRiskCategories(), riskProfileEntity);

        RiskDetails riskDetails = warrantDetails.getRiskDetails();
        if (riskDetails != null) {
            modelMapper.map(riskDetails, riskProfileEntity);
        }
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
        riskProfileEntity.setAnyRiskToBailiff(details.getAnyRiskToBailiff());
        applyRiskCategories(
            details.getAnyRiskToBailiff(), details.getRiskCategories(), riskProfileEntity);
        RiskDetails riskDetails = details.getRiskDetails();
        if (riskDetails != null) {
            modelMapper.map(riskDetails, riskProfileEntity);
        }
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

    private void applyRiskCategories(YesNoNotSure anyRisk, Set<RiskCategory> categories, RiskProfileEntity entity) {
        entity.getRiskCategories().clear();
        if (anyRisk == YesNoNotSure.YES && categories != null) {
            entity.getRiskCategories().addAll(categories);
        }
    }
}
