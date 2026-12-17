package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.YesNoNotSure;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.RawWarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.VulnerableAdultsChildren;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.VulnerableCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.WarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.RawWarrantRestDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.WarrantOfRestitutionDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.RiskProfileEntity;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementDataUtil.buildEnforcementTypes;

@ExtendWith(MockitoExtension.class)
class RiskDetailsMapperTest {

    private final RiskDetailsMapper mapper = new RiskDetailsMapper();

    @Nested
    @DisplayName("warrant")
    class Warrant {

        @Test
        @DisplayName("maps full warrant and risk details to entity")
        void mapsFullWarrantAndRiskDetails() {
            EnforcementApplicationEntity orderEntity = new EnforcementApplicationEntity();
            orderEntity.setId(UUID.randomUUID());
            EnforcementOrder order = EnforcementOrder.builder()
                    .chooseEnforcementType(buildEnforcementTypes(SelectEnforcementType.WARRANT))
                    .warrantDetails(WarrantDetails.builder()
                            .anyRiskToBailiff(YesNoNotSure.YES)
                            .riskCategories(Set.of(
                                RiskCategory.VIOLENT_OR_AGGRESSIVE,
                                RiskCategory.VERBAL_OR_WRITTEN_THREATS,
                                RiskCategory.FIREARMS_POSSESSION
                            ))
                            .riskDetails(RiskDetails.builder()
                                    .violentDetails("Violent")
                                    .verbalThreatsDetails("Verbal")
                                    .firearmsDetails("Firearms")
                                    .build())
                            .build())
                    .build();

            RiskProfileEntity result = mapper.toEntity(orderEntity, order);

            assertThat(result.getEnfApplication()).isEqualTo(orderEntity);
            assertThat(result.getAnyRiskToBailiff()).isEqualTo(YesNoNotSure.YES);
            assertThat(result.getViolentDetails()).isEqualTo("Violent");
            assertThat(result.getVerbalThreatsDetails()).isEqualTo("Verbal");
            assertThat(result.getFirearmsDetails()).isEqualTo("Firearms");
            assertThat(result.getRiskCategories()).containsExactlyInAnyOrder(
                RiskCategory.VIOLENT_OR_AGGRESSIVE,
                RiskCategory.VERBAL_OR_WRITTEN_THREATS,
                RiskCategory.FIREARMS_POSSESSION
            );
        }

        @Test
        @DisplayName("maps vulnerability details from raw warrant details")
        void mapsVulnerabilityDetails() {
            EnforcementApplicationEntity orderEntity = new EnforcementApplicationEntity();
            orderEntity.setId(UUID.randomUUID());
            EnforcementOrder order = EnforcementOrder.builder()
                    .chooseEnforcementType(buildEnforcementTypes(SelectEnforcementType.WARRANT))
                    .warrantDetails(WarrantDetails.builder().build())
                    .rawWarrantDetails(RawWarrantDetails.builder()
                            .vulnerablePeoplePresent(YesNoNotSure.YES)
                            .vulnerableAdultsChildren(VulnerableAdultsChildren.builder()
                                    .vulnerableCategory(VulnerableCategory.VULNERABLE_ADULTS)
                                    .vulnerableReasonText("Vulnerability reason")
                                    .build())
                            .build())
                    .build();

            RiskProfileEntity result = mapper.toEntity(orderEntity, order);

            assertThat(result.getVulnerablePeoplePresent()).isEqualTo(YesNoNotSure.YES);
            assertThat(result.getVulnerableCategory()).isEqualTo(VulnerableCategory.VULNERABLE_ADULTS);
            assertThat(result.getVulnerableReasonText()).isEqualTo("Vulnerability reason");
        }

        @Test
        @DisplayName("maps warrant details when risk details is null")
        void mapsWarrantDetailsWhenRiskDetailsNull() {
            EnforcementApplicationEntity orderEntity = new EnforcementApplicationEntity();
            orderEntity.setId(UUID.randomUUID());
            EnforcementOrder order = EnforcementOrder.builder()
                    .chooseEnforcementType(buildEnforcementTypes(SelectEnforcementType.WARRANT))
                    .warrantDetails(WarrantDetails.builder()
                            .anyRiskToBailiff(YesNoNotSure.NO)
                            .build())
                    .rawWarrantDetails(RawWarrantDetails.builder()
                            .build())
                    .build();

            RiskProfileEntity result = mapper.toEntity(orderEntity, order);
            assertThat(result.getAnyRiskToBailiff()).isEqualTo(YesNoNotSure.NO);
            assertThat(result.getViolentDetails()).isNull();
            assertThat(result.getVerbalThreatsDetails()).isNull();
            assertThat(result.getRiskCategories()).isEmpty();
        }

