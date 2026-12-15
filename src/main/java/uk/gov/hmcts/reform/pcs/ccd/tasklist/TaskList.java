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

    private final String eventId;
    private final List<TaskListSection<T>> sections = new ArrayList<>();
    private Supplier<EventPages> eventPages = () -> new EventPages(Map.of(), Map.of());

    public TaskList(String eventId) {
        this.eventId = eventId;
    }

    public String getEventId() {
        return eventId;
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
     * that requires other sections is Not available yet until each of them, where it applies, is Done.
     */
    public List<SectionStatus<T>> statuses(T data, Set<String> savedPageIds) {
        return statuses(data, savedPageIds, Set.of());
    }

    /**
     * As above, and a section that has answers in the draft is In progress even before a page of it is saved.
     *
     * @param sectionIdsWithAnswers IDs of sections whose pages have an answer in the draft
     */
    public List<SectionStatus<T>> statuses(T data, Set<String> savedPageIds, Set<String> sectionIdsWithAnswers) {
        List<TaskListSection<T>> applicable = sections.stream()
            .filter(section -> section.appliesTo(data))
            .toList();

        return applicable.stream()
            .map(section -> new SectionStatus<>(
                section,
                statusOf(section, applicable, data, savedPageIds, sectionIdsWithAnswers),
                section.entryPageFor(data)))
            .toList();
    }

    public String render(T data, Set<String> savedPageIds) {
        return render(data, savedPageIds, Set.of());
    }

    public String render(T data, Set<String> savedPageIds, Set<String> sectionIdsWithAnswers) {
        return TaskListRenderer.render(eventId, statuses(data, savedPageIds, sectionIdsWithAnswers));
    }

    private TaskStatus statusOf(TaskListSection<T> section,
                                List<TaskListSection<T>> applicable,
                                T data,
                                Set<String> savedPageIds,
                                Set<String> sectionIdsWithAnswers) {
        if (!prerequisitesAreDone(section, applicable, data, savedPageIds)) {
            return TaskStatus.NOT_AVAILABLE_YET;
        }
        return ownStatus(section, data, savedPageIds, sectionIdsWithAnswers);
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
                                 Set<String> sectionIdsWithAnswers) {
        if (section.isCompleted(data, savedPageIds)) {
            return TaskStatus.DONE;
        }
        boolean started = section.hasSavedPage(savedPageIds) || sectionIdsWithAnswers.contains(section.getId());
        return started ? TaskStatus.IN_PROGRESS : TaskStatus.AVAILABLE;
    }
}
