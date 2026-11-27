package uk.gov.hmcts.reform.pcs.ccd;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reads the definition written by {@code generateCCDConfig} and pins what HDPI-9534 relies on:
 * one tab per topic, and field permissions deciding who sees it. Runs from the {@code definitionTest} task.
 */
@Tag("ccd-definition")
class GeneratedDefinitionTest {

    private static final Path DEFINITION_DIR = Path.of("build/definitions", CaseType.getCaseType());
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final Set<String> INTERNAL_PROFILES = Set.of(
        "judge", "leadership-judge", "circuit-judge", "fee-paid-judge",
        "ctsc", "hearing-centre-admin", "wlu-admin"
    );
    private static final Set<String> PARTY_VISIBLE_PROFILES = union(INTERNAL_PROFILES, Set.of(
        "citizen", "[DEFENDANT]", "defendant-solicitor",
        "caseworker-pcs-solicitor", "claimant", "claimant-solicitor"
    ));
    private static final Set<String> JUDICIAL_PROFILES = Set.of(
        "judge", "leadership-judge", "circuit-judge", "fee-paid-judge"
    );
    private static final Set<String> DEFENDANT_PROFILES = Set.of(
        "[DEFENDANT]", "defendant-solicitor", "[DEFENDANTSOLICITOR]"
    );
    private static final Set<String> DOCUMENT_PROFILES = union(PARTY_VISIBLE_PROFILES, Set.of(
        "[CLAIMANTSOLICITOR]", "[DEFENDANTSOLICITOR]",
        // HDPI-9526: team leaders move documents between Case File View folders
        "ctsc-team-leader", "hearing-centre-team-leader", "wlu-team-leader"
    ));

    /** field id -> profiles with R. */
    private static Map<String, Set<String>> readers;
    /** tab id -> rows of that tab file. */
    private static Map<String, List<JsonNode>> tabs;

    @BeforeAll
    static void loadDefinition() throws IOException {
        assertThat(DEFINITION_DIR).as("run generateCCDConfig first").isDirectory();
        readers = new HashMap<>();
        for (JsonNode row : rows(DEFINITION_DIR.resolve("AuthorisationCaseField"))) {
            if (row.get("CRUD").asText().contains("R")) {
                readers.computeIfAbsent(row.get("CaseFieldID").asText(), k -> new HashSet<>())
                    .add(row.get("UserRole").asText());
            }
        }
        tabs = new TreeMap<>();
        try (Stream<Path> files = Files.list(DEFINITION_DIR.resolve("CaseTypeTab"))) {
            files.sorted().forEach(file -> {
                List<JsonNode> tabRows = rows(file);
                tabs.put(tabRows.getFirst().get("TabID").asText(), tabRows);
            });
        }
    }

    @Test
    void everyTabExceptSupportIsWrittenOnceWithNoRole() {
        Map<String, List<String>> roleByTab = new TreeMap<>();
        tabs.forEach((tabId, tabRows) -> roleByTab.put(tabId, tabRows.stream()
            .map(row -> row.path("UserRole").asText(""))
            .filter(role -> !role.isEmpty())
            .distinct()
            .toList()));

        assertThat(roleByTab).hasSize(20);
        roleByTab.forEach((tabId, roles) -> {
            if (tabId.startsWith("support")) {
                assertThat(roles).as(tabId).hasSize(1);
            } else {
                assertThat(roles).as(tabId).isEmpty();
            }
        });
    }

    @Test
    void noProfilePairSeesTheSameTabTwiceExceptSupport() {
        List<String> profiles = readers.values().stream().flatMap(Set::stream).distinct().sorted().toList();
        List<String> duplicates = new ArrayList<>();
        for (int i = 0; i < profiles.size(); i++) {
            for (int j = i + 1; j < profiles.size(); j++) {
                Set<String> held = Set.of(profiles.get(i), profiles.get(j));
                Map<String, Integer> seen = new HashMap<>();
                tabs.values().forEach(tabRows -> {
                    if (visible(tabRows, held)) {
                        seen.merge(tabRows.getFirst().get("TabLabel").asText(), 1, Integer::sum);
                    }
                });
                seen.forEach((label, count) -> {
                    if (count > 1 && !label.equals("Support")) {
                        duplicates.add(label + " for " + held);
                    }
                });
            }
        }
        assertThat(duplicates).isEmpty();
    }

    @Test
    void onlyJudiciaryAndHearingCentreStaffCanReadCaseBundles() {
        assertThat(readers.get("caseBundles")).containsExactlyInAnyOrderElementsOf(
            union(JUDICIAL_PROFILES, Set.of("hearing-centre-admin", "hearing-centre-team-leader")));
    }

