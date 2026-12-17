package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.Tab;
import uk.gov.hmcts.ccd.sdk.api.Tab.TabBuilder;
import uk.gov.hmcts.ccd.sdk.api.TabField;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.AccessProfile;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimTaskListFields;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;

import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class TaskListTabTest {

    private static final TaskListTab.Wording WORDING = new TaskListTab.Wording(
        "Start heading", "Start text.", "Resume heading", "Resume text.", "Start again", "Cancel");

    private TaskList<PCSCase> taskList;
    private Tab<PCSCase, AccessProfile> tab;

    @BeforeEach
    void setUp() {
        taskList = new TaskList<>("PCS", "PCS-1", "makeClaim");
        addSection("about-you", "About you", "1. Your claim", "aboutPage");
        addSection("tenancy-and-grounds", "Tenancy", "1. Your claim", "tenancyPage");
        addSection("check-and-submit", "Check and submit", "2. Review", "submitPage");

        TabBuilder<PCSCase, AccessProfile> builder = TabBuilder.builder(PCSCase.class, null);
        TaskListTab.addTo(builder, taskList, WORDING, "startAgainEvent");
        tab = builder.build();
    }

    @Test
    void shouldAddTheFieldsTheShowConditionsReadAsNeverShown() {
        assertThat(tab.getFields().stream().filter(field -> field.getLabel() == null))
            .extracting(TabField::getId, TabField::getShowCondition)
            .containsExactlyInAnyOrder(
                tuple("claimTaskListShown", ShowConditions.NEVER_SHOW),
                tuple("claimTaskListResuming", ShowConditions.NEVER_SHOW),
                tuple("aboutYouStatus", ShowConditions.NEVER_SHOW),
                tuple("aboutYouEntryPage", ShowConditions.NEVER_SHOW),
                tuple("tenancyAndGroundsStatus", ShowConditions.NEVER_SHOW),
                tuple("tenancyAndGroundsEntryPage", ShowConditions.NEVER_SHOW),
                tuple("checkAndSubmitStatus", ShowConditions.NEVER_SHOW),
                tuple("checkAndSubmitEntryPage", ShowConditions.NEVER_SHOW));
    }

    @Test
    void shouldAddOneLabelForEachStatusOfEachSectionShownByTheSectionsStatusField() {
        assertThat(labels()).containsKeys(
            "taskList_aboutYou_available", "taskList_aboutYou_inProgress", "taskList_aboutYou_done",
            "taskList_aboutYou_notAvailableYet", "taskList_tenancyAndGrounds_available",
            "taskList_checkAndSubmit_notAvailableYet");
        assertThat(condition("taskList_aboutYou_available")).isEqualTo("aboutYouStatus=\"AVAILABLE\"");
        assertThat(condition("taskList_aboutYou_inProgress")).isEqualTo("aboutYouStatus=\"IN_PROGRESS\"");
        assertThat(condition("taskList_tenancyAndGrounds_done")).isEqualTo("tenancyAndGroundsStatus=\"DONE\"");
        assertThat(condition("taskList_checkAndSubmit_notAvailableYet"))
            .isEqualTo("checkAndSubmitStatus=\"NOT_AVAILABLE_YET\"");
    }

    @Test
    void shouldColourTagsByStatusAndLinkOnlyTheSectionsThatAreAvailable() {
        assertThat(label("taskList_aboutYou_available"))
            .contains("govuk-tag--blue\">Available</strong>")
            .contains("<a class=\"govuk-link govuk-!-font-size-19\" href=\""
                          + "/cases/case-details/PCS/PCS-1/${[CASE_REFERENCE]}/trigger/makeClaim/makeClaim"
                          + "${aboutYouEntryPage}\">About you</a>");
        assertThat(label("taskList_aboutYou_inProgress")).contains("govuk-tag--yellow\">In progress</strong>")
            .contains("</a>");
        assertThat(label("taskList_aboutYou_done")).contains("govuk-tag--green\">Done</strong>").contains("</a>");
        assertThat(label("taskList_aboutYou_notAvailableYet"))
            .contains("govuk-tag--grey\">Not available yet</strong>")
            .contains("<div class=\"govuk-!-font-size-19\">About you</div>")
            .doesNotContain("<a ")
            .doesNotContain("EntryPage");
    }

    @Test
    void shouldNotUseTheStretchedLinkClassWhichNeedsAPositionedRow() {
        assertThat(labels().values()).isNotEmpty().noneMatch(text -> text.contains("govuk-task-list__link"));
    }

    @Test
    void shouldAddAHeadingForEachGroupAndTheIntroAndLinks() {
        assertThat(label("taskList_group_1")).isEqualTo("<h2 class=\"govuk-heading-m\">1. Your claim</h2>");
        assertThat(label("taskList_group_2")).isEqualTo("<h2 class=\"govuk-heading-m\">2. Review</h2>");
        assertThat(labels()).doesNotContainKey("taskList_group_3");
        assertThat(label("taskList_intro_start"))
            .isEqualTo("<h2 class=\"govuk-heading-m\">Start heading</h2><p class=\"govuk-body\">Start text.</p>");
        assertThat(condition("taskList_intro_start"))
            .isEqualTo("claimTaskListShown=\"Yes\" AND claimTaskListResuming=\"No\"");
        assertThat(label("taskList_intro_resume")).contains("Resume heading").contains("Resume text.");
        assertThat(condition("taskList_intro_resume"))
            .isEqualTo("claimTaskListShown=\"Yes\" AND claimTaskListResuming=\"Yes\"");
        assertThat(label("taskList_startAgain"))
            .contains("href=\"/cases/case-details/PCS/PCS-1/${[CASE_REFERENCE]}/trigger/startAgainEvent\">"
                          + "Start again</a>");
        assertThat(condition("taskList_startAgain")).isEqualTo("claimTaskListResuming=\"Yes\"");
        assertThat(label("taskList_cancel")).contains("href=\"/cases\">Cancel</a>");
        assertThat(condition("taskList_cancel")).isEqualTo("claimTaskListShown=\"Yes\"");
        assertThat(TaskListTab.whenNotShown()).isEqualTo("claimTaskListShown!=\"Yes\"");
    }

    @Test
    void shouldOnlyReferToFieldsOnTheTabAndNeverToTheFieldItselfInAShowCondition() {
        Set<String> tabFields = Set.copyOf(tab.getFields().stream().map(TabField::getId).toList());
        Pattern reference = Pattern.compile("([A-Za-z]+)=");
        for (TabField field : tab.getFields()) {
            if (field.getLabel() == null) {
                continue;
            }
            Matcher matcher = reference.matcher(field.getShowCondition());
            while (matcher.find()) {
                assertThat(tabFields).contains(matcher.group(1));
                assertThat(matcher.group(1)).isNotEqualTo(field.getId());
            }
        }
    }

    @Test
    void shouldWriteFixedTemplatesWithNoRuntimeValues() {
        Pattern placeholder = Pattern.compile("\\$\\{([^}]*)}");
        Set<String> allowed = Set.of("${[CASE_REFERENCE]}", "${aboutYouEntryPage}", "${tenancyAndGroundsEntryPage}",
                                     "${checkAndSubmitEntryPage}");
        labels().values().forEach(text -> {
            assertThat(text.lines()).hasSize(1);
            assertThat(text).doesNotContainPattern("[0-9]{16}").doesNotContain("  ");
            Matcher matcher = placeholder.matcher(text);
            while (matcher.find()) {
                assertThat(matcher.group()).isIn(allowed);
            }
        });
    }

    @Test
    void shouldGiveEachSectionsStatusAndEntryPageForTheSectionsThatApply() {
        // When
        Map<String, String> values = TaskListTab.values(taskList.statuses(
            PCSCase.builder().build(), Set.of("aboutPage"),
            section -> section.getId().equals("about-you") ? new TaskList.QuestionProgress(1, 1)
                                                          : TaskList.QuestionProgress.NONE));

        // Then
        assertThat(values).containsEntry("aboutYouStatus", "DONE")
            .containsEntry("aboutYouEntryPage", "aboutPage")
            .containsEntry("tenancyAndGroundsStatus", "AVAILABLE")
            .containsEntry("tenancyAndGroundsEntryPage", "tenancyPage")
            .containsEntry("checkAndSubmitStatus", "AVAILABLE");
    }

    @Test
    void shouldSetTheValuesOnTheFieldsOfTheHolder() {
        // Given
        ClaimTaskListFields fields = new ClaimTaskListFields();

        // When
        TaskListTab.apply(Map.of("aboutYouStatus", "DONE", "aboutYouEntryPage", "aboutPage"), fields);

        // Then
        assertThat(fields.getAboutYouStatus()).isEqualTo("DONE");
        assertThat(fields.getAboutYouEntryPage()).isEqualTo("aboutPage");
    }

    private Map<String, String> labels() {
        return tab.getFields().stream().filter(field -> field.getLabel() != null)
            .collect(Collectors.toMap(TabField::getId, TabField::getLabel));
    }

    private String label(String id) {
        return labels().get(id);
    }

    private String condition(String id) {
        return tab.getFields().stream().filter(field -> field.getId().equals(id)).findFirst().orElseThrow()
            .getShowCondition();
    }

    private void addSection(String id, String title, String group, String page) {
        TaskListSection<PCSCase> section = TaskListSection.<PCSCase>builder(id, title, group)
            .terminalPages(page).build();
        section.addPage(page);
        taskList.addSection(section);
    }
}
