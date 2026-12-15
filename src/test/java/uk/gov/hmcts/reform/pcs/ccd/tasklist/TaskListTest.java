package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TaskListTest {

    private record Claim(String country, boolean hasRent) {
    }

    private TaskList<Claim> underTest;
    private TaskListSection<Claim> about;
    private TaskListSection<Claim> rent;
    private TaskListSection<Claim> submit;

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
    void shouldMakeSectionsAvailableWhenNoPagesSaved() {
        List<SectionStatus<Claim>> statuses = statusesOf(new Claim("England", true), Set.of());

        assertThat(statuses).extracting(SectionStatus::status)
            .containsExactly(TaskStatus.AVAILABLE, TaskStatus.AVAILABLE, TaskStatus.NOT_AVAILABLE_YET);
    }

    @Test
    void shouldBeInProgressWhenSomeButNotTerminalPagesSaved() {
        List<SectionStatus<Claim>> statuses = statusesOf(new Claim("England", true),
                                                                 Set.of("aboutEngland"));

        assertThat(statuses.getFirst().status()).isEqualTo(TaskStatus.IN_PROGRESS);
    }

    @Test
    void shouldBeDoneWhenTerminalPageSaved() {
        List<SectionStatus<Claim>> statuses = statusesOf(new Claim("England", true),
                                                                 Set.of("aboutLast"));

        assertThat(statuses.getFirst().status()).isEqualTo(TaskStatus.DONE);
    }

    @Test
    void shouldIgnoreSavedPagesFromOtherSections() {
        List<SectionStatus<Claim>> statuses = statusesOf(new Claim("England", true),
                                                                 Set.of("rentFirst"));

        assertThat(statuses).extracting(SectionStatus::status)
            .containsExactly(TaskStatus.AVAILABLE, TaskStatus.IN_PROGRESS, TaskStatus.NOT_AVAILABLE_YET);
    }

    @Test
    void shouldOmitSectionsThatDoNotApply() {
        List<SectionStatus<Claim>> statuses = statusesOf(new Claim("England", false), Set.of());

        assertThat(statuses).extracting(status -> status.section().getId()).containsExactly("about", "submit");
    }

    @Test
    void shouldMakeFinalSectionAvailableOnceEveryApplicableSectionIsDone() {
        List<SectionStatus<Claim>> statuses = statusesOf(new Claim("England", true),
                                                                 Set.of("aboutLast", "rentLast"));

        assertThat(statuses).extracting(SectionStatus::status)
            .containsExactly(TaskStatus.DONE, TaskStatus.DONE, TaskStatus.AVAILABLE);
    }

    @Test
    void shouldNotWaitForSectionsThatDoNotApply() {
        List<SectionStatus<Claim>> statuses = statusesOf(new Claim("England", false),
                                                                 Set.of("aboutLast"));

        assertThat(statuses).extracting(SectionStatus::status)
            .containsExactly(TaskStatus.DONE, TaskStatus.AVAILABLE);
    }

    @Test
    void shouldKeepFinalSectionBlockedWhileAnotherSectionIsInProgress() {
        List<SectionStatus<Claim>> statuses = statusesOf(new Claim("England", true),
                                                                 Set.of("aboutLast", "rentFirst", "sot"));

        assertThat(statuses.getLast().status()).isEqualTo(TaskStatus.NOT_AVAILABLE_YET);
    }

    @Test
    void shouldBeDoneOnceFinalSectionTerminalPageSavedAndOthersDone() {
        List<SectionStatus<Claim>> statuses = statusesOf(new Claim("England", true),
                                                                 Set.of("aboutLast", "rentLast", "sot"));

        assertThat(statuses.getLast().status()).isEqualTo(TaskStatus.DONE);
    }

    @Test
    void shouldHoldSectionUntilNamedSectionIsDone() {
        TaskListSection<Claim> gated = TaskListSection.<Claim>builder("gated", "Gated", "1. Claim")
            .requires("about")
            .build();
        underTest.addSection(gated);
        gated.addPage("gatedPage");

        assertThat(statusOf("gated", Set.of())).isEqualTo(TaskStatus.NOT_AVAILABLE_YET);
        assertThat(statusOf("gated", Set.of("aboutEngland"))).isEqualTo(TaskStatus.NOT_AVAILABLE_YET);
        assertThat(statusOf("gated", Set.of("aboutLast"))).isEqualTo(TaskStatus.AVAILABLE);
        assertThat(statusOf("gated", Set.of("aboutLast", "gatedPage"))).isEqualTo(TaskStatus.IN_PROGRESS);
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

    private List<SectionStatus<Claim>> statusesOf(Claim claim, Set<String> savedPages) {
        return underTest.statuses(claim, savedPages, Set.of());
    }

    private List<SectionStatus<Claim>> statusesOf(Claim claim, Set<String> savedPages, Set<String> withAnswers) {
        return underTest.statuses(claim, savedPages, withAnswers);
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

        assertThat(branching.isCompleted(new Claim("England", true), Set.of("short"))).isFalse();
        assertThat(branching.isCompleted(new Claim("England", false), Set.of("short"))).isTrue();
    }

    @Test
    void shouldBeInProgressWhenAPageOfASectionWasSavedBeforeButIsNotNow() {
        List<SectionStatus<Claim>> statuses = statusesOf(new Claim("England", true), Set.of(), Set.of("aboutEngland"));

        assertThat(statuses).extracting(SectionStatus::status)
            .containsExactly(TaskStatus.IN_PROGRESS, TaskStatus.AVAILABLE, TaskStatus.NOT_AVAILABLE_YET);
    }

    @Test
    void shouldBeDoneWhenATerminalPageIsSavedWhateverWasSavedBefore() {
        List<SectionStatus<Claim>> statuses = statusesOf(new Claim("England", true), Set.of("aboutLast"),
                                                                 Set.of("aboutEngland"));

        assertThat(statuses.getFirst().status()).isEqualTo(TaskStatus.DONE);
    }

    @Test
    void shouldNotUnlockASectionThatNeedsOthersJustBecauseTheyWereWorkedOn() {
        List<SectionStatus<Claim>> statuses = statusesOf(new Claim("England", true), Set.of(),
                                                                 Set.of("aboutEngland", "rentFirst", "sot"));

        assertThat(statuses.getLast().status()).isEqualTo(TaskStatus.NOT_AVAILABLE_YET);
    }

}
