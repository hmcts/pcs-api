package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.web.util.HtmlUtils;

/**
 * The links and escaping the task list and the summary share. A link must carry the jurisdiction and case type, or
 * Manage Case sends the user to the event's first page. The definition store names a wizard page after its event as
 * well as its page ID.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class TaskListHtml {

    static String triggerPath(String jurisdictionId, String caseTypeId, String eventId) {
        return "/cases/case-details/" + jurisdictionId + "/" + caseTypeId + "/${[CASE_REFERENCE]}/trigger/" + eventId;
    }

    static String escape(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }
}