    @Test
    void onlyTheClaimantSideAndPaymentStaffCanReadTheClaimFee() {
        assertThat(readers.get("claimFee")).containsExactlyInAnyOrder(
            "[CREATOR]", "claimant", "[CLAIMANTSOLICITOR]", "claimant-solicitor",
            "judge", "fee-paid-judge", "circuit-judge", "leadership-judge",
            "hearing-centre-team-leader", "hearing-centre-admin", "ctsc-team-leader", "ctsc",
            "wlu-team-leader", "wlu-admin");
        assertThat(readers.get("claimFee")).doesNotContainAnyElementsOf(union(DEFENDANT_PROFILES, Set.of("citizen")));
    }

    @Test
    void theCitizenClaimantEventsAreNotGrantedToAnyoneOnTheClaimantSide() {
        Map<String, Set<String>> grantedProfiles = new HashMap<>();
        rows(DEFINITION_DIR.resolve("AuthorisationCaseEvent")).forEach(row -> {
            String eventId = row.get("CaseEventID").asText();
            if (eventId.equals("makeAnApplication") || eventId.equals("uploadDocuments")) {
                grantedProfiles.computeIfAbsent(eventId, k -> new HashSet<>()).add(row.get("UserRole").asText());
            }
        });

        Set<String> claimantSide = Set.of(
            "[CREATOR]", "[CLAIMANTSOLICITOR]", "claimant", "claimant-solicitor", "caseworker-pcs-solicitor");
        assertThat(grantedProfiles).containsOnlyKeys("makeAnApplication", "uploadDocuments");
        grantedProfiles.forEach((eventId, profiles) -> {
            assertThat(profiles).as(eventId).contains("citizen", "[DEFENDANT]", "defendant-solicitor");
            assertThat(profiles).as(eventId).doesNotContainAnyElementsOf(claimantSide);
        });
    }

    @Test
    void theCitizenClaimantApplicationAndUploadFieldsAreNotAccessibleToTheClaimantSide() {
        Set<String> claimantSide = Set.of(
            "[CREATOR]", "[CLAIMANTSOLICITOR]", "claimant", "claimant-solicitor", "caseworker-pcs-solicitor");
        for (String fieldId : List.of("citizenGenAppRequest", "uploadedAdditionalDocuments",
                                      "showRelatedApplicationsPage", "relatedApplicationOptions",
                                      "selectedRelatedApplicationId")) {
            assertThat(readers.get(fieldId)).as(fieldId).contains("citizen")
                .doesNotContainAnyElementsOf(claimantSide);
        }
    }

    @Test
    void historyStaysInternal() {
        assertThat(readers.get("caseHistory")).containsExactlyInAnyOrderElementsOf(INTERNAL_PROFILES);
    }

    @Test
    void historyTabHoldsOnlyTheHistoryViewer() {
        assertThat(tabs.get("CaseHistory")).extracting(row -> row.get("CaseFieldID").asText())
            .containsExactly("caseHistory");
    }

    /**
     * A field with no declared access on a role-less tab is readable by every profile and would surface
     * the tab to all of them. Only these four are meant to be.
     */
    @Test
    void onlyKnownFieldsOnRoleLessTabsAreReadableByEveryProfile() {
        // featureFlags declares no access, so its readers are exactly the profiles the SDK grants to undeclared fields.
        Set<String> everyProfile = readers.get("featureFlags");
        assertThat(everyProfile).hasSizeGreaterThan(PARTY_VISIBLE_PROFILES.size());
        List<String> everyoneReadable = new ArrayList<>();
        tabs.forEach((tabId, tabRows) -> {
            boolean roleLess = tabRows.stream().allMatch(row -> row.path("UserRole").asText("").isEmpty());
            if (roleLess) {
                tabRows.stream()
                    .map(row -> row.get("CaseFieldID").asText())
                    .filter(fieldId -> readers.getOrDefault(fieldId, Set.of()).containsAll(everyProfile))
                    .forEach(fieldId -> everyoneReadable.add(tabId + "/" + fieldId));
            }
        });
        assertThat(everyoneReadable).containsExactlyInAnyOrder(
            "nextSteps/nextStepsMarkdown", "nextSteps/nextStepsMarkdownLabel",
            "hidden/caseTitleMarkdown", "hidden/featureFlags",
            "hidden/formattedDefendantNames", "hidden/formattedPropertyAddress"
        );
    }

