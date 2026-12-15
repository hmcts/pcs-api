package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class TaskListRendererTest {

    @Test
    void shouldRenderGroupsAsHeadingsWithTaskListItems() {
        // Given
        TaskList<Object> taskList = new TaskList<>("PCS", "PCS", "makeClaim");
        addSection(taskList, "about", "About you", "1. Your claim", "aboutPage");
        addSection(taskList, "defendants", "About the defendants", "1. Your claim", "defendantPage");
        addSection(taskList, "evidence", "Upload documents", "2. Provide evidence", "uploadPage");

        // When
        String html = taskList.render(new Object(), Set.of(), Set.of());

        // Then
        assertThat(html)
            .contains("<h2 class=\"govuk-heading-m\">1. Your claim</h2>")
            .contains("<h2 class=\"govuk-heading-m\">2. Provide evidence</h2>")
            .contains("<ul class=\"govuk-task-list govuk-!-padding-left-0\">");
        assertThat(html.indexOf("1. Your claim")).isLessThan(html.indexOf("2. Provide evidence"));
        assertThat(html.indexOf("About you")).isLessThan(html.indexOf("About the defendants"));
        assertThat(countOccurrences(html, "<h2 ")).isEqualTo(2);
    }

    @Test
    void shouldLinkAvailableSectionsToTheEntryPageOfTheEvent() {
        // Given
        TaskList<Object> taskList = new TaskList<>("PCS", "PCS", "makeClaim");
        addSection(taskList, "about", "About you", "Group", "aboutPage");

        // When
        String html = taskList.render(new Object(), Set.of(), Set.of());

        // Then
        assertThat(html)
            .contains("<a class=\"govuk-link govuk-task-list__link govuk-!-font-size-19\" "
                          + "href=\"/cases/case-details/PCS/PCS/${[CASE_REFERENCE]}/trigger/makeClaim/makeClaimaboutPage\" "
                          + "aria-describedby=\"task-list-about-status\">About you</a>")
            .contains("<div class=\"govuk-task-list__status govuk-!-padding-top-2 govuk-!-padding-bottom-2\" "
                          + "id=\"task-list-about-status\">"
                          + "<strong class=\"govuk-tag govuk-tag--blue\">Available</strong></div>");
    }

    @Test
    void shouldColourTagsByStatus() {
        // Given
        TaskList<Object> taskList = new TaskList<>("PCS", "PCS", "makeClaim");
        addSection(taskList, "available", "Available one", "Group", "p1");
        addSection(taskList, "progress", "Progress one", "Group", "p2", "p2b");
        addSection(taskList, "done", "Done one", "Group", "p3");

        // When
        String html = taskList.render(new Object(), Set.of("p2", "p3"), Set.of());

        // Then
        assertThat(html)
            .contains("govuk-tag--blue\">Available</strong>")
            .contains("govuk-tag--yellow\">In progress</strong>")
            .contains("govuk-tag--green\">Done</strong>");
    }

    @Test
    void shouldNotLinkSectionsThatAreNotAvailableYet() {
        // Given
        TaskList<Object> taskList = new TaskList<>("PCS", "PCS", "makeClaim");
        addSection(taskList, "about", "About you", "Group", "aboutPage");
        TaskListSection<Object> submit = TaskListSection.builder("submit", "Check and submit", "Review")
            .requiresOtherSectionsDone()
            .build();
        taskList.addSection(submit);
        submit.addPage("submitPage");

        // When
        String html = taskList.render(new Object(), Set.of(), Set.of());

        // Then
        assertThat(html)
            .contains("govuk-tag--grey\">Not available yet</strong>")
            .contains("<div class=\"govuk-!-font-size-19\">Check and submit</div>")
            .doesNotContain("trigger/makeClaim/submitPage");
    }

    @Test
    void shouldEscapeTitles() {
        // Given
        TaskList<Object> taskList = new TaskList<>("PCS", "PCS", "makeClaim");
        addSection(taskList, "about", "Rent & <arrears>", "Group", "aboutPage");

        // When
        String html = taskList.render(new Object(), Set.of(), Set.of());

        // Then
        assertThat(html).contains("Rent &amp; &lt;arrears&gt;").doesNotContain("<arrears>");
    }

    @Test
    void shouldProduceNoBlankLinesOrIndentationSoMarkdownLeavesTheHtmlAlone() {
        // Given
        TaskList<Object> taskList = new TaskList<>("PCS", "PCS", "makeClaim");
        addSection(taskList, "about", "About you", "Group", "aboutPage");

        // When
        String html = taskList.render(new Object(), Set.of(), Set.of());

        // Then
        assertThat(html.lines()).allSatisfy(line -> {
            assertThat(line).isNotBlank();
            assertThat(line).doesNotStartWith(" ");
        });
    }

    private static TaskListSection<Object> addSection(TaskList<Object> taskList, String id, String title,
                                                      String group, String... pages) {
        TaskListSection<Object> section = TaskListSection.builder(id, title, group)
            .terminalPages(pages[pages.length - 1])
            .build();
        taskList.addSection(section);
        for (String page : pages) {
            section.addPage(page);
        }
        return section;
    }

    private static int countOccurrences(String text, String token) {
        return text.split(Pattern.quote(token), -1).length - 1;
    }

    @Test
    void shouldRouteLinksByTheTaskListsJurisdictionAndSuffixedCaseType() {
        // Given
        TaskList<Object> taskList = new TaskList<>("JURISDICTION", "CASE-TYPE-123", "makeClaim");
        addSection(taskList, "about", "About you", "Group", "aboutPage");

        // When
        String html = taskList.render(new Object(), Set.of(), Set.of());

        // Then
        assertThat(html).contains("href=\"/cases/case-details/JURISDICTION/CASE-TYPE-123/${[CASE_REFERENCE]}"
                                      + "/trigger/makeClaim/makeClaimaboutPage\"");
    }

    @Test
    void shouldPadTheRowsAndSizeTheTextSoTheyLookRightInsideManageCase() {
        // Given
        TaskList<Object> taskList = new TaskList<>("PCS", "PCS", "makeClaim");
        addSection(taskList, "about", "About you", "Group", "aboutPage");

        // When
        String html = taskList.render(new Object(), Set.of(), Set.of());

        // Then
        assertThat(html)
            .contains("<div class=\"govuk-task-list__name-and-hint govuk-!-padding-top-2 govuk-!-padding-bottom-2\">")
            .contains("govuk-task-list__status govuk-!-padding-top-2 govuk-!-padding-bottom-2")
            .contains("govuk-task-list__link govuk-!-font-size-19");
    }
}
