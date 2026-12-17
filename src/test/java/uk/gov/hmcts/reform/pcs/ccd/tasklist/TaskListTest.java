package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskList.QuestionProgress;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TaskListTest {

    private record Claim(String country, boolean hasRent) {
    }

    private static final QuestionProgress NONE = new QuestionProgress(2, 0);
    private static final QuestionProgress SOME = new QuestionProgress(2, 1);
    private static final QuestionProgress ALL = new QuestionProgress(2, 2);

    private TaskList<Claim> underTest;
    private TaskListSection<Claim> about;
    private TaskListSection<Claim> rent;
    private TaskListSection<Claim> submit;
    private final Map<String, QuestionProgress> progress = new HashMap<>();

    @BeforeEach
    void setUp() {
        underTest = new TaskList<>("PCS", "PCS", "makeClaim");

        about = TaskListSection.<Claim>builder("about", "About you", "1. Claim")
            .entryPage(claim -> "Wales".equals(claim.country()) ? "aboutWales" : "aboutEngland")
            .terminalPages("aboutLast")
            .build();
        rent = TaskListSection.<Claim>builder("rent", "Rent", "1. Claim")
            .appliesWhen(Claim::hasRent)
            .terminalPages("rentLast")
            .build();
        submit = TaskListSection.<Claim>builder("submit", "Submit", "2. Submit")
            .terminalPages("sot")
            .requiresOtherSectionsDone()
            .build();

        underTest.addSection(about);
        about.addPage("aboutEngland");
        about.addPage("aboutWales");
        about.addPage("aboutLast");
        underTest.addSection(rent);
        rent.addPage("rentFirst");
        rent.addPage("rentLast");
        underTest.addSection(submit);
        submit.addPage("sot");
    }

    @Test
    void shouldMakeSectionsAvailableWhenNothingIsAnswered() {
        progress.put("about", NONE);
        progress.put("rent", NONE);

        assertThat(statusesOf(new Claim("England", true), Set.of())).extracting(SectionStatus::status)
            .containsExactly(TaskStatus.AVAILABLE, TaskStatus.AVAILABLE, TaskStatus.NOT_AVAILABLE_YET);
    }

    @Test
    void shouldBeInProgressWhenSomeQuestionsAreAnswered() {
        progress.put("about", SOME);

        assertThat(statusesOf(new Claim("England", true), Set.of()).getFirst().status())
            .isEqualTo(TaskStatus.IN_PROGRESS);
    }

    @Test
    void shouldBeInProgressWhenEveryQuestionIsAnsweredButTheSectionIsNotConfirmed() {
        progress.put("about", ALL);

        assertThat(statusesOf(new Claim("England", true), Set.of("aboutEngland")).getFirst().status())
            .isEqualTo(TaskStatus.IN_PROGRESS);
    }

    @Test
    void shouldBeInProgressWhenConfirmedButAQuestionIsUnanswered() {
        progress.put("about", SOME);

        assertThat(statusesOf(new Claim("England", true), Set.of("aboutLast")).getFirst().status())
            .isEqualTo(TaskStatus.IN_PROGRESS);
    }

    @Test
    void shouldBeDoneWhenEveryQuestionIsAnsweredAndTheSectionIsConfirmed() {
        progress.put("about", ALL);

        assertThat(statusesOf(new Claim("England", true), Set.of("aboutLast")).getFirst().status())
            .isEqualTo(TaskStatus.DONE);
    }

    @Test
    void shouldBeDoneWhenConfirmedWithNoQuestionsToAnswer() {
        progress.put("about", QuestionProgress.NONE);

        assertThat(statusesOf(new Claim("England", true), Set.of("aboutLast")).getFirst().status())
            .isEqualTo(TaskStatus.DONE);
        assertThat(statusesOf(new Claim("England", true), Set.of()).getFirst().status())
            .isEqualTo(TaskStatus.AVAILABLE);
    }

    @Test
    void shouldScoreEachSectionByItsOwnAnswers() {
        progress.put("rent", SOME);

        assertThat(statusesOf(new Claim("England", true), Set.of())).extracting(SectionStatus::status)
            .containsExactly(TaskStatus.AVAILABLE, TaskStatus.IN_PROGRESS, TaskStatus.NOT_AVAILABLE_YET);
    }

    @Test
    void shouldOmitSectionsThatDoNotApply() {
        assertThat(statusesOf(new Claim("England", false), Set.of()))
            .extracting(status -> status.section().getId()).containsExactly("about", "submit");
    }

    @Test
    void shouldMakeFinalSectionAvailableOnceEveryApplicableSectionIsDone() {
        progress.put("about", ALL);
        progress.put("rent", ALL);

        assertThat(statusesOf(new Claim("England", true), Set.of("aboutLast", "rentLast")))
            .extracting(SectionStatus::status)
            .containsExactly(TaskStatus.DONE, TaskStatus.DONE, TaskStatus.AVAILABLE);
    }

    @Test
    void shouldNotWaitForSectionsThatDoNotApply() {
        progress.put("about", ALL);

        assertThat(statusesOf(new Claim("England", false), Set.of("aboutLast"))).extracting(SectionStatus::status)
            .containsExactly(TaskStatus.DONE, TaskStatus.AVAILABLE);
    }

    @Test
    void shouldKeepFinalSectionBlockedWhileAnotherSectionIsInProgress() {
        progress.put("about", ALL);
        progress.put("rent", SOME);
        progress.put("submit", ALL);

        assertThat(statusesOf(new Claim("England", true), Set.of("aboutLast", "sot")).getLast().status())
            .isEqualTo(TaskStatus.NOT_AVAILABLE_YET);
    }

    @Test
    void shouldBeDoneOnceFinalSectionIsAnsweredAndConfirmedAndOthersDone() {
        progress.put("about", ALL);
        progress.put("rent", ALL);
        progress.put("submit", ALL);

        assertThat(statusesOf(new Claim("England", true), Set.of("aboutLast", "rentLast", "sot")).getLast().status())
            .isEqualTo(TaskStatus.DONE);
    }

    @Test
    void shouldHoldSectionUntilNamedSectionHasAllItsQuestionsAnswered() {
        TaskListSection<Claim> gated = TaskListSection.<Claim>builder("gated", "Gated", "1. Claim")
            .requires("about")
            .build();
        underTest.addSection(gated);
        gated.addPage("gatedPage");

        progress.put("about", SOME);
        assertThat(statusOf("gated", Set.of("aboutLast"))).isEqualTo(TaskStatus.NOT_AVAILABLE_YET);
        progress.put("about", ALL);
        assertThat(statusOf("gated", Set.of())).isEqualTo(TaskStatus.AVAILABLE);
        assertThat(statusOf("gated", Set.of("aboutLast"))).isEqualTo(TaskStatus.AVAILABLE);
        progress.put("gated", SOME);
        assertThat(statusOf("gated", Set.of("aboutLast"))).isEqualTo(TaskStatus.IN_PROGRESS);
    }

    @Test
    void shouldNotHoldSectionForNamedSectionThatShowsNoQuestions() {
        TaskListSection<Claim> gated = TaskListSection.<Claim>builder("gated", "Gated", "1. Claim")
            .requires("about")
            .build();
        underTest.addSection(gated);
        gated.addPage("gatedPage");

        progress.put("about", new QuestionProgress(0, 0));
        assertThat(statusOf("gated", Set.of())).isEqualTo(TaskStatus.AVAILABLE);
    }

    @Test
    void shouldNotWaitForNamedSectionThatDoesNotApply() {
        TaskListSection<Claim> gated = TaskListSection.<Claim>builder("gated", "Gated", "1. Claim")
            .requires("rent")
            .build();
        underTest.addSection(gated);
        gated.addPage("gatedPage");

        assertThat(statusesOf(new Claim("England", false), Set.of()))
            .filteredOn(status -> status.section() == gated)
            .extracting(SectionStatus::status)
            .containsExactly(TaskStatus.AVAILABLE);
    }

    @Test
    void shouldNotReopenASectionWhenAnotherSectionChanges() {
        progress.put("about", ALL);
        progress.put("rent", ALL);

        assertThat(statusesOf(new Claim("England", true), Set.of("aboutLast", "rentLast")).get(1).status())
            .isEqualTo(TaskStatus.DONE);
    }

    private List<SectionStatus<Claim>> statusesOf(Claim claim, Set<String> savedPages) {
        return underTest.statuses(claim, savedPages,
                                  section -> progress.getOrDefault(section.getId(), QuestionProgress.NONE));
    }

    private TaskStatus statusOf(String sectionId, Set<String> savedPages) {
        return statusesOf(new Claim("England", true), savedPages).stream()
            .filter(status -> status.section().getId().equals(sectionId))
            .findFirst().orElseThrow().status();
    }

    @Test
    void shouldResolveEntryPageFromCaseData() {
        assertThat(statusesOf(new Claim("Wales", true), Set.of()).getFirst().entryPage())
            .isEqualTo("aboutWales");
        assertThat(statusesOf(new Claim("England", true), Set.of()).getFirst().entryPage())
            .isEqualTo("aboutEngland");
    }

    @Test
    void shouldDefaultEntryPageToFirstPageOfSection() {
        assertThat(statusesOf(new Claim("England", true), Set.of()).get(1).entryPage())
            .isEqualTo("rentFirst");
    }

    @Test
    void shouldFailWhenSectionWithoutEntryRuleHasNoPages() {
        TaskListSection<Claim> empty = TaskListSection.<Claim>builder("empty", "Empty", "Group").build();

        assertThatThrownBy(() -> empty.entryPageFor(new Claim("England", true)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("empty");
    }

    @Test
    void shouldEvaluateTerminalPagesAgainstCaseData() {
        TaskListSection<Claim> branching = TaskListSection.<Claim>builder("branch", "Branch", "Group")
            .terminalPages(claim -> claim.hasRent() ? Set.of("long") : Set.of("short"))
            .build();

        assertThat(branching.isConfirmed(new Claim("England", true), Set.of("short"))).isFalse();
        assertThat(branching.isConfirmed(new Claim("England", false), Set.of("short"))).isTrue();
    }

}
