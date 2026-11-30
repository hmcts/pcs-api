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
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.PropertyAccessDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.RiskDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.VulnerableAdultsChildren;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.VulnerableCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.AdditionalInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.DefendantsDOB;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.PeopleToEvict;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.RawWarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.WarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.riskassessment.RiskAssessmentRow;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.renderer.model.BailiffNote;
import uk.gov.hmcts.reform.pcs.ccd.renderer.tabs.RiskAssessmentRenderer;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoles;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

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
    @InjectMocks
    private RiskAssessmentView view;
    @Captor
    private ArgumentCaptor<List<RiskAssessmentRow>> rowsCaptor;

    private final PCSCase pcsCase = PCSCase.builder().build();
    private final PcsCaseEntity entity = PcsCaseEntity.builder().caseReference(CASE_REFERENCE).build();

    @Captor
    private ArgumentCaptor<List<BailiffNote>> bailiffNoteListCaptor;

    @Test
    void shouldSkipUserLookupAndRenderingWithoutAVisibleApplication() {
        when(enforcementShowConditionsView.getRiskAssessmentApplication(entity)).thenReturn(Optional.empty());

        view.setCaseFields(pcsCase, entity);

        assertThat(pcsCase.getRiskAssessmentMarkdown()).isNull();
        verifyNoInteractions(userRoleService, renderer);
    }

    @Test
    void shouldForwardTheSubmissionTimestampAndStoreTheRenderedResult() {
        EnforcementOrderEntity application = application(WarrantDetails.builder().build(), null);
        application.getStatementOfTruth().setCompletedDate(LocalDateTime.of(2026, 6, 9, 23, 30));
        stubApplication(application);
        stubInternalUser();
        Instant submittedAt = Instant.parse("2026-06-09T23:30:00Z");
        when(renderer.render(submittedAt, List.of(), List.of(), false)).thenReturn("Rendered assessment");

        view.setCaseFields(pcsCase, entity);

        assertThat(pcsCase.getRiskAssessmentMarkdown()).isEqualTo("Rendered assessment");
        verify(renderer).render(submittedAt, List.of(), List.of(), false);
        verifyNoMoreInteractions(renderer);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CLAIMANT", "CLAIMANT_SOLICITOR", "GA_CLAIMANT_SOLICITOR"})
    void shouldRequestTheClaimantViewForClaimantsAndTheirRepresentatives(UserRole role) {
        stubApplication(application(WarrantDetails.builder().build(), null));
        when(userRoleService.getCurrentUserCaseRoles(CASE_REFERENCE))
            .thenReturn(new UserRoles("claimant", List.of(role.getRole())));
        when(renderer.render(SUBMITTED_AT, List.of(), List.of(), true)).thenReturn("Claimant assessment");

        view.setCaseFields(pcsCase, entity);

        assertThat(pcsCase.getRiskAssessmentMarkdown()).isEqualTo("Claimant assessment");
        verify(renderer).render(SUBMITTED_AT, List.of(), List.of(), true);
        verify(userRoleService, never()).isCurrentUserInternal();
    }

    @Test
    void shouldKeepTheClaimantViewWhenTheUserAlsoHasAnInternalRole() {
        stubApplication(application(WarrantDetails.builder().build(), null));
        when(userRoleService.getCurrentUserCaseRoles(CASE_REFERENCE))
            .thenReturn(new UserRoles("claimant", List.of("claimant", "bailiff-admin")));
        when(renderer.render(SUBMITTED_AT, List.of(), List.of(), true)).thenReturn("Claimant assessment");

        view.setCaseFields(pcsCase, entity);

        verify(renderer).render(SUBMITTED_AT, List.of(), List.of(), true);
        verify(userRoleService, never()).isCurrentUserInternal();
    }

    @ParameterizedTest
    @ValueSource(strings = {"citizen", "caseworker-pcs-solicitor", "[DEFENDANT]", "defendant-solicitor",
        "[DEFENDANTSOLICITOR]", "duty-advisor-request", "caseworker-caa", "unknown"})
    void shouldNotRenderForUsersWithoutAssessmentAccess(String role) {
        stubApplication(application(WarrantDetails.builder().build(), null));
        when(userRoleService.getCurrentUserCaseRoles(CASE_REFERENCE))
            .thenReturn(new UserRoles("external", List.of(role)));
        when(userRoleService.isCurrentUserInternal()).thenReturn(false);

        view.setCaseFields(pcsCase, entity);

        assertThat(pcsCase.getRiskAssessmentMarkdown()).isNull();
        verifyNoInteractions(renderer);
    }

    @Test
    void shouldNotRenderWithoutAnyRoles() {
        stubApplication(application(WarrantDetails.builder().build(), null));
        when(userRoleService.getCurrentUserCaseRoles(CASE_REFERENCE)).thenReturn(new UserRoles("external", List.of()));
        when(userRoleService.isCurrentUserInternal()).thenReturn(false);

        view.setCaseFields(pcsCase, entity);

        verifyNoInteractions(renderer);
    }

    @Test
    void shouldPassOnlySelectedDefendantsWhenNotEvictingEveryone() {
        WarrantDetails warrant = WarrantDetails.builder()
            .peopleToEvict(PeopleToEvict.builder().evictEveryone(VerticalYesNo.NO).build()).build();
        RawWarrantDetails raw = RawWarrantDetails.builder().selectedDefendants(DynamicMultiSelectStringList.builder()
            .value(List.of(option("first", "Billy Wright"), option("second", "Jane Wright")))
            .listItems(List.of(option("other", "Unselected defendant"))).build()).build();

        assertThat(rowsFor(warrant, raw)).containsExactly(
            new RiskAssessmentRow("Do you want to evict everyone at the property?", "No", List.of()),
            new RiskAssessmentRow("Who do you want to evict?", "Billy Wright", List.of("Jane Wright")));
    }

    @Test
    void shouldHideSelectedDefendantsWhenEvictingEveryone() {
        WarrantDetails warrant = WarrantDetails.builder()
            .peopleToEvict(PeopleToEvict.builder().evictEveryone(VerticalYesNo.YES).build()).build();
        RawWarrantDetails raw = RawWarrantDetails.builder().selectedDefendants(DynamicMultiSelectStringList.builder()
            .value(List.of(option("stale", "Previously selected defendant"))).build()).build();

        assertThat(rowsFor(warrant, raw)).containsExactly(
            new RiskAssessmentRow("Do you want to evict everyone at the property?", "Yes", List.of()));
    }

    @ParameterizedTest
    @EnumSource(RiskCategory.class)
    void shouldPassOnlyTheSelectedRiskAndItsDescription(RiskCategory category) {
        WarrantDetails warrant = WarrantDetails.builder().anyRiskToBailiff(YesNoNotSure.YES)
            .riskCategories(Set.of(category)).riskDetails(allRiskDetails()).build();

        assertThat(rowsFor(warrant, null)).containsExactly(new RiskAssessmentRow(
            "Does anyone living at the property pose a risk to the bailiff?", "Yes",
            List.of(category.getLabel(), description(category))));
    }

    @Test
    void shouldPassAllSelectedRiskDescriptionsInCategoryOrder() {
        WarrantDetails warrant = WarrantDetails.builder().anyRiskToBailiff(YesNoNotSure.YES)
            .riskCategories(Set.of(RiskCategory.values())).riskDetails(allRiskDetails()).build();
        List<String> details = new ArrayList<>();
        for (RiskCategory category : RiskCategory.values()) {
            details.add(category.getLabel());
            details.add(description(category));
        }

        assertThat(rowsFor(warrant, null)).containsExactly(new RiskAssessmentRow(
            "Does anyone living at the property pose a risk to the bailiff?", "Yes", details));
    }

    @ParameterizedTest
    @EnumSource(value = YesNoNotSure.class, names = {"NO", "NOT_SURE"})
    void shouldSuppressStaleRiskAndVulnerabilityDetailsForOtherAnswers(YesNoNotSure answer) {
        WarrantDetails warrant = WarrantDetails.builder().anyRiskToBailiff(answer)
            .riskCategories(Set.of(RiskCategory.values())).riskDetails(allRiskDetails()).build();
        RawWarrantDetails raw = RawWarrantDetails.builder().vulnerablePeoplePresent(answer)
            .vulnerableAdultsChildren(VulnerableAdultsChildren.builder()
                .vulnerableCategory(VulnerableCategory.VULNERABLE_ADULTS)
                .vulnerableReasonText("Stale reason").build()).build();

        assertThat(rowsFor(warrant, raw)).containsExactly(
            new RiskAssessmentRow("Does anyone living at the property pose a risk to the bailiff?",
                                  answer.getLabel(), List.of()),
            new RiskAssessmentRow("Is anyone living at the property vulnerable?", answer.getLabel(), List.of()));
    }

    @ParameterizedTest
    @NullAndEmptySource
    void shouldHandleMissingOrEmptyRiskCategories(Set<RiskCategory> categories) {
        WarrantDetails warrant = WarrantDetails.builder().anyRiskToBailiff(YesNoNotSure.YES)
            .riskCategories(categories).riskDetails(allRiskDetails()).build();

        assertThat(rowsFor(warrant, null)).containsExactly(new RiskAssessmentRow(
            "Does anyone living at the property pose a risk to the bailiff?", "Yes", List.of()));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    void shouldOmitBlankDescriptions(String details) {
        WarrantDetails warrant = WarrantDetails.builder().anyRiskToBailiff(YesNoNotSure.YES)
            .riskCategories(Set.of(RiskCategory.VIOLENT_OR_AGGRESSIVE))
            .riskDetails(RiskDetails.builder().violentDetails(details).build()).build();

        assertThat(rowsFor(warrant, null)).containsExactly(new RiskAssessmentRow(
            "Does anyone living at the property pose a risk to the bailiff?", "Yes",
            List.of(RiskCategory.VIOLENT_OR_AGGRESSIVE.getLabel())));
    }

    @Test
    void shouldLeaveTextEscapingToTheRenderer() {
        String details = "<script>untrusted</script>\n${caseTitleMarkdown}";
        WarrantDetails warrant = WarrantDetails.builder().anyRiskToBailiff(YesNoNotSure.YES)
            .riskCategories(Set.of(RiskCategory.VIOLENT_OR_AGGRESSIVE))
            .riskDetails(RiskDetails.builder().violentDetails(details).build()).build();

        assertThat(rowsFor(warrant, null).getFirst().getDetails())
            .containsExactly(RiskCategory.VIOLENT_OR_AGGRESSIVE.getLabel(), details);
    }

    @ParameterizedTest
    @EnumSource(VulnerableCategory.class)
    void shouldPassTheVulnerableCategoryAndReason(VulnerableCategory category) {
        RawWarrantDetails raw = RawWarrantDetails.builder().vulnerablePeoplePresent(YesNoNotSure.YES)
            .vulnerableAdultsChildren(VulnerableAdultsChildren.builder()
                .vulnerableCategory(category).vulnerableReasonText("Support required").build()).build();

        assertThat(rowsFor(WarrantDetails.builder().build(), raw)).containsExactly(new RiskAssessmentRow(
            "Is anyone living at the property vulnerable?", "Yes", List.of(category.getLabel(), "Support required")));
    }

    @ParameterizedTest
    @EnumSource(VerticalYesNo.class)
    void shouldPassConditionalDetailsOnlyForYesAnswers(VerticalYesNo answer) {
        WarrantDetails warrant = WarrantDetails.builder().defendantsDOBKnown(answer)
            .defendantsDOB(DefendantsDOB.builder().defendantsDOBDetails("Billy: 1 February 1978").build())
            .propertyAccessDetails(PropertyAccessDetails.builder().isDifficultToAccessProperty(answer)
                .clarificationOnAccessDifficultyText("Communal entrance").build())
            .additionalInformation(AdditionalInformation.builder().additionalInformationSelect(answer)
                .additionalInformationDetails("Parking available").build()).build();
        boolean yes = answer == VerticalYesNo.YES;

        assertThat(rowsFor(warrant, null)).containsExactly(
            new RiskAssessmentRow("Do you know the defendants’ dates of birth?", answer.getLabel(),
                                  yes ? List.of("Billy: 1 February 1978") : List.of()),
            new RiskAssessmentRow("Is it difficult to access the property?", answer.getLabel(),
                                  yes ? List.of("Communal entrance") : List.of()),
            new RiskAssessmentRow("Do you want to tell us anything else that could help with the eviction?",
                                  answer.getLabel(), yes ? List.of("Parking available") : List.of()));
    }

    @Test
    void shouldHideUnansweredQuestionsAndTheirStaleDetails() {
        WarrantDetails warrant = WarrantDetails.builder()
            .defendantsDOB(DefendantsDOB.builder().defendantsDOBDetails("Stale DOB").build())
            .riskCategories(Set.of(RiskCategory.VIOLENT_OR_AGGRESSIVE)).riskDetails(allRiskDetails())
            .propertyAccessDetails(PropertyAccessDetails.builder().clarificationOnAccessDifficultyText("Stale").build())
            .additionalInformation(AdditionalInformation.builder()
                .additionalInformationDetails("Stale").build()).build();

        assertThat(rowsFor(warrant, RawWarrantDetails.builder().build())).isEmpty();
    }

    @Test
    void shouldUseTheSavedApplicationRatherThanTheResumableDraft() {
        pcsCase.setEnforcementOrder(EnforcementOrder.builder().warrantDetails(WarrantDetails.builder()
            .anyRiskToBailiff(YesNoNotSure.YES).riskCategories(Set.of(RiskCategory.FIREARMS_POSSESSION))
            .build()).build());

        assertThat(rowsFor(WarrantDetails.builder().anyRiskToBailiff(YesNoNotSure.NO).build(), null))
            .containsExactly(new RiskAssessmentRow(
                "Does anyone living at the property pose a risk to the bailiff?", "No", List.of()));
    }

    private List<RiskAssessmentRow> rowsFor(WarrantDetails warrant, RawWarrantDetails raw) {
        stubApplication(application(warrant, raw));
        stubInternalUser();
        when(renderer.render(eq(SUBMITTED_AT), anyList(), anyList(), eq(false))).thenReturn("Rendered assessment");

        view.setCaseFields(pcsCase, entity);

        assertThat(pcsCase.getRiskAssessmentMarkdown()).isEqualTo("Rendered assessment");
        verify(renderer).render(eq(SUBMITTED_AT), rowsCaptor.capture(), anyList(), eq(false));
        return rowsCaptor.getValue();
    }

    private void stubApplication(EnforcementOrderEntity application) {
        when(enforcementShowConditionsView.getRiskAssessmentApplication(entity)).thenReturn(Optional.of(application));
    }

    private void stubInternalUser() {
        when(userRoleService.getCurrentUserCaseRoles(CASE_REFERENCE))
            .thenReturn(new UserRoles("staff", List.of("bailiff")));
        when(userRoleService.isCurrentUserInternal()).thenReturn(true);
    }

    private EnforcementOrderEntity application(WarrantDetails warrant, RawWarrantDetails raw) {
        return EnforcementOrderEntity.builder()
            .statementOfTruth(StatementOfTruthEntity.builder()
                .completedDate(LocalDateTime.of(2026, 10, 10, 12, 0)).build())
            .enforcementOrder(EnforcementOrder.builder().warrantDetails(warrant)
                .rawWarrantDetails(raw).build()).build();
    }

    private RiskDetails allRiskDetails() {
        return RiskDetails.builder()
            .violentDetails(description(RiskCategory.VIOLENT_OR_AGGRESSIVE))
            .firearmsDetails(description(RiskCategory.FIREARMS_POSSESSION))
            .criminalDetails(description(RiskCategory.CRIMINAL_OR_ANTISOCIAL))
            .verbalThreatsDetails(description(RiskCategory.VERBAL_OR_WRITTEN_THREATS))
            .protestGroupDetails(description(RiskCategory.PROTEST_GROUP_MEMBER))
            .policeSocialServicesDetails(description(RiskCategory.AGENCY_VISITS))
            .animalsDetails(description(RiskCategory.AGGRESSIVE_ANIMALS)).build();
    }

    private String description(RiskCategory category) {
        return "Description for " + category.name();
    }

    private DynamicStringListElement option(String code, String label) {
        return DynamicStringListElement.builder().code(code).label(label).build();
    }
}
