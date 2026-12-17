package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.YesNoNotSure;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.LegalCosts;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.PropertyAccessDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.VulnerableAdultsChildren;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.VulnerableCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.AdditionalInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.WarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.RawWarrantRestDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.WarrantOfRestitutionDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.RiskProfileEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantOfRestitutionEntity;

import java.math.BigDecimal;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class WarrantOfRestitutionMapperTest {

    private final WarrantOfRestitutionMapper underTest = new WarrantOfRestitutionMapper();
    private EnforcementApplicationEntity enforcementOrderEntity;

    @BeforeEach
    void setUp() {
        enforcementOrderEntity = new EnforcementApplicationEntity();
    }

    @Test
    void shouldPrePopulateFromWarrantEntities() {
        // Given
        RiskProfileEntity riskProfile = new RiskProfileEntity();
        riskProfile.setAnyRiskToBailiff(YesNoNotSure.YES);
        riskProfile.getRiskCategories()
                .addAll(Set.of(RiskCategory.VIOLENT_OR_AGGRESSIVE, RiskCategory.AGGRESSIVE_ANIMALS));
        riskProfile.setViolentDetails("violent");
        riskProfile.setFirearmsDetails("firearms");
        riskProfile.setCriminalDetails("criminal");
        riskProfile.setVerbalThreatsDetails("verbal");
        riskProfile.setProtestGroupDetails("protest");
        riskProfile.setPoliceSocialServicesDetails("police");
        riskProfile.setAnimalsDetails("animals");
        riskProfile.setVulnerablePeoplePresent(YesNoNotSure.YES);
        riskProfile.setVulnerableCategory(VulnerableCategory.VULNERABLE_ADULTS);
        riskProfile.setVulnerableReasonText("reason");
        WarrantEntity warrant = WarrantEntity.builder()
                .isDifficultToAccessProperty(VerticalYesNo.YES)
                .clarificationOnAccessDifficultyText("hard to access")
                .additionalInformationSelect(VerticalYesNo.YES)
                .additionalInformationDetails("additional details")
                .build();
        EnforcementApplicationEntity warrantOrder = EnforcementApplicationEntity.builder()
                .riskProfileDetails(riskProfile)
                .warrantDetails(warrant)
                .build();
        EnforcementOrder target = EnforcementOrder.builder().build();

        // When
        underTest.prePopulateFieldsFromWarrant(warrantOrder, target);

        // Then
        WarrantOfRestitutionDetails details = target.getWarrantOfRestitutionDetails();
        assertThat(details.getAnyRiskToBailiff()).isEqualTo(YesNoNotSure.YES);
        assertThat(details.getRiskCategories())
                .containsExactlyInAnyOrder(RiskCategory.VIOLENT_OR_AGGRESSIVE, RiskCategory.AGGRESSIVE_ANIMALS)
                .isNotSameAs(riskProfile.getRiskCategories());
        assertThat(details.getRiskDetails()).isEqualTo(RiskDetails.builder()
                .violentDetails("violent")
                .firearmsDetails("firearms")
                .criminalDetails("criminal")
                .verbalThreatsDetails("verbal")
                .protestGroupDetails("protest")
                .policeSocialServicesDetails("police")
                .animalsDetails("animals")
                .build());
        assertThat(details.getPropertyAccessDetails()).isEqualTo(PropertyAccessDetails.builder()
                .isDifficultToAccessProperty(VerticalYesNo.YES)
                .clarificationOnAccessDifficultyText("hard to access")
                .build());
        assertThat(details.getAdditionalInformation()).isEqualTo(AdditionalInformation.builder()
                .additionalInformationSelect(VerticalYesNo.YES)
                .additionalInformationDetails("additional details")
                .build());

        RawWarrantRestDetails rawDetails = target.getRawWarrantRestDetails();
        assertThat(rawDetails.getVulnerablePeoplePresentWarrantRest()).isEqualTo(YesNoNotSure.YES);
        assertThat(rawDetails.getVulnerableAdultsChildrenWarrantRest()).isEqualTo(VulnerableAdultsChildren.builder()
                .vulnerableCategory(VulnerableCategory.VULNERABLE_ADULTS)
                .vulnerableReasonText("reason")
                .build());
    }

    @Test
    void shouldLeaveUnansweredSectionsEmptyWhenPrePopulating() {
        // Given
        RiskProfileEntity riskProfile = new RiskProfileEntity();
        riskProfile.setAnyRiskToBailiff(YesNoNotSure.NO);
        EnforcementApplicationEntity warrantOrder = EnforcementApplicationEntity.builder()
                .riskProfileDetails(riskProfile)
                .warrantDetails(WarrantEntity.builder().build())
                .build();
        EnforcementOrder target = EnforcementOrder.builder().build();

        // When
        underTest.prePopulateFieldsFromWarrant(warrantOrder, target);

        // Then
        WarrantOfRestitutionDetails details = target.getWarrantOfRestitutionDetails();
        assertThat(details.getAnyRiskToBailiff()).isEqualTo(YesNoNotSure.NO);
        assertThat(details.getRiskCategories()).isNull();
        assertThat(details.getPropertyAccessDetails()).isNull();
        assertThat(details.getAdditionalInformation()).isNull();
        assertThat(target.getRawWarrantRestDetails().getVulnerableAdultsChildrenWarrantRest()).isNull();
    }

    @Test
    void shouldLeaveRiskFieldsEmptyWhenWarrantHasNoRiskProfile() {
        // Given
        EnforcementApplicationEntity warrantOrder = EnforcementApplicationEntity.builder()
                .warrantDetails(WarrantEntity.builder()
                        .additionalInformationSelect(VerticalYesNo.NO)
                        .build())
                .build();
        EnforcementOrder target = EnforcementOrder.builder().build();

        // When
        underTest.prePopulateFieldsFromWarrant(warrantOrder, target);

        // Then
        WarrantOfRestitutionDetails details = target.getWarrantOfRestitutionDetails();
        assertThat(details.getAnyRiskToBailiff()).isNull();
        assertThat(details.getRiskDetails()).isNull();
        assertThat(details.getAdditionalInformation().getAdditionalInformationSelect()).isEqualTo(VerticalYesNo.NO);
        assertThat(target.getRawWarrantRestDetails()).isNotNull();
        assertThat(target.getRawWarrantRestDetails().getVulnerablePeoplePresentWarrantRest()).isNull();
    }

    @Test
    void shouldMapToEntityWithNullWarrantOfRestitutionDetails() {
        // Given
        EnforcementOrder enforcementOrder = EnforcementOrder.builder().build();

        // When
        WarrantOfRestitutionEntity result = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(result).isNotNull();
        assertThat(result.getEnfApplication()).isEqualTo(enforcementOrderEntity);
    }

    @Test
    void shouldMapMapAdditionalInformation() {
        // Given
        AdditionalInformation additionalInfo = AdditionalInformation.builder()
                .additionalInformationSelect(VerticalYesNo.YES)
                .additionalInformationDetails("Additional details")
                .build();

        WarrantOfRestitutionDetails warrantOfRestitutionDetails = WarrantOfRestitutionDetails.builder()
                .additionalInformation(additionalInfo).build();
        EnforcementOrder enforcementOrder = EnforcementOrder.builder()
                .warrantOfRestitutionDetails(warrantOfRestitutionDetails).build();

        // When
        WarrantOfRestitutionEntity result = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(result.getAdditionalInformationSelect()).isEqualTo(VerticalYesNo.YES);
        assertThat(result.getAdditionalInformationDetails()).isEqualTo("Additional details");
    }

    @Test
    void shouldHandleNullMapAdditionalInformation() {
        // Given
        WarrantOfRestitutionDetails warrantOfRestitutionDetails = WarrantOfRestitutionDetails.builder()
                .additionalInformation(null)
                .build();

        EnforcementOrder enforcementOrder = EnforcementOrder.builder()
                .warrantOfRestitutionDetails(warrantOfRestitutionDetails)
                .build();

        // When
        WarrantOfRestitutionEntity result = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(result.getAdditionalInformationSelect()).isNull();
        assertThat(result.getAdditionalInformationDetails()).isNull();
    }

    @Test
    void shouldMapDefendantReturned() {
        // Given
        WarrantOfRestitutionDetails warrantOfRestitutionDetails = WarrantOfRestitutionDetails.builder()
                .howDefendantsReturned("defendants returned test").build();
        EnforcementOrder enforcementOrder = EnforcementOrder.builder()
                .warrantOfRestitutionDetails(warrantOfRestitutionDetails).build();

        // When
        WarrantOfRestitutionEntity result = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(result.getHowDefendantsReturned()).isEqualTo("defendants returned test");
    }

    @Test
    void shouldMapMapPropertyAccessDetails() {
        // Given
        PropertyAccessDetails accessDetails = PropertyAccessDetails.builder()
                .isDifficultToAccessProperty(VerticalYesNo.YES)
                .clarificationOnAccessDifficultyText("Hard to access")
                .build();

        WarrantOfRestitutionDetails warrantOfRestitutionDetails = WarrantOfRestitutionDetails.builder()
                .propertyAccessDetails(accessDetails).build();
        EnforcementOrder enforcementOrder = EnforcementOrder.builder()
                .warrantOfRestitutionDetails(warrantOfRestitutionDetails).build();

        // When
        WarrantOfRestitutionEntity result = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(result.getIsDifficultToAccessProperty()).isEqualTo(VerticalYesNo.YES);
        assertThat(result.getClarificationOnAccessDifficultyText()).isEqualTo("Hard to access");
    }

    @Test
    void shouldMapCompleteWarrantDetails() {
        // Given
        EnforcementOrder enforcementOrder = createCompleteEnforcementOrder();

        // When
        WarrantOfRestitutionEntity result = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(result).isNotNull();
        assertThat(result.getEnfApplication()).isEqualTo(enforcementOrderEntity);
    }

    private EnforcementOrder createCompleteEnforcementOrder() {
        WarrantDetails warrantDetails = WarrantDetails.builder()
                .showChangeNameAddressPage(YesOrNo.YES)
                .isSuspendedOrder(VerticalYesNo.NO)
                .additionalInformation(AdditionalInformation.builder()
                        .additionalInformationSelect(VerticalYesNo.YES)
                        .additionalInformationDetails("Details")
                        .build())
                .legalCosts(LegalCosts.builder()
                        .areLegalCostsToBeClaimed(VerticalYesNo.YES)
                        .amountOfLegalCosts(new BigDecimal("1000.00"))
                        .build())
                .build();

        return EnforcementOrder.builder().warrantDetails(warrantDetails).build();
    }
}