        @ParameterizedTest
        @EnumSource(value = YesNoNotSure.class, names = {"NO", "NOT_SURE"})
        @DisplayName("does not persist risk categories or details when no risk to bailiff")
        void doesNotPersistRiskDetailsWhenNoRisk(YesNoNotSure anyRisk) {
            EnforcementApplicationEntity orderEntity = new EnforcementApplicationEntity();
            EnforcementOrder order = EnforcementOrder.builder()
                .chooseEnforcementType(buildEnforcementTypes(SelectEnforcementType.WARRANT))
                .warrantDetails(WarrantDetails.builder()
                                    .anyRiskToBailiff(anyRisk)
                                    .riskCategories(Set.of(RiskCategory.VIOLENT_OR_AGGRESSIVE,
                                                           RiskCategory.FIREARMS_POSSESSION))
                                    .riskDetails(RiskDetails.builder()
                                                     .violentDetails("Violent")
                                                     .firearmsDetails("Firearms")
                                                     .build())
                                    .build())
                .build();

            RiskProfileEntity result = mapper.toEntity(orderEntity, order);

            assertThat(result.getAnyRiskToBailiff()).isEqualTo(anyRisk);
            assertThat(result.getRiskCategories()).isEmpty();
            assertThat(result.getViolentDetails()).isNull();
            assertThat(result.getFirearmsDetails()).isNull();
        }

        @Test
        @DisplayName("only persists details for risk categories that are still selected")
        void onlyPersistsDetailsForSelectedCategories() {
            EnforcementOrder order = EnforcementOrder.builder()
                    .chooseEnforcementType(buildEnforcementTypes(SelectEnforcementType.WARRANT))
                    .warrantDetails(WarrantDetails.builder()
                            .anyRiskToBailiff(YesNoNotSure.YES)
                            .riskCategories(Set.of(RiskCategory.VIOLENT_OR_AGGRESSIVE))
                            .riskDetails(RiskDetails.builder()
                                    .violentDetails("Violent")
                                    .firearmsDetails("Firearms")
                                    .build())
                            .build())
                    .build();

            RiskProfileEntity result = mapper.toEntity(new EnforcementApplicationEntity(), order);

            assertThat(result.getRiskCategories()).containsExactly(RiskCategory.VIOLENT_OR_AGGRESSIVE);
            assertThat(result.getViolentDetails()).isEqualTo("Violent");
            assertThat(result.getFirearmsDetails()).isNull();
        }

        @Test
        @DisplayName("maps details for every risk category when all are selected")
        void mapsDetailsForEveryRiskCategory() {
            EnforcementOrder order = EnforcementOrder.builder()
                    .chooseEnforcementType(buildEnforcementTypes(SelectEnforcementType.WARRANT))
                    .warrantDetails(WarrantDetails.builder()
                            .anyRiskToBailiff(YesNoNotSure.YES)
                            .riskCategories(Set.of(RiskCategory.values()))
                            .riskDetails(RiskDetails.builder()
                                    .violentDetails("Violent")
                                    .firearmsDetails("Firearms")
                                    .criminalDetails("Criminal")
                                    .verbalThreatsDetails("Verbal")
                                    .protestGroupDetails("Protest")
                                    .policeSocialServicesDetails("Police")
                                    .animalsDetails("Animals")
                                    .build())
                            .build())
                    .build();

            RiskProfileEntity result = mapper.toEntity(new EnforcementApplicationEntity(), order);

            assertThat(result.getRiskCategories()).containsExactlyInAnyOrder(RiskCategory.values());
            assertThat(result.getViolentDetails()).isEqualTo("Violent");
            assertThat(result.getFirearmsDetails()).isEqualTo("Firearms");
            assertThat(result.getCriminalDetails()).isEqualTo("Criminal");
            assertThat(result.getVerbalThreatsDetails()).isEqualTo("Verbal");
            assertThat(result.getProtestGroupDetails()).isEqualTo("Protest");
            assertThat(result.getPoliceSocialServicesDetails()).isEqualTo("Police");
            assertThat(result.getAnimalsDetails()).isEqualTo("Animals");
        }
    }

