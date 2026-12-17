package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.VulnerableAdultsChildren;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.AdditionalInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.RawWarrantRestDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.WarrantOfRestitutionDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.PropertyAccessDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskCategory;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.RiskProfileEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantOfRestitutionEntity;

import java.util.HashSet;
import java.util.Set;

@Component
public class WarrantOfRestitutionMapper {

    /**
     * Pre-fills a Warrant of Restitution from a submitted warrant: the risk to the bailiff, the risk categories and
     * details, vulnerable people, property access and additional information.
     */
    public void prePopulateFieldsFromWarrant(EnforcementApplicationEntity warrantOrder,
                                             EnforcementOrder currentEnfOrder) {
        WarrantEntity warrant = warrantOrder.getWarrantDetails();
        RiskProfileEntity riskProfile = warrantOrder.getRiskProfileDetails();

        WarrantOfRestitutionDetails warrantRestDetails = new WarrantOfRestitutionDetails();
        RawWarrantRestDetails rawWarrantRestDetails = new RawWarrantRestDetails();

        if (riskProfile != null) {
            warrantRestDetails.setAnyRiskToBailiff(riskProfile.getAnyRiskToBailiff());
            warrantRestDetails.setRiskCategories(toRiskCategories(riskProfile));
            warrantRestDetails.setRiskDetails(toRiskDetails(riskProfile));
            rawWarrantRestDetails.setVulnerablePeoplePresentWarrantRest(riskProfile.getVulnerablePeoplePresent());
            rawWarrantRestDetails.setVulnerableAdultsChildrenWarrantRest(toVulnerableAdultsChildren(riskProfile));
        }

        if (warrant != null) {
            warrantRestDetails.setPropertyAccessDetails(toPropertyAccessDetails(warrant));
            warrantRestDetails.setAdditionalInformation(toAdditionalInformation(warrant));
        }

        currentEnfOrder.setWarrantOfRestitutionDetails(warrantRestDetails);
        currentEnfOrder.setRawWarrantRestDetails(rawWarrantRestDetails);
    }

    private static Set<RiskCategory> toRiskCategories(RiskProfileEntity riskProfile) {
        Set<RiskCategory> riskCategories = riskProfile.getRiskCategories();
        return riskCategories == null || riskCategories.isEmpty() ? null : new HashSet<>(riskCategories);
    }

    private static RiskDetails toRiskDetails(RiskProfileEntity riskProfile) {
        RiskDetails riskDetails = new RiskDetails();
        riskDetails.setViolentDetails(riskProfile.getViolentDetails());
        riskDetails.setFirearmsDetails(riskProfile.getFirearmsDetails());
        riskDetails.setCriminalDetails(riskProfile.getCriminalDetails());
        riskDetails.setVerbalThreatsDetails(riskProfile.getVerbalThreatsDetails());
        riskDetails.setProtestGroupDetails(riskProfile.getProtestGroupDetails());
        riskDetails.setPoliceSocialServicesDetails(riskProfile.getPoliceSocialServicesDetails());
        riskDetails.setAnimalsDetails(riskProfile.getAnimalsDetails());
        return riskDetails;
    }

    private static VulnerableAdultsChildren toVulnerableAdultsChildren(RiskProfileEntity riskProfile) {
        if (riskProfile.getVulnerableCategory() == null && riskProfile.getVulnerableReasonText() == null) {
            return null;
        }
        VulnerableAdultsChildren vulnerableAdultsChildren = new VulnerableAdultsChildren();
        vulnerableAdultsChildren.setVulnerableCategory(riskProfile.getVulnerableCategory());
        vulnerableAdultsChildren.setVulnerableReasonText(riskProfile.getVulnerableReasonText());
        return vulnerableAdultsChildren;
    }

    private static PropertyAccessDetails toPropertyAccessDetails(WarrantEntity warrant) {
        if (warrant.getIsDifficultToAccessProperty() == null) {
            return null;
        }
        PropertyAccessDetails propertyAccessDetails = new PropertyAccessDetails();
        propertyAccessDetails.setIsDifficultToAccessProperty(warrant.getIsDifficultToAccessProperty());
        propertyAccessDetails.setClarificationOnAccessDifficultyText(warrant.getClarificationOnAccessDifficultyText());
        return propertyAccessDetails;
    }

    private static AdditionalInformation toAdditionalInformation(WarrantEntity warrant) {
        if (warrant.getAdditionalInformationSelect() == null) {
            return null;
        }
        AdditionalInformation additionalInformation = new AdditionalInformation();
        additionalInformation.setAdditionalInformationSelect(warrant.getAdditionalInformationSelect());
        additionalInformation.setAdditionalInformationDetails(warrant.getAdditionalInformationDetails());
        return additionalInformation;
    }

    public WarrantOfRestitutionEntity toEntity(EnforcementOrder enforcementOrder,
                                               EnforcementApplicationEntity enforcementOrderEntity) {
        WarrantOfRestitutionEntity warrantOfRestitutionEntity = WarrantOfRestitutionEntity.builder()
                .enfApplication(enforcementOrderEntity).build();
        if (enforcementOrder.getWarrantOfRestitutionDetails() != null) {
            WarrantOfRestitutionDetails warrantOfRestitutionDetails = enforcementOrder.getWarrantOfRestitutionDetails();
            mapDefendantReturned(warrantOfRestitutionEntity, warrantOfRestitutionDetails);
            mapAdditionalInformation(warrantOfRestitutionEntity, warrantOfRestitutionDetails);
            mapPropertyAccessDetails(warrantOfRestitutionEntity, warrantOfRestitutionDetails);
        }
        return warrantOfRestitutionEntity;
    }

    private void mapDefendantReturned(WarrantOfRestitutionEntity warrantOfRestitutionEntity,
                                      WarrantOfRestitutionDetails warrantOfRestitutionDetails) {
        warrantOfRestitutionEntity.setHowDefendantsReturned(warrantOfRestitutionDetails.getHowDefendantsReturned());
    }

    private void mapAdditionalInformation(WarrantOfRestitutionEntity warrantOfRestitutionEntity,
                                          WarrantOfRestitutionDetails warrantOfRestitutionDetails) {
        if (warrantOfRestitutionDetails.getAdditionalInformation() != null) {
            warrantOfRestitutionEntity.setAdditionalInformationSelect(
                    warrantOfRestitutionDetails.getAdditionalInformation().getAdditionalInformationSelect());
            warrantOfRestitutionEntity.setAdditionalInformationDetails(
                    warrantOfRestitutionDetails.getAdditionalInformation().getAdditionalInformationDetails());
        }
    }

    private void mapPropertyAccessDetails(WarrantOfRestitutionEntity warrantOfRestitutionEntity,
                                          WarrantOfRestitutionDetails warrantOfRestitutionDetails) {
        if (warrantOfRestitutionDetails.getPropertyAccessDetails() != null) {
            warrantOfRestitutionEntity.setIsDifficultToAccessProperty(
                    warrantOfRestitutionDetails.getPropertyAccessDetails().getIsDifficultToAccessProperty());
            warrantOfRestitutionEntity.setClarificationOnAccessDifficultyText(
                    warrantOfRestitutionDetails.getPropertyAccessDetails().getClarificationOnAccessDifficultyText());
        }
    }
}
