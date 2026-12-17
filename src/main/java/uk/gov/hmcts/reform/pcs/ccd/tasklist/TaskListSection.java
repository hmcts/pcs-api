package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * One row of a task list. Its pages are added as the event's pages are configured, so the section never
 * holds a page list that can drift from the event definition.
 *
 * @param <T> the case data the section's rules are evaluated against
 */
public final class TaskListSection<T> {

    private final String id;
    private final String title;
    private final String group;
    private final Function<T, String> entryPage;
    private final Predicate<T> appliesWhen;
    private final Function<T, Set<String>> terminalPages;
    private final Set<String> possibleTerminalPages;
    private final boolean requiresOtherSectionsDone;
    private final Set<String> requiredSectionIds;
    private final List<String> pageIds = new ArrayList<>();

    private TaskListSection(Builder<T> builder) {
        this.id = builder.id;
        this.title = builder.title;
        this.group = builder.group;
        this.entryPage = builder.entryPage;
        this.appliesWhen = builder.appliesWhen;
        this.terminalPages = builder.terminalPages;
        this.possibleTerminalPages = Set.copyOf(builder.possibleTerminalPages);
        this.requiresOtherSectionsDone = builder.requiresOtherSectionsDone;
        this.requiredSectionIds = Set.copyOf(builder.requiredSectionIds);
    }

    public static <T> Builder<T> builder(String id, String title, String group) {
        return new Builder<>(id, title, group);
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getGroup() {
        return group;
    }

    public boolean requiresOtherSectionsDone() {
        return requiresOtherSectionsDone;
    }

    public Set<String> getRequiredSectionIds() {
        return requiredSectionIds;
    }

    public List<String> getPageIds() {
        return Collections.unmodifiableList(pageIds);
    }

    public boolean containsPage(String pageId) {
        return pageIds.contains(pageId);
    }

    public void addPage(String pageId) {
        pageIds.add(pageId);
    }

    public boolean appliesTo(T data) {
        return appliesWhen.test(data);
    }

    /**
     * The page a user is sent to from the task list: the entry page rule when one was given, otherwise the
     * section's first page.
     */
    public String entryPageFor(T data) {
        if (entryPage != null) {
            return entryPage.apply(data);
        }
        if (pageIds.isEmpty()) {
            throw new IllegalStateException("Task list section '%s' has no pages".formatted(id));
        }
        return pageIds.getFirst();
    }

    public Set<String> terminalPagesFor(T data) {
        return terminalPages.apply(data);
    }

    /**
     * Every page that is a terminal page for some data, together with the ones for {@code data}.
     */
    public Set<String> allTerminalPagesFor(T data) {
        Set<String> pages = new HashSet<>(possibleTerminalPages);
        pages.addAll(terminalPagesFor(data));
        return pages;
    }

    public Set<String> getPossibleTerminalPages() {
        return possibleTerminalPages;
    }

    /**
     * Whether the user has confirmed the section: one of its terminal pages for {@code data} is saved.
     */
    public boolean isConfirmed(T data, Set<String> savedPageIds) {
        return terminalPagesFor(data).stream().anyMatch(savedPageIds::contains);
    }

    public static final class Builder<T> {

        private final String id;
        private final String title;
        private final String group;
        private Function<T, String> entryPage;
        private Predicate<T> appliesWhen = data -> true;
        private Function<T, Set<String>> terminalPages = data -> Set.of();
        private final Set<String> possibleTerminalPages = new HashSet<>();
        private boolean requiresOtherSectionsDone;
        private final Set<String> requiredSectionIds = new HashSet<>();

        private Builder(String id, String title, String group) {
            this.id = id;
            this.title = title;
            this.group = group;
        }

        public Builder<T> entryPage(Function<T, String> entryPage) {
            this.entryPage = entryPage;
            return this;
        }

        public Builder<T> appliesWhen(Predicate<T> appliesWhen) {
            this.appliesWhen = appliesWhen;
            return this;
        }

        public Builder<T> terminalPages(String... pageIds) {
            Set<String> pages = Set.of(pageIds);
            this.terminalPages = data -> pages;
            possibleTerminalPages.addAll(pages);
            return this;
        }

        public Builder<T> terminalPages(Function<T, Set<String>> terminalPages) {
            this.terminalPages = terminalPages;
            return this;
        }

        /**
         * Every page the terminal pages function can ever return, so that a change of answer withdraws the
         * confirmation whichever of them was saved.
         */
        public Builder<T> possibleTerminalPages(String... pageIds) {
            possibleTerminalPages.addAll(Set.of(pageIds));
            return this;
        }

        /**
         * The section is Not available yet until each named section, where it applies, has every question it shows
         * answered, or shows none. The named sections need not be confirmed.
         */
        public Builder<T> requires(String... sectionIds) {
            requiredSectionIds.addAll(Set.of(sectionIds));
            return this;
        }

        public Builder<T> requiresOtherSectionsDone() {
            this.requiresOtherSectionsDone = true;
            return this;
        }

        public TaskListSection<T> build() {
            return new TaskListSection<>(this);
        }
    }
}