    @Nested
    @DisplayName("warrantOfRestitution")
    class WarrantOfRestitution {
        @Test
        @DisplayName("maps full warrant of restitution and risk details to entity")
        void mapsFullWarrantOfRestitutionAndRiskDetails() {
            EnforcementApplicationEntity orderEntity = new EnforcementApplicationEntity();
            orderEntity.setId(UUID.randomUUID());
            EnforcementOrder order = EnforcementOrder.builder()
                    .chooseEnforcementType(buildEnforcementTypes(SelectEnforcementType.WARRANT_OF_RESTITUTION))
                    .warrantOfRestitutionDetails(WarrantOfRestitutionDetails.builder()
                            .anyRiskToBailiff(YesNoNotSure.YES)
                                                     .riskCategories(Set.of(
                                                         RiskCategory.VIOLENT_OR_AGGRESSIVE,
                                                         RiskCategory.VERBAL_OR_WRITTEN_THREATS,
                                                         RiskCategory.FIREARMS_POSSESSION
                                                     ))
                            .riskDetails(RiskDetails.builder()
                                    .violentDetails("Violent")
                                    .verbalThreatsDetails("Verbal")
                                    .firearmsDetails("Firearms")
                                    .build())
                            .build())
                    .build();

            RiskProfileEntity result = mapper.toEntity(orderEntity, order);

            assertThat(result.getEnfApplication()).isEqualTo(orderEntity);
            assertThat(result.getAnyRiskToBailiff()).isEqualTo(YesNoNotSure.YES);
            assertThat(result.getViolentDetails()).isEqualTo("Violent");
            assertThat(result.getVerbalThreatsDetails()).isEqualTo("Verbal");
            assertThat(result.getFirearmsDetails()).isEqualTo("Firearms");
            assertThat(result.getRiskCategories()).containsExactlyInAnyOrder(
                RiskCategory.VIOLENT_OR_AGGRESSIVE,
                RiskCategory.VERBAL_OR_WRITTEN_THREATS,
                RiskCategory.FIREARMS_POSSESSION
            );
        }

        @Test
        @DisplayName("maps vulnerability details from raw warrant details")
        void mapsVulnerabilityDetails() {
            EnforcementApplicationEntity orderEntity = new EnforcementApplicationEntity();
            orderEntity.setId(UUID.randomUUID());
            EnforcementOrder order = EnforcementOrder.builder()
                    .chooseEnforcementType(buildEnforcementTypes(SelectEnforcementType.WARRANT_OF_RESTITUTION))
                    .warrantOfRestitutionDetails(WarrantOfRestitutionDetails.builder().build())
                    .rawWarrantRestDetails(RawWarrantRestDetails.builder()
                            .vulnerablePeoplePresentWarrantRest(YesNoNotSure.YES)
                            .vulnerableAdultsChildrenWarrantRest(VulnerableAdultsChildren.builder()
                                    .vulnerableCategory(VulnerableCategory.VULNERABLE_ADULTS)
                                    .vulnerableReasonText("Vulnerability reason")
                                    .build())
                            .build())
                    .build();

            RiskProfileEntity result = mapper.toEntity(orderEntity, order);

            assertThat(result.getVulnerablePeoplePresent()).isEqualTo(YesNoNotSure.YES);
            assertThat(result.getVulnerableCategory()).isEqualTo(VulnerableCategory.VULNERABLE_ADULTS);
            assertThat(result.getVulnerableReasonText()).isEqualTo("Vulnerability reason");
        }

        @Test
        @DisplayName("maps warrant of restitution details when risk details is null")
        void mapsWarrantOfRestitutionDetailsWhenRiskDetailsNull() {
            EnforcementApplicationEntity orderEntity = new EnforcementApplicationEntity();
            orderEntity.setId(UUID.randomUUID());
            EnforcementOrder order = EnforcementOrder.builder()
                    .chooseEnforcementType(buildEnforcementTypes(SelectEnforcementType.WARRANT_OF_RESTITUTION))
                    .warrantOfRestitutionDetails(WarrantOfRestitutionDetails.builder()
                            .anyRiskToBailiff(YesNoNotSure.NO)
                            .build())
                    .rawWarrantRestDetails(RawWarrantRestDetails.builder()
                            .build())
                    .build();

            RiskProfileEntity result = mapper.toEntity(orderEntity, order);
            assertThat(result.getAnyRiskToBailiff()).isEqualTo(YesNoNotSure.NO);
            assertThat(result.getViolentDetails()).isNull();
            assertThat(result.getVerbalThreatsDetails()).isNull();
            assertThat(result.getRiskCategories()).isEmpty();
        }

