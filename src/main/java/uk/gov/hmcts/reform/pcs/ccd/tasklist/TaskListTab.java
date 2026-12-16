package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.beans.BeanWrapperImpl;
import uk.gov.hmcts.ccd.sdk.api.HasRole;
import uk.gov.hmcts.ccd.sdk.api.Tab.TabBuilder;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Draws a task list on a case tab from fixed labels, so that Manage Case can translate them: it only matches
 * definition text, and translates a label before it substitutes the values. Each section has a label for each
 * status, shown by a show condition on the section's status field, and its link takes the page to enter from the
 * section's entry page field. The case view fills the fields in when the case loads.
 *
 * <p>The fields are named after the section ID, as {@link #statusField} and {@link #entryField} give, and must
 * exist on the case data. Their values are the {@link TaskStatus} names and page IDs.
 *
 * <p>Labels are one line each, as Manage Case's markdown handling would otherwise break up the HTML.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TaskListTab {

    public static final String SHOWN_FIELD = "claimTaskListShown";
    public static final String RESUMING_FIELD = "claimTaskListResuming";

    private static final String YES = "\"Yes\"";

    /**
     * The task list's own wording, which the dictionary then holds. It is written into the HTML as it is, so it
     * is code's to keep free of markup characters.
     *
     * @param startHeading heading when no answer has been saved
     * @param startText text under it
     * @param resumeHeading heading when answers have been saved
     * @param resumeText text under it
     * @param startAgainText the link that discards the saved answers
     * @param cancelText the link that leaves the task list
     */
    public record Wording(String startHeading, String startText, String resumeHeading, String resumeText,
                          String startAgainText, String cancelText) {
    }

    /**
     * Adds the task list's labels, and the fields their show conditions read, to {@code tab}.
     *
     * @param startAgainEventId the event the start again link triggers
     */
    public static <T, R extends HasRole> void addTo(TabBuilder<T, R> tab, TaskList<T> taskList, Wording wording,
                                                    String startAgainEventId) {
        tab.field(SHOWN_FIELD, ShowConditions.NEVER_SHOW);
        tab.field(RESUMING_FIELD, ShowConditions.NEVER_SHOW);
        for (TaskListSection<T> section : taskList.getSections()) {
            tab.field(statusField(section), ShowConditions.NEVER_SHOW);
            tab.field(entryField(section), ShowConditions.NEVER_SHOW);
        }

        tab.label("taskList_intro_start", SHOWN_FIELD + "=" + YES + " AND " + RESUMING_FIELD + "=\"No\"",
                  intro(wording.startHeading(), wording.startText()));
        tab.label("taskList_intro_resume", SHOWN_FIELD + "=" + YES + " AND " + RESUMING_FIELD + "=" + YES,
                  intro(wording.resumeHeading(), wording.resumeText()));

        String lastGroup = null;
        int groupNumber = 0;
        for (TaskListSection<T> section : taskList.getSections()) {
            if (!section.getGroup().equals(lastGroup)) {
                lastGroup = section.getGroup();
                tab.label("taskList_group_" + ++groupNumber, SHOWN_FIELD + "=" + YES,
                          "<h2 class=\"govuk-heading-m\">" + TaskListHtml.escape(lastGroup) + "</h2>");
            }
            for (TaskStatus status : TaskStatus.values()) {
                tab.label("taskList_" + camelCase(section.getId()) + "_" + camelCase(status.name().toLowerCase()
                              .replace('_', '-')),
                          statusField(section) + "=\"" + status.name() + "\"",
                          row(taskList, section, status));
            }
        }

        tab.label("taskList_startAgain", RESUMING_FIELD + "=" + YES,
                  "<p class=\"govuk-body govuk-!-font-size-19\"><span><a class=\"govuk-link--no-visited-state\" href=\""
                      + taskList.triggerPath(startAgainEventId) + "\">"
                      + wording.startAgainText() + "</a></span></p>");
        tab.label("taskList_cancel", SHOWN_FIELD + "=" + YES,
                  "<p class=\"govuk-body govuk-!-font-size-19\"><span><a class=\"govuk-link--no-visited-state\" "
                      + "href=\"/cases\">" + wording.cancelText() + "</a></span></p>");
    }

    /**
     * The show condition for what the tab shows when it has no task list.
     */
    public static String whenNotShown() {
        return SHOWN_FIELD + "!=" + YES;
    }

    /**
     * The values of the task list's fields for the sections that apply to {@code data}.
     */
    public static <T> Map<String, String> values(TaskList<T> taskList, T data, Set<String> savedPageIds,
                                                 Set<String> everSavedPageIds) {
        Map<String, String> values = new LinkedHashMap<>();
        for (SectionStatus<T> status : taskList.statuses(data, savedPageIds, everSavedPageIds)) {
            values.put(statusField(status.section()), status.status().name());
            values.put(entryField(status.section()), status.entryPage());
        }
        return values;
    }

    /**
     * Sets each field of {@code values} on {@code holder}, a bean that has them.
     */
    public static void apply(Map<String, String> values, Object holder) {
        BeanWrapperImpl wrapper = new BeanWrapperImpl(holder);
        values.forEach(wrapper::setPropertyValue);
    }

    public static String statusField(TaskListSection<?> section) {
        return camelCase(section.getId()) + "Status";
    }

    public static String entryField(TaskListSection<?> section) {
        return camelCase(section.getId()) + "EntryPage";
    }

    private static String intro(String heading, String text) {
        return "<h2 class=\"govuk-heading-m\">" + heading + "</h2><p class=\"govuk-body\">" + text + "</p>";
    }

    private static <T> String row(TaskList<T> taskList, TaskListSection<T> section, TaskStatus status) {
        String title = TaskListHtml.escape(section.getTitle());
        String name = status.isLinked()
            ? "<a class=\"govuk-link govuk-task-list__link govuk-!-font-size-19\" href=\""
                + taskList.pagePath("${" + entryField(section) + "}") + "\">" + title + "</a>"
            : "<div class=\"govuk-!-font-size-19\">" + title + "</div>";
        return "<dl class=\"govuk-summary-list govuk-summary-list--no-border govuk-!-margin-0\">"
            + "<div class=\"govuk-summary-list__row\">"
            + "<dt class=\"govuk-summary-list__key govuk-!-font-weight-regular govuk-!-width-three-quarters "
            + "govuk-!-padding-top-2 govuk-!-padding-bottom-2\">" + name + "</dt>"
            + "<dd class=\"govuk-summary-list__value govuk-!-text-align-right govuk-!-padding-top-2 "
            + "govuk-!-padding-bottom-2\"><strong class=\"govuk-tag govuk-tag--" + status.getTagColour() + "\">"
            + TaskListHtml.escape(status.getLabel()) + "</strong></dd></div></dl>";
    }

    private static String camelCase(String id) {
        List<String> words = new ArrayList<>(List.of(id.split("-")));
        StringBuilder camel = new StringBuilder(words.removeFirst());
        words.forEach(word -> camel.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1)));
        return camel.toString();
    }
}
