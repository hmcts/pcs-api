package uk.gov.hmcts.reform.pcs.ccd.event.message;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.DisplayContext;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.Field.FieldBuilder;
import uk.gov.hmcts.reform.pcs.ccd.entity.CaseMessageEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class SendReplyMessageTest extends BaseEventTest {

    @InjectMocks
    private SendReplyMessage underTest;

    @BeforeEach
    void setUp() {
        setEventUnderTest(underTest);
    }

    @Test
    void shouldOnlyShowEventWhenMakeOrderIsEnabled() {
        assertConfiguredShowConditions("featureFlags.makeOrderEnabled=\"YES\"");
    }

    @Test
    void shouldLeaveTheSendOrReplyQuestionToXuiAsMandatory() {
        assertThat(field("messageAction").getContext()).isEqualTo(DisplayContext.Mandatory);
    }

    @Test
    void shouldAskWhichMessageOnTheFirstPageWhenReplying() {
        Field<?, ?, ?, ?> replyList = field("messageReplyList");

        assertThat(replyList.getPage()).isEqualTo("messageAction");
        assertThat(replyList.getShowCondition())
            .isEqualTo("messageAction=\"REPLY\" AND messageHasOpenMessages=\"Yes\"");
        assertThat(configuredEvent.getFields().getPagesToMidEvent()).doesNotContainKey("chooseMessage");
    }

    @Test
    void shouldLabelTheCheckYourAnswersButtonSubmit() {
        assertThat(configuredEvent.getEndButtonLabel()).isEqualTo("Submit");
    }

    @Test
    void shouldShowTheSubjectAsWrittenNotAsMarkdownOrHtml() {
        CaseMessageEntity message = CaseMessageEntity.builder()
            .subject("<img src=x> [GA1](x) *now* #2 O'Neil's ${caseTitleMarkdown}").build();

        assertThat(SendReplyMessage.summary(message)).startsWith(
            "### &#60;img src=x&#62; &#91;GA1&#93;(x) &#42;now&#42; &#35;2 O&#39;Neil&#39;s "
                + "&#36;&#123;caseTitleMarkdown&#125;\n\n");
    }

    private Field<?, ?, ?, ?> field(String id) {
        return configuredEvent.getFields().getFields().stream()
            .map(FieldBuilder::build)
            .map(field -> (Field<?, ?, ?, ?>) field)
            .filter(field -> id.equals(field.getId()))
            .findFirst().orElseThrow();
    }
}
