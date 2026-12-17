package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The ordered sections of a multi-page event, and the rules for working out what each section's status is
 * from the current answers.
 *
 * @param <T> the case data the sections' rules are evaluated against
 */
public class TaskList<T> {

    private final String jurisdictionId;
    private final String caseTypeId;
    private final String eventId;
    private final List<TaskListSection<T>> sections = new ArrayList<>();
    private Supplier<EventPages> eventPages = () -> new EventPages(Map.of(), Map.of());

    /**
     * A task list whose links open the event's pages on the case, which Manage Case routes by jurisdiction and case
     * type.
     */
    public TaskList(String jurisdictionId, String caseTypeId, String eventId) {
        this.jurisdictionId = jurisdictionId;
        this.caseTypeId = caseTypeId;
        this.eventId = eventId;
    }

    /**
     * Where the event's page fields and show conditions come from, once all its pages are configured.
     */
    public void setEventPages(Supplier<EventPages> eventPages) {
        this.eventPages = eventPages;
    }

    public EventPages getEventPages() {
        return eventPages.get();
    }

    public void addSection(TaskListSection<T> section) {
        sections.add(section);
    }

    public List<TaskListSection<T>> getSections() {
        return List.copyOf(sections);
    }

    /**
     * How many of a section's question pages are shown, and how many of those are answered.
     */
    public record QuestionProgress(int shown, int answered) {

        public static final QuestionProgress NONE = new QuestionProgress(0, 0);

        boolean allAnswered() {
            return answered == shown;
        }

        boolean hasAllQuestionsAnswered() {
            return shown > 0 && answered == shown;
        }
    }

    /**
     * Statuses of the sections that apply to {@code data}, in declared order, worked out from the current answers.
     * A section that requires named sections is Not available yet until each of them, where it applies, has all its
     * questions answered, whether or not the user has confirmed it. The final section, which requires every other
     * section, waits for each to be Done. Otherwise a section is Available while none of its questions is answered,
     * In progress once some are, or all are but the user has not confirmed it, and Done when all are answered and it
     * is confirmed.
     *
     * @param progress the answered questions of a section
     */
    public List<SectionStatus<T>> statuses(T data, Set<String> savedPageIds,
                                           Function<TaskListSection<T>, QuestionProgress> progress) {
        List<TaskListSection<T>> applicable = sections.stream()
            .filter(section -> section.appliesTo(data))
            .toList();
        Map<String, TaskStatus> resolved = new HashMap<>();

        return applicable.stream()
            .map(section -> new SectionStatus<>(
                section,
                statusOf(section, applicable, data, savedPageIds, progress, resolved),
                section.entryPageFor(data)))
            .toList();
    }

    /**
     * The link that starts another event of the case from its first page.
     */
    public String triggerPath(String targetEventId) {
        return TaskListHtml.triggerPath(jurisdictionId, caseTypeId, targetEventId);
    }

    /**
     * The link into the event at a page whose ID is given by {@code pageExpression}, which may be a
     * ${field} placeholder.
     */
    public String pagePath(String pageExpression) {
        return TaskListHtml.triggerPath(jurisdictionId, caseTypeId, eventId) + "/" + eventId + pageExpression;
    }

    private TaskStatus statusOf(TaskListSection<T> section,
                                List<TaskListSection<T>> applicable,
                                T data,
                                Set<String> savedPageIds,
                                Function<TaskListSection<T>, QuestionProgress> progress,
                                Map<String, TaskStatus> resolved) {
        TaskStatus known = resolved.get(section.getId());
        if (known != null) {
            return known;
        }
        boolean prerequisitesDone = applicable.stream()
            .filter(other -> other != section)
            .filter(other -> section.requiresOtherSectionsDone()
                || section.getRequiredSectionIds().contains(other.getId()))
            .allMatch(other -> section.requiresOtherSectionsDone()
                ? statusOf(other, applicable, data, savedPageIds, progress, resolved) == TaskStatus.DONE
                : progress.apply(other).hasAllQuestionsAnswered());
        TaskStatus status = prerequisitesDone
            ? ownStatus(section, data, savedPageIds, progress.apply(section))
            : TaskStatus.NOT_AVAILABLE_YET;
        resolved.put(section.getId(), status);
        return status;
    }

    private TaskStatus ownStatus(TaskListSection<T> section, T data, Set<String> savedPageIds,
                                 QuestionProgress progress) {
        if (progress.allAnswered() && section.isConfirmed(data, savedPageIds)) {
            return TaskStatus.DONE;
        }
        return progress.answered() > 0 ? TaskStatus.IN_PROGRESS : TaskStatus.AVAILABLE;
    }
}
