package uk.gov.hmcts.reform.pcs.ccd.view;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.YesNoNotSure;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.VulnerableCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.WarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.riskassessment.RiskAssessmentRow;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.RiskProfileEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.SelectedDefendantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.renderer.tabs.RiskAssessmentRenderer;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoles;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RiskAssessmentViewTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final Instant SUBMITTED_AT = Instant.parse("2026-10-10T12:00:00Z");

    @Mock
    private RiskAssessmentRenderer renderer;
    @Mock
    private EnforcementShowConditionsView enforcementShowConditionsView;
    @Mock
    private UserRoleService userRoleService;
    @Mock
    private PartyService partyService;
    @InjectMocks
    private RiskAssessmentView view;
    @Captor
    private ArgumentCaptor<List<RiskAssessmentRow>> rowsCaptor;

    private final PCSCase pcsCase = PCSCase.builder().build();
    private final PcsCaseEntity entity = PcsCaseEntity.builder().caseReference(CASE_REFERENCE).build();

    @Test
    void shouldSkipUserLookupAndRenderingWithoutAVisibleApplication() {
        when(enforcementShowConditionsView.getWarrantApplicationForRiskAssessment(entity))
            .thenReturn(Optional.empty());

        view.setCaseFields(pcsCase, entity);

        assertThat(pcsCase.getRiskAssessmentMarkdown()).isNull();
        verifyNoInteractions(userRoleService, renderer);
    }

    @Test
    void shouldForwardTheSubmissionTimestampAndStoreTheRenderedResult() {
        EnforcementApplicationEntity application = application();
        application.getStatementOfTruth().setCompletedDate(LocalDateTime.of(2026, 6, 9, 23, 30));
        stubApplication(application);
        stubInternalUser();
        Instant submittedAt = Instant.parse("2026-06-09T23:30:00Z");
        when(renderer.render(submittedAt, List.of(), false)).thenReturn("Rendered assessment");

        view.setCaseFields(pcsCase, entity);

        assertThat(pcsCase.getRiskAssessmentMarkdown()).isEqualTo("Rendered assessment");
        verify(renderer).render(submittedAt, List.of(), false);
        verifyNoMoreInteractions(renderer);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CLAIMANT", "CLAIMANT_SOLICITOR", "GA_CLAIMANT_SOLICITOR"})
    void shouldRequestTheClaimantViewForClaimantsAndTheirRepresentatives(UserRole role) {
        stubApplication(application());
        when(userRoleService.getCurrentUserCaseRoles(CASE_REFERENCE))
            .thenReturn(new UserRoles("claimant", List.of(role.getRole())));
        when(renderer.render(SUBMITTED_AT, List.of(), true)).thenReturn("Claimant assessment");

        view.setCaseFields(pcsCase, entity);

        assertThat(pcsCase.getRiskAssessmentMarkdown()).isEqualTo("Claimant assessment");
        verify(renderer).render(SUBMITTED_AT, List.of(), true);
        verify(userRoleService, never()).isCurrentUserInternal();
    }

    @Test
    void shouldKeepTheClaimantViewWhenTheUserAlsoHasAnInternalRole() {
        stubApplication(application());
        when(userRoleService.getCurrentUserCaseRoles(CASE_REFERENCE))
            .thenReturn(new UserRoles("claimant", List.of("claimant", "bailiff-admin")));
        when(renderer.render(SUBMITTED_AT, List.of(), true)).thenReturn("Claimant assessment");

        view.setCaseFields(pcsCase, entity);

        verify(renderer).render(SUBMITTED_AT, List.of(), true);
        verify(userRoleService, never()).isCurrentUserInternal();
    }

    @ParameterizedTest
    @ValueSource(strings = {"citizen", "caseworker-pcs-solicitor", "[DEFENDANT]", "defendant-solicitor",
        "[DEFENDANTSOLICITOR]", "duty-advisor-request", "caseworker-caa", "unknown"})
    void shouldNotRenderForUsersWithoutAssessmentAccess(String role) {
        stubApplication(application());
        when(userRoleService.getCurrentUserCaseRoles(CASE_REFERENCE))
            .thenReturn(new UserRoles("external", List.of(role)));
        when(userRoleService.isCurrentUserInternal()).thenReturn(false);

        view.setCaseFields(pcsCase, entity);

        assertThat(pcsCase.getRiskAssessmentMarkdown()).isNull();
        verifyNoInteractions(renderer);
    }

    @Test
    void shouldNotRenderWithoutAnyRoles() {
        stubApplication(application());
        when(userRoleService.getCurrentUserCaseRoles(CASE_REFERENCE)).thenReturn(new UserRoles("external", List.of()));
        when(userRoleService.isCurrentUserInternal()).thenReturn(false);

        view.setCaseFields(pcsCase, entity);

        verifyNoInteractions(renderer);
    }

    @Test
    void shouldPassOnlySelectedDefendantsWhenNotEvictingEveryone() {
        EnforcementApplicationEntity application = application();
        application.getWarrantDetails().setEvictEveryone(VerticalYesNo.NO);
        PartyEntity first = PartyEntity.builder().firstName("Billy").lastName("Wright").build();
        PartyEntity second = PartyEntity.builder().firstName("Jane").lastName("Wright").build();
        application.addSelectedDefendants(List.of(
            SelectedDefendantEntity.builder().party(first).build(),
            SelectedDefendantEntity.builder().party(second).build()));
        when(partyService.getPartyName(first)).thenReturn("Billy Wright");
        when(partyService.getPartyName(second)).thenReturn("Jane Wright");

        assertThat(rowsFor(application)).containsExactly(
            new RiskAssessmentRow("Do you want to evict everyone at the property?", "No", List.of()),
            new RiskAssessmentRow("Who do you want to evict?", "Billy Wright", List.of("Jane Wright")));
    }

    @Test
    void shouldHideSelectedDefendantsWhenEvictingEveryone() {
        EnforcementApplicationEntity application = application();
        application.getWarrantDetails().setEvictEveryone(VerticalYesNo.YES);
        application.addSelectedDefendants(List.of(SelectedDefendantEntity.builder()
            .party(PartyEntity.builder().firstName("Previously selected defendant").build()).build()));

        assertThat(rowsFor(application)).containsExactly(
            new RiskAssessmentRow("Do you want to evict everyone at the property?", "Yes", List.of()));
        verifyNoInteractions(partyService);
    }

    @ParameterizedTest
    @EnumSource(value = RiskCategory.class, mode = EnumSource.Mode.EXCLUDE, names = "AGENCY_VISITS")
    void shouldPassOnlyThePersistedSelectedRiskAndItsDescription(RiskCategory category) {
        EnforcementApplicationEntity application = application();
        RiskProfileEntity risk = allRiskDetails();
        risk.setAnyRiskToBailiff(YesNoNotSure.YES);
        risk.setRiskCategories(Set.of(category));
        application.setRiskProfileDetails(risk);

        assertThat(rowsFor(application)).containsExactly(
            new RiskAssessmentRow("Does anyone living at the property pose a risk to the bailiff?", "Yes", List.of()),
            new RiskAssessmentRow("What kind of risks do they pose to the bailiff?", category.getLabel(), List.of()),
            new RiskAssessmentRow(category.getText(), description(category), List.of()));
    }

    @Test
    void shouldUseTheAcWordingForPoliceOrSocialServicesVisits() {
        EnforcementApplicationEntity application = application();
        RiskProfileEntity risk = allRiskDetails();
        risk.setAnyRiskToBailiff(YesNoNotSure.YES);
        risk.setRiskCategories(Set.of(RiskCategory.AGENCY_VISITS));
        application.setRiskProfileDetails(risk);

        assertThat(rowsFor(application)).containsExactly(
            new RiskAssessmentRow("Does anyone living at the property pose a risk to the bailiff?", "Yes", List.of()),
            new RiskAssessmentRow("What kind of risks do they pose to the bailiff?",
                                  "Police or social services visits to the property", List.of()),
            new RiskAssessmentRow("Why did the police visit the property?",
                                  description(RiskCategory.AGENCY_VISITS), List.of()));
    }

    @Test
    void shouldPassAllSelectedRiskDescriptionsInCategoryOrder() {
        EnforcementApplicationEntity application = application();
        RiskProfileEntity risk = allRiskDetails();
        risk.setAnyRiskToBailiff(YesNoNotSure.YES);
        risk.setRiskCategories(Set.of(RiskCategory.values()));
        application.setRiskProfileDetails(risk);
        assertThat(rowsFor(application)).containsExactly(
            new RiskAssessmentRow("Does anyone living at the property pose a risk to the bailiff?", "Yes", List.of()),
            new RiskAssessmentRow("What kind of risks do they pose to the bailiff?", "Violent or aggressive behaviour",
                List.of("History of firearm possession", "Criminal or antisocial behaviour",
                        "Verbal or written threats",
                        "Member of a group that protests evictions", "Police or social services visits to the property",
                        "Aggressive dogs or other animals")),
            new RiskAssessmentRow("How have they been violent or aggressive?",
                                  description(RiskCategory.VIOLENT_OR_AGGRESSIVE), List.of()),
            new RiskAssessmentRow("What is their history of firearm possession?",
                                  description(RiskCategory.FIREARMS_POSSESSION), List.of()),
            new RiskAssessmentRow("What is their history of criminal or antisocial behaviour?",
                                  description(RiskCategory.CRIMINAL_OR_ANTISOCIAL), List.of()),
            new RiskAssessmentRow("What kind of verbal or written threats have they made?",
                                  description(RiskCategory.VERBAL_OR_WRITTEN_THREATS), List.of()),
            new RiskAssessmentRow("Which group are they a member of and how have they protested?",
                                  description(RiskCategory.PROTEST_GROUP_MEMBER), List.of()),
            new RiskAssessmentRow("Why did the police visit the property?",
                                  description(RiskCategory.AGENCY_VISITS), List.of()),
            new RiskAssessmentRow("What kind of animal do they have?",
                                  description(RiskCategory.AGGRESSIVE_ANIMALS), List.of()));
    }

    @ParameterizedTest
    @EnumSource(value = YesNoNotSure.class, names = {"NO", "NOT_SURE"})
    void shouldSuppressStaleRiskAndVulnerabilityDetailsForOtherAnswers(YesNoNotSure answer) {
        RiskProfileEntity risk = allRiskDetails();
        risk.setAnyRiskToBailiff(answer);
        risk.setRiskCategories(Set.of(RiskCategory.values()));
        risk.setVulnerablePeoplePresent(answer);
        risk.setVulnerableCategory(VulnerableCategory.VULNERABLE_ADULTS);
        risk.setVulnerableReasonText("Stale reason");
        EnforcementApplicationEntity application = application();
        application.setRiskProfileDetails(risk);

        assertThat(rowsFor(application)).containsExactly(
            new RiskAssessmentRow("Does anyone living at the property pose a risk to the bailiff?",
                                  answer.getLabel(), List.of()),
            new RiskAssessmentRow("Is anyone living at the property vulnerable?", answer.getLabel(), List.of()));
    }

    @ParameterizedTest
    @NullAndEmptySource
    void shouldHandleMissingOrEmptyRiskCategories(Set<RiskCategory> categories) {
        EnforcementApplicationEntity application = application();
        RiskProfileEntity risk = allRiskDetails();
        risk.setAnyRiskToBailiff(YesNoNotSure.YES);
        risk.setRiskCategories(categories);
        application.setRiskProfileDetails(risk);

        assertThat(rowsFor(application)).containsExactly(new RiskAssessmentRow(
            "Does anyone living at the property pose a risk to the bailiff?", "Yes", List.of()));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    void shouldOmitBlankDescriptions(String details) {
        EnforcementApplicationEntity application = application();
        RiskProfileEntity risk = application.getRiskProfileDetails();
        risk.setAnyRiskToBailiff(YesNoNotSure.YES);
        risk.setRiskCategories(Set.of(RiskCategory.VIOLENT_OR_AGGRESSIVE));
        risk.setViolentDetails(details);

        assertThat(rowsFor(application)).containsExactly(
            new RiskAssessmentRow("Does anyone living at the property pose a risk to the bailiff?", "Yes", List.of()),
            new RiskAssessmentRow("What kind of risks do they pose to the bailiff?",
                                  "Violent or aggressive behaviour", List.of()));
    }

    @Test
    void shouldLeaveTextEscapingToTheRenderer() {
        String details = "<script>untrusted</script>\n${caseTitleMarkdown}";
        EnforcementApplicationEntity application = application();
        RiskProfileEntity risk = application.getRiskProfileDetails();
        risk.setAnyRiskToBailiff(YesNoNotSure.YES);
        risk.setRiskCategories(Set.of(RiskCategory.VIOLENT_OR_AGGRESSIVE));
        risk.setViolentDetails(details);

        assertThat(rowsFor(application)).contains(
            new RiskAssessmentRow("How have they been violent or aggressive?", details, List.of()));
    }

    @ParameterizedTest
    @EnumSource(VulnerableCategory.class)
    void shouldShowTheVulnerabilityReasonWithoutAddingACategoryLabel(VulnerableCategory category) {
        EnforcementApplicationEntity application = application();
        RiskProfileEntity risk = application.getRiskProfileDetails();
        risk.setVulnerablePeoplePresent(YesNoNotSure.YES);
        risk.setVulnerableCategory(category);
        risk.setVulnerableReasonText("Support required");

        assertThat(rowsFor(application)).containsExactly(new RiskAssessmentRow(
            "Is anyone living at the property vulnerable?", "Yes", List.of("Support required")));
    }

    @ParameterizedTest
    @EnumSource(VerticalYesNo.class)
    void shouldPassConditionalDetailsOnlyForYesAnswers(VerticalYesNo answer) {
        EnforcementApplicationEntity application = application();
        WarrantEntity warrant = application.getWarrantDetails();
        warrant.setDefendantsDOBKnown(answer);
        warrant.setDefendantsDOBDetails("Billy: 1 February 1978");
        warrant.setIsDifficultToAccessProperty(answer);
        warrant.setClarificationOnAccessDifficultyText("Communal entrance");
        warrant.setAdditionalInformationSelect(answer);
        warrant.setAdditionalInformationDetails("Parking available");
        boolean yes = answer == VerticalYesNo.YES;

        List<RiskAssessmentRow> expected = new ArrayList<>();
        expected.add(new RiskAssessmentRow("Do you know the defendants’ dates of birth?",
                                           answer.getLabel(), List.of()));
        if (yes) {
            expected.add(new RiskAssessmentRow("What are the defendants’ dates of birth?",
                                              "Billy: 1 February 1978", List.of()));
        }
        expected.add(new RiskAssessmentRow("Is it difficult to access the property?", answer.getLabel(),
                                           yes ? List.of("Communal entrance") : List.of()));
        expected.add(new RiskAssessmentRow("Do you want to tell us anything else that could help with the eviction?",
                                           answer.getLabel(), yes ? List.of("Parking available") : List.of()));

        assertThat(rowsFor(application)).containsExactlyElementsOf(expected);
    }

    @Test
    void shouldHideUnansweredQuestionsAndTheirStaleDetails() {
        EnforcementApplicationEntity application = application();
        WarrantEntity warrant = application.getWarrantDetails();
        warrant.setDefendantsDOBDetails("Stale DOB");
        warrant.setClarificationOnAccessDifficultyText("Stale access details");
        warrant.setAdditionalInformationDetails("Stale information");
        RiskProfileEntity risk = allRiskDetails();
        risk.setRiskCategories(Set.of(RiskCategory.VIOLENT_OR_AGGRESSIVE));
        risk.setVulnerableCategory(VulnerableCategory.VULNERABLE_ADULTS);
        risk.setVulnerableReasonText("Stale reason");
        application.setRiskProfileDetails(risk);
        application.addSelectedDefendants(List.of(SelectedDefendantEntity.builder()
            .party(PartyEntity.builder().firstName("Previously selected defendant").build()).build()));

        assertThat(rowsFor(application)).isEmpty();
        verifyNoInteractions(partyService);
    }

    @Test
    void shouldHandleAnApplicationWithoutARiskProfile() {
        EnforcementApplicationEntity application = application();
        application.setRiskProfileDetails(null);
        application.getWarrantDetails().setEvictEveryone(VerticalYesNo.YES);

        assertThat(rowsFor(application)).containsExactly(
            new RiskAssessmentRow("Do you want to evict everyone at the property?", "Yes", List.of()));
    }

    @Test
    void shouldUseTheSavedApplicationRatherThanTheResumableDraft() {
        pcsCase.setEnforcementOrder(EnforcementOrder.builder().warrantDetails(WarrantDetails.builder()
            .anyRiskToBailiff(YesNoNotSure.YES).riskCategories(Set.of(RiskCategory.FIREARMS_POSSESSION))
            .build()).build());
        EnforcementApplicationEntity application = application();
        application.getRiskProfileDetails().setAnyRiskToBailiff(YesNoNotSure.NO);

        assertThat(rowsFor(application)).containsExactly(new RiskAssessmentRow(
            "Does anyone living at the property pose a risk to the bailiff?", "No", List.of()));
    }

    private List<RiskAssessmentRow> rowsFor(EnforcementApplicationEntity application) {
        stubApplication(application);
        stubInternalUser();
        when(renderer.render(eq(SUBMITTED_AT), anyList(), eq(false))).thenReturn("Rendered assessment");

        view.setCaseFields(pcsCase, entity);

        assertThat(pcsCase.getRiskAssessmentMarkdown()).isEqualTo("Rendered assessment");
        verify(renderer).render(eq(SUBMITTED_AT), rowsCaptor.capture(), eq(false));
        return rowsCaptor.getValue();
    }

    private void stubApplication(EnforcementApplicationEntity application) {
        when(enforcementShowConditionsView.getWarrantApplicationForRiskAssessment(entity))
            .thenReturn(Optional.of(application));
    }

    private void stubInternalUser() {
        when(userRoleService.getCurrentUserCaseRoles(CASE_REFERENCE))
            .thenReturn(new UserRoles("staff", List.of("bailiff-admin")));
        when(userRoleService.isCurrentUserInternal()).thenReturn(true);
    }

    private EnforcementApplicationEntity application() {
        return EnforcementApplicationEntity.builder()
            .statementOfTruth(StatementOfTruthEntity.builder()
                .completedDate(LocalDateTime.of(2026, 10, 10, 12, 0)).build())
            .warrantDetails(WarrantEntity.builder().build())
            .riskProfileDetails(new RiskProfileEntity()).build();
    }

    private RiskProfileEntity allRiskDetails() {
        RiskProfileEntity risk = new RiskProfileEntity();
        risk.setViolentDetails(description(RiskCategory.VIOLENT_OR_AGGRESSIVE));
        risk.setFirearmsDetails(description(RiskCategory.FIREARMS_POSSESSION));
        risk.setCriminalDetails(description(RiskCategory.CRIMINAL_OR_ANTISOCIAL));
        risk.setVerbalThreatsDetails(description(RiskCategory.VERBAL_OR_WRITTEN_THREATS));
        risk.setProtestGroupDetails(description(RiskCategory.PROTEST_GROUP_MEMBER));
        risk.setPoliceSocialServicesDetails(description(RiskCategory.AGENCY_VISITS));
        risk.setAnimalsDetails(description(RiskCategory.AGGRESSIVE_ANIMALS));
        return risk;
    }

    private String description(RiskCategory category) {
        return "Description for " + category.name();
    }
}
