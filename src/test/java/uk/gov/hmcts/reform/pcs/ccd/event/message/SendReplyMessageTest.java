package uk.gov.hmcts.reform.pcs.ccd.event.message;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.DisplayContext;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.Field.FieldBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.message.MessageCategory;
import uk.gov.hmcts.reform.pcs.ccd.entity.CaseMessageEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;

import java.util.Set;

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
    void shouldKeepTheSubjectOutOfTheMarkdownSummary() {
        CaseMessageEntity message = CaseMessageEntity.builder()
            .subject("<img src=x> [GA1](x) *now*").categories(Set.of(MessageCategory.HEARING)).build();

        assertThat(SendReplyMessage.summary(message)).isEqualTo("**What it relates to:** A hearing");
    }

    @Test
    void shouldShowTheSubjectOnTheReplyPageAsItsOwnField() {
        assertThat(field("messageReplySubject").getPage()).isEqualTo("replyOrClose");
        assertThat(field("messageReplySubject").getContext()).isEqualTo(DisplayContext.ReadOnly);
    }

    private Field<?, ?, ?, ?> field(String id) {
        return configuredEvent.getFields().getFields().stream()
            .map(FieldBuilder::build)
            .map(field -> (Field<?, ?, ?, ?>) field)
            .filter(field -> id.equals(field.getId()))
            .findFirst().orElseThrow();
    }
}
