package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.YesNoNotSure;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.PropertyAccessDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.VulnerableAdultsChildren;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.VulnerableCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.AdditionalInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.RawWarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.WarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.WarrantOfRestitutionDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.writ.RawWritDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.writ.WritDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper.WarrantOfRestitutionMapper;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WARRANT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WRIT;

/**
 * Enforcement applications are stored relationally, without the enforcement_order JSON: the enforcement type is
 * recorded on submit, and a case's submitted warrants are found, and pre-fill a Warrant of Restitution, from their
 * enf_warrant and enf_risk_profile rows.
 */
@DisplayName("Enforcement applications")
@PcsCcdEventTest
class EnforcementApplicationServiceIT extends AbstractPostgresContainerIT {

    @Autowired
    private IssuedCases cases;
    @Autowired
    private EnforcementApplicationService enforcementOrders;
    @Autowired
    private WarrantOfRestitutionMapper warrantOfRestitutionMapper;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private SecurityContextService securityContextService;
    @Autowired
    private OrganisationService organisationService;

    private long caseReference;

    @BeforeEach
    void setUp() {
        caseReference = cases.issue();
        // Submitting deletes the saved drafts of the submitting user and their organisation, so it runs as a
        // signed-in solicitor.
        doReturn(UserInfo.builder().uid(UUID.randomUUID().toString()).build())
            .when(securityContextService).getCurrentUserDetails();
        doReturn("ORG-" + caseReference).when(organisationService).requireOrganisationIdForCurrentUser();
    }

    @Test
    @DisplayName("records a submitted warrant's type and selected defendants, and no JSON")
    void recordsASubmittedWarrant() {
        UUID defendant = defendantId();

        EnforcementApplicationEntity submitted = submit(warrant("first warrant", List.of(defendant)));

        assertThat(application(submitted.getId()))
            .containsEntry("type", "WARRANT")
            .containsEntry("state", "PENDING_CASE_ISSUED")
            .containsEntry("enforcement_order", null);
        assertThat(jdbc.queryForList(
            "SELECT party_id FROM enf_selected_defendants WHERE enf_application_id = ?", UUID.class,
            submitted.getId()))
            .containsExactly(defendant);
    }

    @Test
    @DisplayName("records a submitted writ's type, and does not count it as a warrant")
    void recordsASubmittedWrit() {
        EnforcementApplicationEntity submitted = submit(writ());

        assertThat(application(submitted.getId()))
            .containsEntry("type", "WRIT")
            .containsEntry("enforcement_order", null);
        assertThat(enforcementOrders.hasWarrant(caseReference)).isFalse();
        assertThat(enforcementOrders.findLatestWarrant(caseReference)).isEmpty();
    }

    @Test
    @DisplayName("leaves a draft without a type, and does not count it as a warrant")
    void leavesADraftWithoutAType() {
        enforcementOrders.createEnforcementApplication(caseReference);

        assertThat(jdbc.queryForList(
            "SELECT type, enforcement_order, state FROM enf_application WHERE pcs_case_id = ?", pcsCaseId()))
            .singleElement()
            .satisfies(draft -> assertThat(draft)
                .containsEntry("type", null)
                .containsEntry("enforcement_order", null)
                .containsEntry("state", "AWAITING_SUBMISSION_TO_HMCTS"));
        assertThat(enforcementOrders.hasWarrant(caseReference)).isFalse();
    }

