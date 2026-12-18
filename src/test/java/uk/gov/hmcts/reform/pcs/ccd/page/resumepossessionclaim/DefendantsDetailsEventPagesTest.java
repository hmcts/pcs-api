package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.DefendantValidator;
import uk.gov.hmcts.ccd.sdk.tasklist.EventPages;
import uk.gov.hmcts.ccd.sdk.tasklist.EventPages.AnswerField;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class DefendantsDetailsEventPagesTest extends BasePageTest {

    @Mock
    private DefendantValidator defendantValidator;

    private EventPages pages;

    @BeforeEach
    void setUp() {
        setPageUnderTest(new DefendantsDetails(defendantValidator));
        pages = EventPages.from(event.getFields());
    }

    @Test
    void shouldFindTheNestedCorrespondenceAddressOfTheFirstDefendantAndOfEachAdditionalOne() {
        List<AnswerField> fields = pages.fieldsOf("defendantsDetails");

        assertThat(memberIds(fields, "defendant1")).contains("firstName", "correspondenceAddress");
        assertThat(memberIds(fields, "additionalDefendants")).contains("firstName", "correspondenceAddress");
    }

    @Test
    void shouldTreatTheNestedAddressAsAMemberTheUserCanAnswer() {
        assertThat(memberIds(pages.editableMembers("defendant1").orElseThrow())).contains("correspondenceAddress");
        assertThat(memberIds(pages.editableMembers("additionalDefendants").orElseThrow()))
            .contains("correspondenceAddress");
    }

    private static List<String> memberIds(List<AnswerField> members) {
        return members.stream().map(AnswerField::id).toList();
    }

    private static List<String> memberIds(List<AnswerField> fields, String id) {
        return fields.stream().filter(field -> field.id().equals(id)).findFirst().orElseThrow()
            .members().stream().map(AnswerField::id).toList();
    }
}
