package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.ccd.sdk.tasklist.EventPages;
import uk.gov.hmcts.ccd.sdk.tasklist.EventPages.AnswerField;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskList;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListSection;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TaskListSummaryRendererTest {

    private final ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();
    private final TaskListSummaryRenderer underTest =
        new TaskListSummaryRenderer(objectMapper, new AddressFormatter(), new MoneyFormatter());

    private final Map<String, List<AnswerField>> pageFields = new HashMap<>();
    private final Map<String, String> pageShowConditions = new HashMap<>();
    private final Map<String, String> pageLabels = new HashMap<>();
    private final List<TaskListSection<PCSCase>> sections = new ArrayList<>();
    private TaskList<PCSCase> taskList;
    private ObjectNode answers;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        taskList = mock(TaskList.class);
        when(taskList.getSections()).thenReturn(sections);
        when(taskList.getEventPages()).thenReturn(new EventPages(
            Map.of(), pageShowConditions, Map.of(), pageFields, Set.of(), null, pageLabels));
        answers = objectMapper.createObjectNode();
    }

    @Test
    void shouldGroupAnswersBySectionInOrderUsingSectionTitles() {
        // Given
        section("one", "First section", "pageA");
        section("two", "Second section", "pageB");
        field("pageA", "claimDueToRentArrears", "Do your grounds include rent arrears?");
        field("pageB", "tenancy_ReasonsForNoTenancyLicenceDocuments", "Why no documents?");
        answers.put("claimDueToRentArrears", "Yes");
        answers.put("tenancy_ReasonsForNoTenancyLicenceDocuments", "Lost");

        // When
        String html = render();

        // Then
        assertThat(html.indexOf("First section")).isNotNegative().isLessThan(html.indexOf("Second section"));
        assertThat(html).contains(row("Do your grounds include rent arrears?", "Yes"))
            .contains(row("Why no documents?", "Lost"))
            .contains("govuk-summary-list")
            .doesNotContain("Change");
    }

    @Test
    void shouldLeaveOutSectionsAndPagesWithNoAnswers() {
        // Given
        section("one", "First section", "pageA");
        section("two", "Empty section", "pageB");
        field("pageA", "claimDueToRentArrears", "Rent arrears?");
        field("pageB", "tenancy_ReasonsForNoTenancyLicenceDocuments", "Why?");
        answers.put("claimDueToRentArrears", "No");

        // When
        String html = render();

        // Then
        assertThat(html).contains("First section").doesNotContain("Empty section").doesNotContain("Why?");
    }

    @Test
    void shouldLeaveOutHiddenPagesAndHiddenQuestions() {
        // Given
        section("one", "Section", "pageA", "pageB");
        field("pageA", "claimDueToRentArrears", "Rent arrears?");
        field("pageB", "tenancy_ReasonsForNoTenancyLicenceDocuments", "Hidden page question");
        pageShowConditions.put("pageB", "claimDueToRentArrears=\"Yes\"");
        pageFields.get("pageA").add(new AnswerField(
            "alternativesToPossession", "Hidden question", "claimDueToRentArrears=\"Yes\"", List.of()));
        answers.put("claimDueToRentArrears", "No");
        answers.put("tenancy_ReasonsForNoTenancyLicenceDocuments", "Lost");
        answers.putArray("alternativesToPossession").add("DEMOTION_OF_TENANCY");

        // When
        String html = render();

        // Then
        assertThat(html).contains("Rent arrears?").doesNotContain("Hidden page question")
            .doesNotContain("Hidden question");
    }

    @Test
    void shouldListAQuestionOnlyOnce() {
        // Given
        section("one", "Section", "pageA", "pageB");
        field("pageA", "claimDueToRentArrears", "Rent arrears?");
        field("pageB", "claimDueToRentArrears", "Rent arrears?");
        answers.put("claimDueToRentArrears", "Yes");

        // When
        String html = render();

        // Then
        assertThat(html.split("Rent arrears\\?", -1)).hasSize(2);
    }

    @Test
    void shouldFormatEachTypeOfAnswer() {
        // Given
        section("one", "Section", "page");
        field("page", "claimDueToRentArrears", "Yes or no");
        field("page", "rentDetails_Frequency", "Enum");
        field("page", "tenancy_TenancyLicenceDate", "Date");
        field("page", "rentDetails_CurrentRent", "Money");
        field("page", "propertyAddress", "Address");
        field("page", "claimantType", "Dynamic list");
        field("page", "alternativesToPossession", "Several");
        field("page", "tenancy_TenancyLicenceDocuments", "Documents");
        answers.put("claimDueToRentArrears", "No");
        answers.put("rentDetails_Frequency", "FORTNIGHTLY");
        answers.put("tenancy_TenancyLicenceDate", "2026-03-07");
        answers.put("rentDetails_CurrentRent", "125050");
        answers.putObject("propertyAddress")
            .put("AddressLine1", "1 High Street").put("PostTown", "Leeds").put("PostCode", "LS1 1AA");
        ObjectNode claimantType = answers.putObject("claimantType");
        claimantType.putObject("value").put("code", "OTHER").put("label", "Other landlord");
        claimantType.putArray("list_items");
        answers.putArray("alternativesToPossession").add("DEMOTION_OF_TENANCY").add("SUSPENSION_OF_RIGHT_TO_BUY");
        ObjectNode document = answers.putArray("tenancy_TenancyLicenceDocuments").addObject().putObject("value");
        document.put("document_url", "http://dm/doc").put("document_filename", "agreement.pdf");

        // When
        String html = render();

        // Then
        assertThat(html)
            .contains(row("Yes or no", "No"))
            .contains(row("Enum", "Fortnightly"))
            .contains(row("Date", "7 March 2026"))
            .contains(row("Money", "£1250.50"))
            .contains(row("Address", "1 High Street, Leeds, LS1 1AA"))
            .contains(row("Dynamic list", "Other landlord"))
            .contains(row("Several", "Demotion of tenancy<br>Suspension of right to buy"))
            .contains(row("Documents", "agreement.pdf"))
            .doesNotContain("http://dm/doc")
            .doesNotContain("{");
    }

    @Test
    void shouldShowOneLineForEachItemOfACollection() {
        // Given
        section("one", "Section", "page");
        field("page", "tenancy_TenancyLicenceDocuments", "Documents");
        var documents = answers.putArray("tenancy_TenancyLicenceDocuments");
        documents.addObject().putObject("value").put("document_filename", "a.pdf");
        documents.addObject().putObject("value").put("document_filename", "b.pdf");

        // When
        String html = render();

        // Then
        assertThat(html).contains(row("Documents", "a.pdf<br>b.pdf"));
    }

    @Test
    void shouldShowMembersOfAComplexAnswerAsRowsWhenItHasNoLabelOfItsOwn() {
        // Given
        section("one", "Section", "page");
        pageFields.computeIfAbsent("page", page -> new ArrayList<>()).add(new AnswerField(
            "additionalReasonsForPossession", "", null,
            List.of(new AnswerField("hasReasons", "Any other information?", null, List.of()),
                    new AnswerField("reasons", "Additional reasons", null, List.of()))));
        answers.putObject("additionalReasonsForPossession").put("hasReasons", "YES").put("reasons", "Because");

        // When
        String html = render();

        // Then
        assertThat(html).contains(row("Any other information?", "Yes")).contains(row("Additional reasons", "Because"));
    }

    @Test
    void shouldLeaveOutMembersOfAComplexAnswerWhoseShowConditionIsFalse() {
        // Given
        section("one", "Section", "page");
        pageFields.computeIfAbsent("page", page -> new ArrayList<>()).add(new AnswerField(
            "additionalReasonsForPossession", "", null,
            List.of(new AnswerField("hasReasons", "Any other information?", null, List.of()),
                    new AnswerField("reasons", "Additional reasons", "claimDueToRentArrears=\"Yes\"",
                                    List.of()))));
        answers.putObject("additionalReasonsForPossession").put("hasReasons", "NO").put("reasons", "Because");
        answers.put("claimDueToRentArrears", "No");

        // When
        String html = render();

        // Then
        assertThat(html).contains(row("Any other information?", "No")).doesNotContain("Additional reasons");
    }

    @Test
    void shouldNestMembersOfAComplexAnswerThatHasALabel() {
        // Given
        section("one", "Section", "page");
        pageFields.computeIfAbsent("page", page -> new ArrayList<>()).add(new AnswerField(
            "additionalReasonsForPossession", "More reasons", null,
            List.of(new AnswerField("reasons", "Additional reasons", null, List.of()))));
        answers.putObject("additionalReasonsForPossession").put("reasons", "Because");

        // When
        String html = render();

        // Then
        assertThat(html).contains("More reasons")
            .contains("<dd class=\"govuk-summary-list__value\"><dl class=\"govuk-summary-list "
                          + "govuk-summary-list--no-border\">")
            .contains(row("Additional reasons", "Because"));
    }

    @Test
    void shouldShowANestedComplexMemberUnderItsDeclaredLabelAsAnAddress() {
        // Given: the nested address is a scope of its own, so it has no field and no label of its own
        section("one", "Section", "page");
        AnswerField address = new AnswerField("correspondenceAddress", "", null, List.of(
            new AnswerField("AddressLine1", "Building and street", null, List.of())));
        pageFields.computeIfAbsent("page", page -> new ArrayList<>()).add(new AnswerField(
            "defendant1", "", null,
            List.of(new AnswerField("firstName", "First name", null, List.of()), address)));
        ObjectNode defendant = answers.putObject("defendant1");
        defendant.put("firstName", "Ann");
        defendant.putObject("correspondenceAddress")
            .put("AddressLine1", "1 High Street").put("PostTown", "Leeds").put("PostCode", "LS1 1AA");

        // When
        String html = render();

        // Then
        assertThat(html).contains(row("First name", "Ann"))
            .contains(row("Enter address details", "1 High Street, Leeds, LS1 1AA"));
    }

    @Test
    void shouldLeaveOutAComplexAnswerWhenNoMembersAreListed() {
        // Given
        section("one", "Section", "page");
        field("page", "additionalReasonsForPossession", "Reasons");
        answers.putObject("additionalReasonsForPossession").put("reasons", "Because");

        // When
        String html = render();

        // Then
        assertThat(html).isEmpty();
    }

    @Test
    void shouldEscapeLabelsAndValues() {
        // Given
        section("one", "Tom & <Jerry>", "page");
        field("page", "tenancy_ReasonsForNoTenancyLicenceDocuments", "Why <b>not</b>?");
        answers.put("tenancy_ReasonsForNoTenancyLicenceDocuments", "<script>alert(\"x\")</script>\nsecond & line");

        // When
        String html = render();

        // Then
        assertThat(html)
            .contains("Tom &amp; &lt;Jerry&gt;")
            .contains("Why &lt;b&gt;not&lt;/b&gt;?")
            .contains("&lt;script&gt;alert(&quot;x&quot;)&lt;/script&gt;<br>second &amp; line")
            .doesNotContain("<script>")
            .doesNotContain("<b>");
    }

    @Test
    void shouldSubstitutePlaceholdersInLabelsFromTheAnswersAndEscapeThem() {
        // Given
        section("one", "Section", "page");
        field("page", "claimDueToRentArrears", "Is it about ${claimantType} circumstances?");
        answers.put("claimDueToRentArrears", "Yes");
        answers.put("claimantType", "Tom & <b>Jerry</b>");

        // When
        String html = render();

        // Then
        assertThat(html).contains("Is it about Tom &amp; &lt;b&gt;Jerry&lt;/b&gt; circumstances?")
            .doesNotContain("${");
    }

    @Test
    void shouldUseThePageLabelWhenAPlaceholderHasNoAnswer() {
        // Given
        section("one", "Section", "page");
        field("page", "claimDueToRentArrears", "Is it about ${claimantType} circumstances?");
        pageLabels.put("page", "Circumstances");
        answers.put("claimDueToRentArrears", "Yes");

        // When
        String html = render();

        // Then
        assertThat(html).contains(row("Circumstances", "Yes")).doesNotContain("${");
    }

    @Test
    void shouldUseThePageLabelWhenAQuestionHasNoLabel() {
        // Given
        section("one", "Section", "page");
        field("page", "tenancy_ReasonsForNoTenancyLicenceDocuments", " ");
        pageLabels.put("page", "Documents page");
        answers.put("tenancy_ReasonsForNoTenancyLicenceDocuments", "Lost");

        // When
        String html = render();

        // Then
        assertThat(html).contains(row("Documents page", "Lost"));
    }

    @Test
    void shouldLeaveOutSectionsThatDoNotApply() {
        // Given
        TaskListSection<PCSCase> section = TaskListSection.<PCSCase>builder("one", "Section")
            .appliesWhen(data -> false)
            .build();
        section.addPage("page");
        sections.add(section);
        field("page", "claimDueToRentArrears", "Rent arrears?");
        answers.put("claimDueToRentArrears", "Yes");

        // When
        String html = render();

        // Then
        assertThat(html).isEmpty();
    }

    @Test
    void shouldRenderNothingWhenNothingIsAnswered() {
        // Given
        section("one", "Section", "page");
        field("page", "claimDueToRentArrears", "Rent arrears?");

        // When / Then
        assertThat(render()).isEmpty();
    }

    @Test
    void shouldNotIndentOrLeaveBlankLinesSoManageCaseLeavesTheHtmlAlone() {
        // Given
        section("one", "Section", "page");
        field("page", "claimDueToRentArrears", "Rent arrears?");
        answers.put("claimDueToRentArrears", "Yes");

        // When
        String html = render();

        // Then
        assertThat(html.lines()).isNotEmpty().allSatisfy(line -> assertThat(line).isNotBlank().doesNotStartWith(" "));
    }

    private String render() {
        return underTest.render(taskList, PCSCase.builder().build(), answers);
    }

    private void section(String id, String title, String... pageIds) {
        TaskListSection<PCSCase> section = TaskListSection.<PCSCase>builder(id, title).build();
        for (String pageId : pageIds) {
            section.addPage(pageId);
        }
        sections.add(section);
    }

    private void field(String page, String id, String label) {
        pageFields.computeIfAbsent(page, key -> new ArrayList<>()).add(new AnswerField(id, label, null, List.of()));
    }

    private static String row(String label, String valueHtml) {
        return "<dt class=\"govuk-summary-list__key\">" + label + "</dt>\n"
            + "<dd class=\"govuk-summary-list__value\">" + valueHtml + "</dd>";
    }
}