    @Test
    @DisplayName("offers a Warrant of Restitution for a submitted warrant, pre-filled from it")
    void preFillsAWarrantOfRestitution() {
        submit(warrant("first warrant", List.of()));

        assertThat(enforcementOrders.hasWarrant(caseReference)).isTrue();
        EnforcementOrder restitution = preFilledRestitution();

        WarrantOfRestitutionDetails details = restitution.getWarrantOfRestitutionDetails();
        assertThat(details.getAnyRiskToBailiff()).isEqualTo(YesNoNotSure.YES);
        assertThat(details.getRiskCategories())
            .containsExactlyInAnyOrder(RiskCategory.VIOLENT_OR_AGGRESSIVE, RiskCategory.AGGRESSIVE_ANIMALS);
        assertThat(details.getRiskDetails().getViolentDetails()).isEqualTo("Shouted at a bailiff");
        assertThat(details.getRiskDetails().getAnimalsDetails()).isEqualTo("Two dogs");
        assertThat(details.getPropertyAccessDetails().getIsDifficultToAccessProperty()).isEqualTo(VerticalYesNo.YES);
        assertThat(details.getPropertyAccessDetails().getClarificationOnAccessDifficultyText())
            .isEqualTo("Gate is locked");
        assertThat(details.getAdditionalInformation().getAdditionalInformationDetails()).isEqualTo("first warrant");
        assertThat(restitution.getRawWarrantRestDetails().getVulnerablePeoplePresentWarrantRest())
            .isEqualTo(YesNoNotSure.YES);
        assertThat(restitution.getRawWarrantRestDetails().getVulnerableAdultsChildrenWarrantRest())
            .extracting(VulnerableAdultsChildren::getVulnerableCategory)
            .isEqualTo(VulnerableCategory.VULNERABLE_ADULTS);
    }

    @Test
    @DisplayName("pre-fills a Warrant of Restitution from the most recently submitted warrant")
    void preFillsFromTheNewestWarrant() {
        EnforcementApplicationEntity older = submit(warrant("older warrant", List.of()));
        submit(warrant("newer warrant", List.of()));
        jdbc.update("UPDATE enf_application SET created_at = created_at - INTERVAL '1 day' WHERE id = ?",
            older.getId());

        EnforcementOrder restitution = preFilledRestitution();

        assertThat(restitution.getWarrantOfRestitutionDetails().getAdditionalInformation()
            .getAdditionalInformationDetails()).isEqualTo("newer warrant");
        assertThat(restitution.getWarrantOfRestitutionDetails().getRiskCategories()).hasSize(2);
    }

    @Test
    @DisplayName("does not count a warrant that has been requested for deletion")
    void ignoresAWarrantRequestedForDeletion() {
        EnforcementApplicationEntity submitted = submit(warrant("first warrant", List.of()));
        jdbc.update("UPDATE enf_application SET state = 'REQUESTED_FOR_DELETION' WHERE id = ?", submitted.getId());

        assertThat(enforcementOrders.hasWarrant(caseReference)).isFalse();
        assertThat(enforcementOrders.findLatestWarrant(caseReference)).isEmpty();
    }

    @Test
    @DisplayName("counts and pre-fills, all but its risk categories, from a warrant submitted before this change")
    void findsAWarrantSubmittedBeforeTypesWereRecorded() {
        EnforcementApplicationEntity submitted = submit(warrant("legacy warrant", List.of()));
        jdbc.update("UPDATE enf_application SET type = NULL WHERE id = ?", submitted.getId());
        jdbc.update("DELETE FROM enf_risk_category WHERE risk_profile_id IN "
            + "(SELECT id FROM enf_risk_profile WHERE enf_application_id = ?)", submitted.getId());

        assertThat(enforcementOrders.hasWarrant(caseReference)).isTrue();
        WarrantOfRestitutionDetails details = preFilledRestitution().getWarrantOfRestitutionDetails();
        assertThat(details.getAdditionalInformation().getAdditionalInformationDetails()).isEqualTo("legacy warrant");
        assertThat(details.getRiskDetails().getViolentDetails()).isEqualTo("Shouted at a bailiff");
        assertThat(details.getRiskCategories()).isNull();
    }

    private EnforcementApplicationEntity submit(EnforcementOrder order) {
        enforcementOrders.createEnforcementApplication(caseReference);
        return enforcementOrders.submitEnforcementApplication(caseReference, order);
    }