        @ParameterizedTest
        @EnumSource(value = YesNoNotSure.class, names = {"NO", "NOT_SURE"})
        @DisplayName("does not persist risk categories or details when no risk to bailiff")
        void doesNotPersistRiskDetailsWhenNoRisk(YesNoNotSure anyRisk) {
            EnforcementApplicationEntity orderEntity = new EnforcementApplicationEntity();
            EnforcementOrder order = EnforcementOrder.builder()
                .chooseEnforcementType(buildEnforcementTypes(SelectEnforcementType.WARRANT_OF_RESTITUTION))
                .warrantOfRestitutionDetails(WarrantOfRestitutionDetails.builder()
                                    .anyRiskToBailiff(anyRisk)
                                    .riskCategories(Set.of(RiskCategory.VIOLENT_OR_AGGRESSIVE,
                                                           RiskCategory.FIREARMS_POSSESSION))
                                    .riskDetails(RiskDetails.builder()
                                                     .violentDetails("Violent")
                                                     .firearmsDetails("Firearms")
                                                     .build())
                                    .build())
                .build();

            RiskProfileEntity result = mapper.toEntity(orderEntity, order);

            assertThat(result.getAnyRiskToBailiff()).isEqualTo(anyRisk);
            assertThat(result.getRiskCategories()).isEmpty();
            assertThat(result.getViolentDetails()).isNull();
            assertThat(result.getFirearmsDetails()).isNull();
        }

        @Test
        @DisplayName("only persists details for risk categories that are still selected")
        void onlyPersistsDetailsForSelectedCategories() {
            EnforcementOrder order = EnforcementOrder.builder()
                    .chooseEnforcementType(buildEnforcementTypes(SelectEnforcementType.WARRANT_OF_RESTITUTION))
                    .warrantOfRestitutionDetails(WarrantOfRestitutionDetails.builder()
                            .anyRiskToBailiff(YesNoNotSure.YES)
                            .riskCategories(Set.of(RiskCategory.VIOLENT_OR_AGGRESSIVE))
                            .riskDetails(RiskDetails.builder()
                                    .violentDetails("Violent")
                                    .firearmsDetails("Firearms")
                                    .build())
                            .build())
                    .build();

            RiskProfileEntity result = mapper.toEntity(new EnforcementApplicationEntity(), order);

            assertThat(result.getRiskCategories()).containsExactly(RiskCategory.VIOLENT_OR_AGGRESSIVE);
            assertThat(result.getViolentDetails()).isEqualTo("Violent");
            assertThat(result.getFirearmsDetails()).isNull();
        }

        @Test
        @DisplayName("maps details for every risk category when all are selected")
        void mapsDetailsForEveryRiskCategory() {
            EnforcementOrder order = EnforcementOrder.builder()
                    .chooseEnforcementType(buildEnforcementTypes(SelectEnforcementType.WARRANT_OF_RESTITUTION))
                    .warrantOfRestitutionDetails(WarrantOfRestitutionDetails.builder()
                            .anyRiskToBailiff(YesNoNotSure.YES)
                            .riskCategories(Set.of(RiskCategory.values()))
                            .riskDetails(RiskDetails.builder()
                                    .violentDetails("Violent")
                                    .firearmsDetails("Firearms")
                                    .criminalDetails("Criminal")
                                    .verbalThreatsDetails("Verbal")
                                    .protestGroupDetails("Protest")
                                    .policeSocialServicesDetails("Police")
                                    .animalsDetails("Animals")
                                    .build())
                            .build())
                    .build();

            RiskProfileEntity result = mapper.toEntity(new EnforcementApplicationEntity(), order);

            assertThat(result.getRiskCategories()).containsExactlyInAnyOrder(RiskCategory.values());
            assertThat(result.getViolentDetails()).isEqualTo("Violent");
            assertThat(result.getFirearmsDetails()).isEqualTo("Firearms");
            assertThat(result.getCriminalDetails()).isEqualTo("Criminal");
            assertThat(result.getVerbalThreatsDetails()).isEqualTo("Verbal");
            assertThat(result.getProtestGroupDetails()).isEqualTo("Protest");
            assertThat(result.getPoliceSocialServicesDetails()).isEqualTo("Police");
            assertThat(result.getAnimalsDetails()).isEqualTo("Animals");
        }
    }
}