    @Test
    void headingsCarryTheAccessOfTheSectionTheyHead() {
        assertThat(readers.get("caseDetailsHeading")).containsExactlyInAnyOrderElementsOf(PARTY_VISIBLE_PROFILES);
        assertThat(readers.get("claimantDetailsHeading")).containsExactlyInAnyOrderElementsOf(PARTY_VISIBLE_PROFILES);
        assertThat(readers.get("judicialNotesMarkdownLabel")).containsExactlyInAnyOrderElementsOf(JUDICIAL_PROFILES);
        assertThat(readers.get("messagesMarkdownLabel")).containsExactlyInAnyOrderElementsOf(INTERNAL_PROFILES);
        assertThat(readers.get("messagesMarkdown")).containsExactlyInAnyOrderElementsOf(INTERNAL_PROFILES);
        assertThat(readers.get("caseReviewDatesMarkdownLabel")).containsExactlyInAnyOrderElementsOf(INTERNAL_PROFILES);
        assertThat(readers.get("orderListMarkdownLabel")).containsExactlyInAnyOrderElementsOf(INTERNAL_PROFILES);
        assertThat(readers.get("orderListMarkdown")).containsExactlyInAnyOrderElementsOf(INTERNAL_PROFILES);
    }

    @Test
    void caseHearingsTabUsesItsTabsFlagAndIsVisibleToStaffOnly() {
        Set<String> staffProfiles = Set.of("hearing-centre-admin", "hearing-centre-team-leader",
            "ctsc", "ctsc-team-leader", "wlu-admin", "wlu-team-leader");
        List<JsonNode> caseHearingsTab = tabs.get("caseHearings");

        assertThat(caseHearingsTab).extracting(row -> row.path("CaseFieldID").asText())
            .containsExactlyInAnyOrder("hearingListMarkdownLabel", "hearingListMarkdown");
        assertThat(caseHearingsTab).filteredOn(row -> row.path("TabFieldDisplayOrder").asInt() == 1)
            .singleElement().satisfies(row -> assertThat(row.path("TabShowCondition").asText())
                .contains("featureFlags.hearingAndNotificationTabsEnabled=\"YES\""));
        assertThat(readers.get("hearingListMarkdownLabel")).containsExactlyInAnyOrderElementsOf(staffProfiles);
        assertThat(readers.get("hearingListMarkdown")).containsExactlyInAnyOrderElementsOf(staffProfiles);
    }

    @Test
    void bailiffPersonasHaveRegisteredAmMappingsAndCaseTypePermissions() {
        List<JsonNode> mappings = rows(DEFINITION_DIR.resolve("RoleToAccessProfiles.json"));
        List<JsonNode> permissions = rows(DEFINITION_DIR.resolve("AuthorisationCaseType.json"));
        for (String role : List.of("bailiff", "bailiff-admin", "bailiff-manager")) {
            assertThat(mappings).filteredOn(row -> role.equals(row.path("RoleName").asText()))
                .singleElement().satisfies(row -> {
                    assertThat(row.path("AccessProfiles").asText()).isEqualTo(role);
                    assertThat(row.path("Disabled").asText()).isEqualTo("N");
                });
            assertThat(permissions).filteredOn(row -> role.equals(row.path("UserRole").asText()))
                .singleElement().satisfies(row -> assertThat(row.path("CRUD").asText()).isEqualTo("CRU"));
        }
        // Team Leader is the Manager persona, not a fourth AM role.
        assertThat(mappings).noneMatch(row -> "bailiff-team-leader".equals(row.path("RoleName").asText()));
    }

    @Test
    void basicEnforcementRoleHasOnlyTheExistingGlobalSearchAccessProfile() {
        assertThat(rows(DEFINITION_DIR.resolve("RoleToAccessProfiles.json")))
            .filteredOn(row -> "hmcts-enforcement".equals(row.path("RoleName").asText()))
            .singleElement().satisfies(row -> assertThat(row.path("AccessProfiles").asText()).isEqualTo("GS_profile"));
        assertThat(rows(DEFINITION_DIR.resolve("AuthorisationCaseType.json")))
            .filteredOn(row -> "GS_profile".equals(row.path("UserRole").asText()))
            .singleElement().satisfies(row -> assertThat(row.path("CRUD").asText()).isEqualTo("R"));
    }

    @Test
    void riskAssessmentDoesNotAddBailiffEventPermissions() {
        Set<String> roles = Set.of("bailiff", "bailiff-manager", "hmcts-enforcement");
        assertThat(rows(DEFINITION_DIR.resolve("AuthorisationCaseEvent")))
            .noneMatch(row -> roles.contains(row.path("UserRole").asText()));
        assertThat(rows(DEFINITION_DIR.resolve("AuthorisationCaseEvent")))
            .filteredOn(row -> "bailiff-admin".equals(row.path("UserRole").asText()))
            .extracting(row -> row.path("CaseEventID").asText())
            .containsExactly("ext:recordWarrantReturn");
    }

