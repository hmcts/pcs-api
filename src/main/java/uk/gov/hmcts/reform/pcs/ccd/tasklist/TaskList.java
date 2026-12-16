package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The ordered sections of a multi-page event, and the rules for working out what each section's status is
 * from the pages the user has saved.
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
     * Statuses of the sections that apply to the claim, in declared order. A section is Done once one of its
     * terminal pages has been saved, In progress once any of its pages has, and Available otherwise. A section
     * that requires other sections is Not available yet until each of them, where it applies, is Done. A section
     * that has had a page saved is In progress even after its terminal pages are no longer saved.
     *
     * @param everSavedPageIds pages that have ever been saved, whether or not they still are
     */
    public List<SectionStatus<T>> statuses(T data, Set<String> savedPageIds, Set<String> everSavedPageIds) {
        List<TaskListSection<T>> applicable = sections.stream()
            .filter(section -> section.appliesTo(data))
            .toList();

        return applicable.stream()
            .map(section -> new SectionStatus<>(
                section,
                statusOf(section, applicable, data, savedPageIds, everSavedPageIds),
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
                                Set<String> everSavedPageIds) {
        if (!prerequisitesAreDone(section, applicable, data, savedPageIds)) {
            return TaskStatus.NOT_AVAILABLE_YET;
        }
        return ownStatus(section, data, savedPageIds, everSavedPageIds);
    }

    private boolean prerequisitesAreDone(TaskListSection<T> section,
                                  List<TaskListSection<T>> applicable,
                                  T data,
                                  Set<String> savedPageIds) {
        return applicable.stream()
            .filter(other -> other != section)
            .filter(other -> section.requiresOtherSectionsDone()
                || section.getRequiredSectionIds().contains(other.getId()))
            .allMatch(other -> other.isCompleted(data, savedPageIds));
    }

    private TaskStatus ownStatus(TaskListSection<T> section, T data, Set<String> savedPageIds,
                                 Set<String> everSavedPageIds) {
        if (section.isCompleted(data, savedPageIds)) {
            return TaskStatus.DONE;
        }
        boolean started = section.hasSavedPage(savedPageIds) || section.hasSavedPage(everSavedPageIds);
        return started ? TaskStatus.IN_PROGRESS : TaskStatus.AVAILABLE;
    }
}
