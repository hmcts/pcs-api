package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders section statuses as a GOV.UK task list. Lines carry no indentation and the output has no blank lines,
 * so Manage Case's markdown handling leaves the HTML alone.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class TaskListRenderer {

    static <T> String render(String eventId, List<SectionStatus<T>> statuses) {
        Map<String, List<SectionStatus<T>>> byGroup = new LinkedHashMap<>();
        statuses.forEach(status -> byGroup
            .computeIfAbsent(status.section().getGroup(), group -> new ArrayList<>())
            .add(status));

        StringBuilder html = new StringBuilder();
        byGroup.forEach((group, groupStatuses) -> {
            html.append("<h2 class=\"govuk-heading-m\">").append(escape(group)).append("</h2>\n");
            html.append("<ul class=\"govuk-task-list\">\n");
            groupStatuses.forEach(status -> appendItem(html, eventId, status));
            html.append("</ul>\n");
        });
        return html.toString();
    }

    private static <T> void appendItem(StringBuilder html, String eventId, SectionStatus<T> status) {
        TaskListSection<T> section = status.section();
        String statusElementId = "task-list-" + section.getId() + "-status";
        String title = escape(section.getTitle());
        TaskStatus taskStatus = status.status();

        if (taskStatus.isLinked()) {
            html.append("<li class=\"govuk-task-list__item govuk-task-list__item--with-link\">\n");
            html.append("<div class=\"govuk-task-list__name-and-hint\">\n");
            html.append("<a class=\"govuk-link govuk-task-list__link\" href=\"")
                .append(link(eventId, status.entryPage()))
                .append("\" aria-describedby=\"").append(statusElementId).append("\">")
                .append(title).append("</a>\n");
        } else {
            html.append("<li class=\"govuk-task-list__item\">\n");
            html.append("<div class=\"govuk-task-list__name-and-hint\">\n");
            html.append("<div>").append(title).append("</div>\n");
        }
        html.append("</div>\n");
        html.append("<div class=\"govuk-task-list__status\" id=\"").append(statusElementId).append("\">")
            .append("<strong class=\"govuk-tag govuk-tag--").append(taskStatus.getTagColour()).append("\">")
            .append(taskStatus.getLabel()).append("</strong></div>\n");
        html.append("</li>\n");
    }

    // The definition store names a wizard page after its event as well as its page ID.
    private static String link(String eventId, String pageId) {
        return "/cases/case-details/${[CASE_REFERENCE]}/trigger/" + eventId + "/" + eventId + pageId;
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