    @Test
    void riskAssessmentFieldsKeepInternalInformationSeparateFromClaimants() {
        Set<String> internal = union(INTERNAL_PROFILES, Set.of(
            "bailiff", "bailiff-admin", "bailiff-manager",
            "hearing-centre-team-leader", "ctsc-team-leader", "wlu-team-leader"
        ));
        for (String field : List.of("riskAssessmentInternalMarkdown", "riskAssessmentInternalMarkdownLabel")) {
            assertThat(readers.get(field)).containsExactlyInAnyOrderElementsOf(internal);
        }
        for (String field : List.of("riskAssessmentClaimantMarkdown", "riskAssessmentClaimantMarkdownLabel")) {
            assertThat(readers.get(field))
                .containsExactlyInAnyOrder("claimant", "claimant-solicitor", "[CLAIMANTSOLICITOR]");
        }
        assertThat(tabs.get("riskAssessment"))
            .filteredOn(row -> row.has("TabShowCondition"))
            .extracting(row -> row.get("TabShowCondition").asText())
            .containsExactly("enfShowConditions_CanViewRiskAssessment=\"Yes\"");
    }

    @Test
    void riskAssessmentTabConditionFieldIsRegisteredOnAHiddenTabForCcdImport() {
        String visibilityField = "enfShowConditions_CanViewRiskAssessment";
        assertThat(rows(DEFINITION_DIR.resolve("CaseField.json")))
            .filteredOn(row -> visibilityField.equals(row.path("ID").asText()))
            .singleElement().satisfies(row ->
                assertThat(row.path("FieldType").asText()).isEqualTo("EnforcementShowConditions"));
        assertThat(rows(DEFINITION_DIR.resolve("ComplexTypes")))
            .filteredOn(row -> "EnforcementShowConditions".equals(row.path("ID").asText()))
            .extracting(row -> row.path("ListElementCode").asText())
            .containsExactlyInAnyOrder("recordWarrantReturn", "canViewRiskAssessment");
        assertThat(rows(DEFINITION_DIR.resolve("CaseField.json")))
            .noneMatch(row -> row.path("ID").asText().startsWith("enfShowConditions_"));
        assertThat(tabs.get("hidden"))
            .filteredOn(row -> visibilityField.equals(row.path("CaseFieldID").asText()))
            .singleElement().satisfies(row ->
                assertThat(row.path("FieldShowCondition").asText()).isEqualTo(ShowConditions.NEVER_SHOW));
        assertThat(tabs.get("hidden"))
            .filteredOn(row -> row.has("TabShowCondition"))
            .extracting(row -> row.path("TabShowCondition").asText())
            .containsExactly(ShowConditions.NEVER_SHOW);
    }

    @Test
    void riskAssessmentMarkdownLabelsHaveNoAdditionalShowConditions() {
        assertThat(tabs.get("riskAssessment"))
            .filteredOn(row -> row.path("CaseFieldID").asText().endsWith("MarkdownLabel"))
            .hasSize(2)
            .allSatisfy(row -> assertThat(row.path("FieldShowCondition").asText()).isEmpty());
    }

    @Test
    void riskAssessmentRolesDoNotWidenExistingInternalUserFieldAccess() {
        for (String field : List.of("allClaimants", "allDefendants", "propertyAddress", "caseNameHmctsInternal")) {
            assertThat(readers.get(field)).as(field).isNotNull().doesNotContain("bailiff", "bailiff-manager");
        }
    }

    @Test
    void riskAssessmentShowConditionIsReadableByTheSameUsersAsTheTab() {
        Set<String> profiles = union(readers.get("riskAssessmentInternalMarkdownLabel"),
                                     Set.of("claimant", "claimant-solicitor", "[CLAIMANTSOLICITOR]"));
        assertThat(readers.get("enfShowConditions_CanViewRiskAssessment"))
            .containsExactlyInAnyOrderElementsOf(profiles);
        assertThat(readers.get("enfShowConditions_RecordWarrantReturn"))
            .containsExactlyInAnyOrder("bailiff", "bailiff-admin", "bailiff-manager");
        assertThat(readers).doesNotContainKey("enfShowConditions_CanRecordWarrantReturn");
    }

