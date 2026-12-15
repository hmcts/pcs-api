package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders section statuses as a GOV.UK task list. A link must carry the jurisdiction and case type, or Manage Case
 * sends the user to the event's first page. The definition store names a wizard page after its event as well as its
 * page ID.
 *
 * <p>Lines carry no indentation and the output has no blank lines,
 * so Manage Case's markdown handling leaves the HTML alone.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class TaskListRenderer {

    // Manage Case collapses table borders, which drops the item padding, and styles its markdown list and text.
    private static final String ROW_PADDING = "govuk-!-padding-top-2 govuk-!-padding-bottom-2";

    static <T> String render(String jurisdictionId, String caseTypeId, String eventId,
                             List<SectionStatus<T>> statuses) {
        String pagePath = triggerPath(jurisdictionId, caseTypeId, eventId) + "/" + eventId;
        Map<String, List<SectionStatus<T>>> byGroup = new LinkedHashMap<>();
        statuses.forEach(status -> byGroup
            .computeIfAbsent(status.section().getGroup(), group -> new ArrayList<>())
            .add(status));

        StringBuilder html = new StringBuilder();
        byGroup.forEach((group, groupStatuses) -> {
            html.append("<h2 class=\"govuk-heading-m\">").append(escape(group)).append("</h2>\n");
            html.append("<ul class=\"govuk-task-list govuk-!-padding-left-0\">\n");
            groupStatuses.forEach(status -> appendItem(html, pagePath, status));
            html.append("</ul>\n");
        });
        return html.toString();
    }

    static String triggerPath(String jurisdictionId, String caseTypeId, String eventId) {
        return "/cases/case-details/" + jurisdictionId + "/" + caseTypeId + "/${[CASE_REFERENCE]}/trigger/" + eventId;
    }

    private static <T> void appendItem(StringBuilder html, String pagePath, SectionStatus<T> status) {
        TaskListSection<T> section = status.section();
        String statusElementId = "task-list-" + section.getId() + "-status";
        String title = escape(section.getTitle());
        TaskStatus taskStatus = status.status();

        if (taskStatus.isLinked()) {
            html.append("<li class=\"govuk-task-list__item govuk-task-list__item--with-link\">\n");
            html.append("<div class=\"govuk-task-list__name-and-hint " + ROW_PADDING + "\">\n");
            html.append("<a class=\"govuk-link govuk-task-list__link govuk-!-font-size-19\" href=\"")
                .append(pagePath).append(status.entryPage())
                .append("\" aria-describedby=\"").append(statusElementId).append("\">")
                .append(title).append("</a>\n");
        } else {
            html.append("<li class=\"govuk-task-list__item\">\n");
            html.append("<div class=\"govuk-task-list__name-and-hint " + ROW_PADDING + "\">\n");
            html.append("<div class=\"govuk-!-font-size-19\">").append(title).append("</div>\n");
        }
        html.append("</div>\n");
        html.append("<div class=\"govuk-task-list__status " + ROW_PADDING + "\" id=\"")
            .append(statusElementId).append("\">")
            .append("<strong class=\"govuk-tag govuk-tag--").append(taskStatus.getTagColour()).append("\">")
            .append(taskStatus.getLabel()).append("</strong></div>\n");
        html.append("</li>\n");
    }

    static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
