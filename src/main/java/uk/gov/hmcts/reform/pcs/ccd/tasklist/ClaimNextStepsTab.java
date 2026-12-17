package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.HasRole;
import uk.gov.hmcts.ccd.sdk.api.Tab.TabBuilder;
import uk.gov.hmcts.reform.pcs.ccd.CaseType;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;

/**
 * The Next steps tab's own wording around the make a claim task list. The SDK draws the list where the tab marks
 * it. The labels read the status of the first section: it is Available until a question is answered, as every
 * other section waits for it, and In progress or Done after.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClaimNextStepsTab {

    /** Shown for a claim that is not worked through as a task list, which keeps its own Next steps text. */
    public static final String WHEN_NOT_SHOWN = "resumePossessionClaimTaskListShown!=\"Yes\"";

    private static final String NOT_STARTED = "aboutYouStatus=\"AVAILABLE\"";
    private static final String STARTED = "aboutYouStatus=\"IN_PROGRESS\" OR aboutYouStatus=\"DONE\"";
    private static final String SHOWN = "resumePossessionClaimTaskListShown=\"Yes\"";

    public static <T, R extends HasRole> void addTo(TabBuilder<T, R> tab) {
        tab.label("taskList_intro_start", NOT_STARTED, intro("Provide more details about your claim",
            "Your answers will be saved from this point so you can return to your draft later."));
        tab.label("taskList_intro_resume", STARTED, intro("Resume claim",
            "You've already answered some questions about this claim."));
        tab.taskList(EventId.resumePossessionClaim.name());
        tab.label("taskList_startAgain", STARTED, link(
            "/cases/case-details/" + CaseType.getJurisdictionId() + "/" + CaseType.getCaseType()
                + "/${[CASE_REFERENCE]}/trigger/" + EventId.startPossessionClaimAgain.name(), "Start again"));
        tab.label("taskList_cancel", SHOWN, link("/cases", "Cancel"));
    }

    private static String intro(String heading, String text) {
        return "<h2 class=\"govuk-heading-m\">" + heading + "</h2><p class=\"govuk-body\">" + text + "</p>";
    }

    private static String link(String href, String text) {
        return "<p class=\"govuk-body govuk-!-font-size-19\"><span><a class=\"govuk-link--no-visited-state\" href=\""
            + href + "\">" + text + "</a></span></p>";
    }
}