    @ParameterizedTest
    @ValueSource(strings = {"claimant", "claimant-solicitor", "[CLAIMANTSOLICITOR]"})
    void claimantSideProfilesHaveOnlyReadAccessToTheirAssessment(String profile) {
        assertThat(visible(tabs.get("riskAssessment"), Set.of(profile))).isTrue();
        List<JsonNode> permissions = rows(DEFINITION_DIR.resolve("AuthorisationCaseField"));
        for (String field : List.of("riskAssessmentClaimantMarkdown", "riskAssessmentClaimantMarkdownLabel")) {
            assertThat(permissions).filteredOn(row -> field.equals(row.path("CaseFieldID").asText())
                && profile.equals(row.path("UserRole").asText()))
                .singleElement().satisfies(row -> assertThat(row.path("CRUD").asText()).isEqualTo("R"));
        }
        for (String field : List.of("riskAssessmentInternalMarkdown", "riskAssessmentInternalMarkdownLabel")) {
            assertThat(readers.get(field)).doesNotContain(profile);
        }
        assertThat(readers.get("enfShowConditions_CanViewRiskAssessment")).contains(profile);
    }

    @ParameterizedTest
    @ValueSource(strings = {"citizen", "caseworker-pcs-solicitor", "[DEFENDANT]", "defendant-solicitor",
        "[DEFENDANTSOLICITOR]", "duty-advisor-request", "caseworker-caa"})
    void genericAndDefendantProfilesCannotSeeTheRiskAssessmentTab(String profile) {
        assertThat(visible(tabs.get("riskAssessment"), Set.of(profile))).isFalse();
    }

    @Test
    void declaredFieldAccessIsNotWidenedByRoleLessTabs() {
        assertThat(readers.get("dashboardData")).containsExactlyInAnyOrderElementsOf(DEFENDANT_PROFILES);
        assertThat(readers.get("caseFileView")).containsExactlyInAnyOrderElementsOf(DOCUMENT_PROFILES);
    }

    @Test
    void requiredClaimUploadsAreMandatoryOnResumePossessionClaim() {
        Map<String, String> showConditionByUpload = Map.of(
            "tenancy_TenancyLicenceDocuments", "tenancy_HasCopyOfTenancyLicence=\"YES\"",
            "rentArrears_StatementDocuments", "",
            "notice_Documents",
            "notice_AbleToUploadDocument=\"Yes\" OR notice_PrivateLandlordAbleToUploadDocument=\"YES\"",
            "walesDocs_EnergyPerformance", "walesDocs_HasEnergyPerformanceCertificate=\"YES\"",
            "walesDocs_GasSafetyReport", "walesDocs_HasGasSafetyReport=\"YES\"",
            "walesDocs_ElectricalInstallation", "walesDocs_HasElectricalInstallationConditionReport=\"YES\""
        );
        Map<String, JsonNode> rowByField = new HashMap<>();
        rows(DEFINITION_DIR.resolve("CaseEventToFields/resumePossessionClaim.json"))
            .forEach(row -> rowByField.put(row.get("CaseFieldID").asText(), row));

        showConditionByUpload.forEach((fieldId, showCondition) -> {
            assertThat(rowByField).as(fieldId).containsKey(fieldId);
            JsonNode row = rowByField.get(fieldId);
            assertThat(row.path("DisplayContext").asText()).as(fieldId).isEqualTo("MANDATORY");
            assertThat(row.path("FieldShowCondition").asText("")).as(fieldId).isEqualTo(showCondition);
        });
    }

    /** data-store rule: tab role blank or held, and at least one field the user can read. */
    private static boolean visible(List<JsonNode> tabRows, Set<String> held) {
        String role = tabRows.stream()
            .map(row -> row.path("UserRole").asText(""))
            .filter(r -> !r.isEmpty())
            .findFirst()
            .orElse("");
        if (!role.isEmpty() && !held.contains(role)) {
            return false;
        }
        return tabRows.stream()
            .map(row -> readers.getOrDefault(row.get("CaseFieldID").asText(), Set.of()))
            .anyMatch(fieldReaders -> fieldReaders.stream().anyMatch(held::contains));
    }

    private static List<JsonNode> rows(Path fileOrDir) {
        try {
            if (Files.isDirectory(fileOrDir)) {
                try (Stream<Path> files = Files.list(fileOrDir)) {
                    return files.sorted().flatMap(file -> rows(file).stream()).toList();
                }
            }
            List<JsonNode> out = new ArrayList<>();
            MAPPER.readTree(fileOrDir.toFile()).forEach(out::add);
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Set<String> union(Set<String> a, Set<String> b) {
        Set<String> out = new HashSet<>(a);
        out.addAll(b);
        return Set.copyOf(out);
    }
}