    private EnforcementOrder preFilledRestitution() {
        Optional<EnforcementApplicationEntity> latest = enforcementOrders.findLatestWarrant(caseReference);
        assertThat(latest).isPresent();
        EnforcementOrder restitution = EnforcementOrder.builder().build();
        warrantOfRestitutionMapper.prePopulateFieldsFromWarrant(latest.get(), restitution);
        return restitution;
    }

    private Map<String, Object> application(UUID id) {
        return jdbc.queryForMap("SELECT type, state, enforcement_order FROM enf_application WHERE id = ?", id);
    }

    private UUID pcsCaseId() {
        return jdbc.queryForObject("SELECT id FROM pcs_case WHERE case_reference = ?", UUID.class, caseReference);
    }

    private UUID defendantId() {
        return jdbc.queryForObject(
            "SELECT id FROM party WHERE case_id = ? AND first_name = 'Jane' AND last_name = 'Doe'",
            UUID.class, pcsCaseId());
    }

    private static EnforcementOrder warrant(String additionalInformation, List<UUID> selectedDefendants) {
        List<DynamicStringListElement> selected = selectedDefendants.stream()
            .map(id -> DynamicStringListElement.builder().code(id.toString()).label("Jane Doe").build())
            .toList();
        return EnforcementOrder.builder()
            .chooseEnforcementType(type(WARRANT))
            .warrantDetails(WarrantDetails.builder()
                .anyRiskToBailiff(YesNoNotSure.YES)
                .riskCategories(Set.of(RiskCategory.VIOLENT_OR_AGGRESSIVE, RiskCategory.AGGRESSIVE_ANIMALS))
                .riskDetails(RiskDetails.builder()
                    .violentDetails("Shouted at a bailiff")
                    .animalsDetails("Two dogs")
                    .build())
                .propertyAccessDetails(PropertyAccessDetails.builder()
                    .isDifficultToAccessProperty(VerticalYesNo.YES)
                    .clarificationOnAccessDifficultyText("Gate is locked")
                    .build())
                .additionalInformation(AdditionalInformation.builder()
                    .additionalInformationSelect(VerticalYesNo.YES)
                    .additionalInformationDetails(additionalInformation)
                    .build())
                .build())
            .rawWarrantDetails(RawWarrantDetails.builder()
                .vulnerablePeoplePresent(YesNoNotSure.YES)
                .vulnerableAdultsChildren(VulnerableAdultsChildren.builder()
                    .vulnerableCategory(VulnerableCategory.VULNERABLE_ADULTS)
                    .vulnerableReasonText("Elderly tenant")
                    .build())
                .selectedDefendants(DynamicMultiSelectStringList.builder()
                    .value(selected)
                    .listItems(selected)
                    .build())
                .warrantStatementOfTruth(statementOfTruth())
                .build())
            .build();
    }

    private static EnforcementOrder writ() {
        return EnforcementOrder.builder()
            .chooseEnforcementType(type(WRIT))
            .writDetails(WritDetails.builder().build())
            .rawWritDetails(RawWritDetails.builder()
                .writStatementOfTruth(statementOfTruth())
                .build())
            .build();
    }

    private static DynamicStringList type(SelectEnforcementType type) {
        DynamicStringListElement element = DynamicStringListElement.builder()
            .code(type.name())
            .label(type.getLabel())
            .build();
        return DynamicStringList.builder().value(element).listItems(List.of(element)).build();
    }

    private static StatementOfTruthDetails statementOfTruth() {
        return StatementOfTruthDetails.builder()
            .completedBy(StatementOfTruthCompletedBy.LEGAL_REPRESENTATIVE)
            .fullNameLegalRep("Sam Solicitor")
            .firmNameLegalRep("Possession Claims Solicitor Org")
            .positionLegalRep("Solicitor")
            .build();
    }
}
