package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.EventPages.AnswerField;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class EventPagesAnsweredTest {

    private static final String PAGE = "page";

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldBeAnsweredOnlyWhenEveryMandatoryQuestionHasAValue() throws Exception {
        EventPages pages = pagesOf(Set.of("first", "second"),
                                   new AnswerField("first", "", null, List.of(), true),
                                   new AnswerField("second", "", null, List.of(), true));

        assertThat(pages.isAnswered(PAGE, json("{\"first\":\"a\"}"), false)).isFalse();
        assertThat(pages.isAnswered(PAGE, json("{\"first\":\"a\",\"second\":\"NO\"}"), false)).isTrue();
        assertThat(pages.isAnswered(PAGE, json("{\"first\":\"a\",\"second\":\"\"}"), true)).isFalse();
    }

    @Test
    void shouldNotAskForAMandatoryQuestionThatIsNotShown() throws Exception {
        EventPages pages = pagesOf(Set.of("choice", "reason"),
                                   new AnswerField("choice", "", null, List.of(), true),
                                   new AnswerField("reason", "", "choice=\"NO\"", List.of(), true));

        assertThat(pages.isAnswered(PAGE, json("{\"choice\":\"YES\"}"), false)).isTrue();
        assertThat(pages.isAnswered(PAGE, json("{\"choice\":\"NO\"}"), false)).isFalse();
    }

    @Test
    void shouldReadTheMandatoryMembersOfAComplexAnswer() throws Exception {
        AnswerField address = new AnswerField("address", "", null, List.of(
            new AnswerField("line1", "", null, List.of(), true),
            new AnswerField("line2", "", null, List.of(), false)), false);
        EventPages pages = pagesOf(Set.of("address"), address);

        assertThat(pages.isAnswered(PAGE, json("{\"address\":{\"line2\":\"x\"}}"), false)).isFalse();
        assertThat(pages.isAnswered(PAGE, json("{\"address\":{\"line1\":\"x\"}}"), false)).isTrue();
        assertThat(pages.isAnswered(PAGE, json("{}"), false)).isFalse();
    }

    @Test
    void shouldAnswerAPageOfOptionalQuestionsByAValueOrByHavingBeenSaved() throws Exception {
        EventPages pages = pagesOf(Set.of("note"), new AnswerField("note", "", null, List.of(), false));

        assertThat(pages.isAnswered(PAGE, json("{}"), false)).isFalse();
        assertThat(pages.isAnswered(PAGE, json("{}"), true)).isTrue();
        assertThat(pages.isAnswered(PAGE, json("{\"note\":\"text\"}"), false)).isTrue();
    }

    @Test
    void shouldNotCountTheOptionsOfAListAsAnAnswer() throws Exception {
        EventPages pages = pagesOf(Set.of("choice"), new AnswerField("choice", "", null, List.of(), true));

        assertThat(pages.isAnswered(PAGE, json("{\"choice\":{\"list_items\":[{\"code\":\"A\"}]}}"), false)).isFalse();
        assertThat(pages.isAnswered(
            PAGE, json("{\"choice\":{\"value\":{\"code\":\"A\"},\"list_items\":[{\"code\":\"A\"}]}}"), false))
            .isTrue();
    }

    @Test
    void shouldOnlyAskQuestionsOfPagesThatOwnAnEditableKey() {
        EventPages pages = new EventPages(Map.of(PAGE, Set.of("first")), Map.of());

        assertThat(pages.isQuestionPage(PAGE)).isTrue();
        assertThat(pages.isQuestionPage("informationPage")).isFalse();
    }

    private static EventPages pagesOf(Set<String> owned, AnswerField... fields) {
        return new EventPages(Map.of(PAGE, owned), Map.of(), Map.of(), Map.of(PAGE, List.of(fields)), Map.of());
    }

    private JsonNode json(String json) throws Exception {
        return objectMapper.readTree(json);
    }
}
