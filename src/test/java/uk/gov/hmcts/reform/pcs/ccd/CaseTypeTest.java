package uk.gov.hmcts.reform.pcs.ccd;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.ConfigBuilderImpl;
import uk.gov.hmcts.ccd.sdk.api.AccessType;
import uk.gov.hmcts.ccd.sdk.api.AccessTypeRole;
import uk.gov.hmcts.ccd.sdk.api.CaseCategory;
import uk.gov.hmcts.ccd.sdk.api.PropertyUtils;
import uk.gov.hmcts.ccd.sdk.api.Search;
import uk.gov.hmcts.ccd.sdk.api.SearchCases;
import uk.gov.hmcts.ccd.sdk.api.Tab;
import uk.gov.hmcts.ccd.sdk.api.Tab.TabBuilder;
import uk.gov.hmcts.ccd.sdk.api.TabField;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.AccessProfile;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CaseTypeTest {

    @InjectMocks
    private CaseType caseType;

    @Mock
    private ConfigBuilderImpl<PCSCase, State, AccessProfile> builder;

    @Mock
    private PropertyUtils utils;

    @Test
    void shouldGetCaseType() {
        // When
        String caseTyp = CaseType.getCaseType();

        // Then
        assertThat(caseTyp).contains("PCS");
    }

    @Test
    void shouldNotBeSuffixedCaseTypeWhenSuffixAbsentOrBlank() {
        // Canonical PCS (indexed into global search): unset or blank CASE_TYPE_SUFFIX.
        // The pipeline encodes "canonical" as either unset or an empty string (see Jenkinsfile_CNP).
        assertThat(CaseType.isSuffixed(null)).isFalse();
        assertThat(CaseType.isSuffixed("")).isFalse();
        assertThat(CaseType.isSuffixed("   ")).isFalse();
    }

    @Test
    void shouldBeSuffixedCaseTypeWhenSuffixSet() {
        // Suffixed (e.g. PCS-STAGING, PR previews) -> NOT indexed into global search.
        assertThat(CaseType.isSuffixed("staging")).isTrue();
        assertThat(CaseType.isSuffixed("1234")).isTrue();
    }

    @Test
    void shouldGetJurisdictionId() {
        // When
        String jurisdictionId = CaseType.getJurisdictionId();

        // Then
        assertThat(jurisdictionId).contains("PCS");
    }

    @Test
    void shouldGetCaseTypeName() {
        // When
        String caseTypeName = CaseType.getCaseTypeName();

        // Then
        assertThat(caseTypeName).contains("Possession");
    }

    @Test
    void shouldConfigureCaseTypeTabs() {
        // Given
        final TabBuilder<PCSCase, AccessProfile> nextStepsTabBuilder = TabBuilder.builder(PCSCase.class, utils);
        final TabBuilder<PCSCase, AccessProfile> riskAssessmentTabBuilder = TabBuilder.builder(PCSCase.class, utils);
        final TabBuilder<PCSCase, AccessProfile> summaryTabBuilder = TabBuilder.builder(PCSCase.class, utils);
        final TabBuilder<PCSCase, AccessProfile> caseHistoryTabBuilder = TabBuilder.builder(PCSCase.class, utils);
        final TabBuilder<PCSCase, AccessProfile> hiddenTabBuilder = TabBuilder.builder(PCSCase.class, utils);
        final TabBuilder<PCSCase, AccessProfile> serviceRequestTabBuilder = TabBuilder.builder(PCSCase.class, utils);
        final TabBuilder<PCSCase, AccessProfile> paymentHistoryTabBuilder = TabBuilder.builder(PCSCase.class, utils);
        final Tab.TabBuilder<PCSCase, AccessProfile> caseNotesTabBuilder = Tab.TabBuilder.builder(PCSCase.class, utils);
        final TabBuilder<PCSCase, AccessProfile> caseLinksTabBuilder = TabBuilder.builder(PCSCase.class, utils);
        final TabBuilder<PCSCase, AccessProfile> caseFileViewTabBuilder = TabBuilder.builder(PCSCase.class, utils);
        final TabBuilder<PCSCase, AccessProfile> casePartiesTabBuilder = TabBuilder.builder(PCSCase.class, utils);
        final Tab.TabBuilder<PCSCase, AccessProfile> caseFlagsTabBuilder = Tab.TabBuilder.builder(PCSCase.class, utils);
        final Tab.TabBuilder<PCSCase, AccessProfile> supportTabBuilder = Tab.TabBuilder.builder(PCSCase.class, utils);
        final Tab.TabBuilder<PCSCase, AccessProfile> caseDetailsTabBuilder =
            Tab.TabBuilder.builder(PCSCase.class, utils);
        final Tab.TabBuilder<PCSCase, AccessProfile> judicialNotesTabBuilder =
            Tab.TabBuilder.builder(PCSCase.class, utils);
        final Search.SearchBuilder<PCSCase, AccessProfile> searchBuilder =
            Search.SearchBuilder.builder(PCSCase.class, utils);
        final SearchCases.SearchCasesBuilder<PCSCase> searchCasesBuilder =
            SearchCases.SearchCasesBuilder.builder(PCSCase.class, utils);
        final AccessType.AccessTypeBuilder accessTypeBuilder =
            AccessType.AccessTypeBuilder.builder("accessTypeId");
        final AccessTypeRole.AccessTypeRoleBuilder accessTypeRoleBuilder =
            AccessTypeRole.AccessTypeRoleBuilder.builder("accessTypeId");

        when(builder.searchInputFields()).thenReturn(searchBuilder);
        when(builder.searchCasesFields()).thenReturn(searchCasesBuilder);
        when(builder.searchResultFields()).thenReturn(searchBuilder);
        when(builder.workBasketResultFields()).thenReturn(searchBuilder);
        when(builder.tab("nextSteps", "Next steps")).thenReturn(nextStepsTabBuilder);
        when(builder.tab("summary", "Summary")).thenReturn(summaryTabBuilder);
        when(builder.tab("CaseHistory", "History")).thenReturn(caseHistoryTabBuilder);
        when(builder.tab("hidden", "HiddenFields")).thenReturn(hiddenTabBuilder);
        when(builder.tab("serviceRequest", "Service Request")).thenReturn(serviceRequestTabBuilder);
        when(builder.tab("paymentHistory", "Payment History")).thenReturn(paymentHistoryTabBuilder);
        when(builder.tab("notes", "Notes")).thenReturn(caseNotesTabBuilder);
        when(builder.tab("caseLinks", "Linked Cases")).thenReturn(caseLinksTabBuilder);
        when(builder.tab("caseFileView", "Case File View")).thenReturn(caseFileViewTabBuilder);
        when(builder.tab("caseParties", "Case Parties")).thenReturn(casePartiesTabBuilder);
        when(builder.tab("caseFlags", "Case flags")).thenReturn(caseFlagsTabBuilder);
        when(builder.tab("support", "Support")).thenReturn(supportTabBuilder);
        when(builder.tab("caseDetails", "Case Details")).thenReturn(caseDetailsTabBuilder);
        final TabBuilder<PCSCase, AccessProfile> messagesTabBuilder = TabBuilder.builder(PCSCase.class, utils);
        when(builder.tab("Messages", "Messages")).thenReturn(messagesTabBuilder);
        final TabBuilder<PCSCase, AccessProfile> notificationsTabBuilder = TabBuilder.builder(PCSCase.class, utils);
        when(builder.tab("notifications", "Notifications")).thenReturn(notificationsTabBuilder);
        final TabBuilder<PCSCase, AccessProfile> ordersTabBuilder = TabBuilder.builder(PCSCase.class, utils);
        when(builder.tab("orders", "Orders")).thenReturn(ordersTabBuilder);
        final TabBuilder<PCSCase, AccessProfile> caseHearingsTabBuilder = TabBuilder.builder(PCSCase.class, utils);
        when(builder.tab("caseHearings", "Case hearings")).thenReturn(caseHearingsTabBuilder);
        when(builder.tab("judicialNotes", "Judicial notes")).thenReturn(judicialNotesTabBuilder);
        when(builder.tab("riskAssessment", "Risk assessment")).thenReturn(riskAssessmentTabBuilder);
        when(builder.categories(AccessProfile.GA_CLAIMANT_SOLICITOR))
            .thenReturn(CaseCategory.CaseCategoryBuilder.builder(AccessProfile.GA_CLAIMANT_SOLICITOR));
        lenient().when(builder.accessType(anyString())).thenReturn(accessTypeBuilder);
        lenient().when(builder.accessTypeRole(anyString())).thenReturn(accessTypeRoleBuilder);
        when(utils.getPropertyName(eq(PCSCase.class), any())).thenReturn("casePaymentHistoryViewer");

        // When
        caseType.configure(builder);
        final Tab<PCSCase, AccessProfile> nextStepsTab = nextStepsTabBuilder.build();
        final Tab<PCSCase, AccessProfile> summaryTab = summaryTabBuilder.build();
        final Tab<PCSCase, AccessProfile> caseHistoryTab = caseHistoryTabBuilder.build();
        final Tab<PCSCase, AccessProfile> hiddenTab = hiddenTabBuilder.build();
        final Tab<PCSCase, AccessProfile> serviceRequestTab = serviceRequestTabBuilder.build();
        final Tab<PCSCase, AccessProfile> paymentHistoryTab = paymentHistoryTabBuilder.build();
        final Tab<PCSCase, AccessProfile> caseLinksTab = caseLinksTabBuilder.build();
        final Tab<PCSCase, AccessProfile> casePartiesTab = casePartiesTabBuilder.build();
        final Tab<PCSCase, AccessProfile> caseFileViewTab = caseFileViewTabBuilder.build();
        final Tab<PCSCase, AccessProfile> caseDetailsTab = caseDetailsTabBuilder.build();
        final Tab<PCSCase, AccessProfile> caseNotesTab = caseNotesTabBuilder.build();
        final Tab<PCSCase, AccessProfile> caseFlagsTab = caseFlagsTabBuilder.build();
        final Tab<PCSCase, AccessProfile> supportTab = supportTabBuilder.build();
        final Tab<PCSCase, AccessProfile> messagesTab = messagesTabBuilder.build();
        final Tab<PCSCase, AccessProfile> notificationsTab = notificationsTabBuilder.build();
        final Tab<PCSCase, AccessProfile> ordersTab = ordersTabBuilder.build();
        final Tab<PCSCase, AccessProfile> caseHearingsTab = caseHearingsTabBuilder.build();
        final Tab<PCSCase, AccessProfile> judicialNotesTab = judicialNotesTabBuilder.build();

        // Then
        assertThat(nextStepsTab.getFields()).extracting(TabField::getId).contains("nextStepsMarkdown");
        assertThat(summaryTab.getFields()).extracting(TabField::getId).contains("confirmEvictionSummaryMarkup");
        assertThat(caseHistoryTab.getFields()).extracting(TabField::getId).contains("caseHistory");
        assertThat(hiddenTab.getFields()).hasSize(7);
        assertThat(hiddenTab.getFields())
            .filteredOn(field -> "enfShowConditions_CanViewRiskAssessment".equals(field.getId()))
            .singleElement().satisfies(field ->
                assertThat(field.getShowCondition()).isEqualTo(ShowConditions.NEVER_SHOW));
        assertThat(serviceRequestTab.getFields()).extracting(TabField::getId).contains("waysToPay");
        assertThat(paymentHistoryTab.getFields()).extracting(TabField::getId)
            .containsExactly("casePaymentHistoryViewer");
        assertThat(paymentHistoryTab.getShowCondition())
            .isEqualTo("[STATE]!=\"AWAITING_SUBMISSION_TO_HMCTS\"");
        assertThat(messagesTab.getShowCondition())
            .isEqualTo("[STATE]!=\"AWAITING_SUBMISSION_TO_HMCTS\" AND featureFlags.makeOrderEnabled=\"YES\"");
        assertThat(notificationsTab.getShowCondition()).isEqualTo(
            "[STATE]!=\"AWAITING_SUBMISSION_TO_HMCTS\" AND featureFlags.hearingAndNotificationTabsEnabled=\"YES\"");
        assertThat(notificationsTab.getFields()).extracting(TabField::getId)
            .containsExactly("notificationsMarkdownLabel", "notificationsMarkdown");
        assertThat(ordersTab.getFields()).extracting(TabField::getId)
            .containsExactly("orderListMarkdownLabel", "orderListMarkdown");
        assertThat(ordersTab.getShowCondition()).isEqualTo("featureFlags.makeOrderEnabled=\"YES\"");
        assertThat(caseLinksTab.getFields()).extracting(TabField::getShowCondition)
            .contains("LinkedCasesComponentLauncher!=\"\"");
        assertThat(caseFileViewTab.getFields()).hasSize(1);
        assertThat(casePartiesTab.getFields()).extracting(TabField::getId).contains("casePartiesTab_ClaimantDetails");
        assertThat(caseDetailsTab.getFields()).extracting(TabField::getId).contains("detailsTab_ClaimDetails");
        assertThat(caseNotesTab.getFields()).extracting(TabField::getId).contains("caseReviewDatesMarkdown");
        assertThat(caseNotesTab.getFields()).extracting(TabField::getId).doesNotContain("caseReviewDates");
        assertThat(summaryTab.getFields()).extracting(TabField::getId)
            .contains("summaryTab_OccupationContractOrLicenceDetails");
        assertThat(judicialNotesTab.getShowCondition()).isEqualTo("featureFlags.caseManagementR2Enabled=\"YES\"");
        Tab<PCSCase, AccessProfile> riskAssessmentTab = riskAssessmentTabBuilder.build();
        assertThat(riskAssessmentTab.getForRoles()).isEmpty();
        assertThat(riskAssessmentTab.getShowCondition())
            .isEqualTo("enfShowConditions_CanViewRiskAssessment=\"Yes\"");
        assertThat(riskAssessmentTab.getFields()).extracting(TabField::getId).containsExactly(
            "riskAssessmentInternalMarkdownLabel", "riskAssessmentInternalMarkdown",
            "riskAssessmentClaimantMarkdownLabel", "riskAssessmentClaimantMarkdown"
        );
        assertThat(riskAssessmentTab.getFields())
            .filteredOn(field -> field.getId().endsWith("MarkdownLabel"))
            .allSatisfy(field -> assertThat(field.getShowCondition()).isNull());
        // One tab per topic: field permissions decide who sees it, so no tab but Support names roles.
        for (Tab<PCSCase, AccessProfile> tab : List.of(nextStepsTab, summaryTab, caseHistoryTab, hiddenTab,
            serviceRequestTab, paymentHistoryTab, caseLinksTab, casePartiesTab, caseFileViewTab, caseDetailsTab,
            caseNotesTab, caseFlagsTab, judicialNotesTab, messagesTab, notificationsTab, ordersTab, caseHearingsTab)) {
            assertThat(tab.getForRoles()).as(tab.getTabID()).isEmpty();
        }
        verify(builder).tabsRespectDeclaredFieldAccess();
        assertThat(summaryTab.getFields()).extracting(TabField::getId)
            .contains("summaryHeading", "claimantDetailsHeading");
        assertThat(caseDetailsTab.getFields()).extracting(TabField::getId)
            .contains("caseDetailsHeading", "claimantDetailsHeading");
        assertThat(showCondition(summaryTab, "claimantDetailsHeading")).isEqualTo("summaryTab_ClaimantDetails!=\"\"");
        assertThat(showCondition(summaryTab, "defendantDetailsHeading")).isEqualTo("summaryTab_DefendantDetails!=\"\"");
        assertThat(showCondition(caseDetailsTab, "claimantDetailsHeading"))
            .isEqualTo("detailsTab_ClaimantInformation!=\"\"");
        assertThat(showCondition(caseDetailsTab, "defendantDetailsHeading"))
            .isEqualTo("detailsTab_DefendantInformationDetails!=\"\"");
        assertThat(judicialNotesTab.getFields()).extracting(TabField::getId)
            .containsExactly("judicialNotesMarkdownLabel", "judicialNotesMarkdown");
        assertThat(supportTab.getForRoles())
            .containsExactlyInAnyOrder(CaseType.DEFENDANT_SUPPORT_TAB_ROLES);
        assertThat(supportTab.getForRoles()).doesNotHaveDuplicates();
        verify(builder).omitHistoryForRoles(CaseType.NON_INTERNAL_HISTORY_ROLES);

        assertThat(supportTab.getFields()).hasSize(2);
        assertThat(supportTab.getFields()).extracting(TabField::getDisplayContextParameter)
            .containsExactly("#ARGUMENT(READ,EXTERNAL)", "#ARGUMENT(Flags)");
        assertThat(supportTab.getFields()).extracting(TabField::getShowCondition)
            .containsExactly(null, "flagLauncherExternal!=\"\"");
        assertThat(supportTab.getShowCondition())
            .isEqualTo("[STATE]!=\"AWAITING_SUBMISSION_TO_HMCTS\"");
    }

    @Test
    void shouldNotRepeatAnAccessProfileWithinATabRoleSet() {
        assertThat(CaseType.DEFENDANT_SUPPORT_TAB_ROLES).doesNotHaveDuplicates();
        assertThat(CaseType.INTERNAL_TAB_ROLES).doesNotHaveDuplicates();
    }

    @Test
    void shouldGrantTheSupportTabToEveryDefendantSideProfile() {
        assertThat(CaseType.DEFENDANT_SUPPORT_TAB_ROLES).containsExactlyInAnyOrder(
            AccessProfile.CITIZEN,
            AccessProfile.DEFENDANT,
            AccessProfile.GA_DEFENDANT_SOLICITOR);
    }

    @Test
    void shouldNotGrantTheSupportTabToAnyClaimantSideOrInternalProfile() {
        assertThat(CaseType.DEFENDANT_SUPPORT_TAB_ROLES)
            .doesNotContain(AccessProfile.CLAIMANT,
                            AccessProfile.GA_CLAIMANT_SOLICITOR,
                            AccessProfile.CLAIMANT_SOLICITOR,
                            AccessProfile.PCS_SOLICITOR)
            .doesNotContainAnyElementsOf(Arrays.asList(CaseType.INTERNAL_TAB_ROLES));
    }

    @Test
    void shouldShutterServiceWhenShutterFlagEnabled() {
        // Given
        stubBuilderForConfigure();
        ReflectionTestUtils.setField(caseType, "shutterService", true);

        // When
        caseType.configure(builder);

        // Then
        verify(builder).shutterService();
    }

    @Test
    void shouldNotShutterServiceWhenShutterFlagDisabled() {
        // Given
        stubBuilderForConfigure();
        ReflectionTestUtils.setField(caseType, "shutterService", false);

        // When
        caseType.configure(builder);

        // Then
        verify(builder, never()).shutterService();
    }

    private void stubBuilderForConfigure() {
        final Search.SearchBuilder<PCSCase, AccessProfile> searchBuilder =
            Search.SearchBuilder.builder(PCSCase.class, utils);
        final SearchCases.SearchCasesBuilder<PCSCase> searchCasesBuilder =
            SearchCases.SearchCasesBuilder.builder(PCSCase.class, utils);

        when(builder.searchInputFields()).thenReturn(searchBuilder);
        when(builder.searchCasesFields()).thenReturn(searchCasesBuilder);
        when(builder.searchResultFields()).thenReturn(searchBuilder);
        when(builder.workBasketResultFields()).thenReturn(searchBuilder);
        lenient().when(builder.accessType(anyString()))
            .thenReturn(AccessType.AccessTypeBuilder.builder("accessTypeId"));
        lenient().when(builder.accessTypeRole(anyString()))
            .thenReturn(AccessTypeRole.AccessTypeRoleBuilder.builder("accessTypeId"));
        when(builder.tab("nextSteps", "Next steps")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("summary", "Summary")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("CaseHistory", "History")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("hidden", "HiddenFields")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("serviceRequest", "Service Request")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("paymentHistory", "Payment History")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("notes", "Notes")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("caseLinks", "Linked Cases")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("caseFileView", "Case File View")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("caseParties", "Case Parties")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("caseFlags", "Case flags")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("support", "Support")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("Messages", "Messages")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("notifications", "Notifications")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("orders", "Orders")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("caseHearings", "Case hearings")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("caseDetails", "Case Details")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("judicialNotes", "Judicial notes")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.tab("riskAssessment", "Risk assessment")).thenReturn(TabBuilder.builder(PCSCase.class, utils));
        when(builder.categories(AccessProfile.GA_CLAIMANT_SOLICITOR))
            .thenReturn(CaseCategory.CaseCategoryBuilder.builder(AccessProfile.GA_CLAIMANT_SOLICITOR));
    }

    private static String showCondition(Tab<PCSCase, AccessProfile> tab, String fieldId) {
        return tab.getFields().stream()
            .filter(field -> field.getId().equals(fieldId))
            .map(TabField::getShowCondition)
            .findFirst()
            .orElseThrow();
    }
}
