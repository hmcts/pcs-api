package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.tasklist.SummaryField;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;

import java.lang.reflect.AnnotatedElement;

import static org.assertj.core.api.Assertions.assertThat;

class ClaimSummaryFormatsTest {

    private final ClaimSummaryFormats underTest =
        new ClaimSummaryFormats(new ObjectMapper(), new AddressFormatter(), new MoneyFormatter());

    @Test
    void shouldWriteMoneyWithoutThousandsSeparatorsOrEmptyPence() throws NoSuchFieldException {
        SummaryField rent = field("rentDetails_CurrentRent", RentDetails.class, "currentRent");

        assertThat(underTest.format(rent, text("123456"))).contains("£1234.56");
        assertThat(underTest.format(rent, text("120000"))).contains("£1200");
    }

    @Test
    void shouldWriteMoneyTheSdkFlagsWithoutAMember() {
        SummaryField flagged = new SummaryField("rentDetails_CurrentRent", null, null, false, true);

        assertThat(underTest.format(flagged, text("5000"))).contains("£50");
    }

    @Test
    void shouldWriteMoneyOfAMemberAnnotatedAsJacksonMoney() throws NoSuchFieldException {
        SummaryField annotated = new SummaryField("rentDetails_CurrentRent", null,
            RentDetails.class.getDeclaredField("currentRent"), false, false);

        assertThat(underTest.format(annotated, text("5000"))).contains("£50");
    }

    @Test
    void shouldLeaveAMoneyAnswerThatIsNotANumberToTheSdk() throws NoSuchFieldException {
        SummaryField rent = field("rentDetails_CurrentRent", RentDetails.class, "currentRent");

        assertThat(underTest.format(rent, text("abc"))).isEmpty();
    }

    @Test
    void shouldLeaveOtherAnswersToTheSdk() throws NoSuchFieldException {
        SummaryField name = new SummaryField("claimantNames", null,
            PCSCase.class.getDeclaredField("claimantNames"), false, false);

        assertThat(underTest.format(name, text("Acme Ltd"))).isEmpty();
        assertThat(underTest.format(name, null)).isEmpty();
    }

    @Test
    void shouldLeaveAnAnswerWithNoMemberToTheSdk() {
        assertThat(underTest.format(new SummaryField("unknown", null, null, false, false), text("123"))).isEmpty();
    }

    @Test
    void shouldWriteAnAddressWithTheLinesTheClaimAsksFor() {
        ObjectNode address = JsonNodeFactory.instance.objectNode()
            .put("AddressLine1", "1 High Street")
            .put("AddressLine2", "Flat 2")
            .put("AddressLine3", "Hidden")
            .put("PostTown", "London")
            .put("County", "Greater London")
            .put("PostCode", "SW1A 1AA")
            .put("Country", "UK");

        assertThat(underTest.format(new SummaryField("propertyAddress", null, null, false, false), address))
            .contains("1 High Street, Flat 2, London, SW1A 1AA");
    }

    @Test
    void shouldNotTakeAComplexThatHasAPostCodeMemberForAnAddress() {
        ObjectNode complex = JsonNodeFactory.instance.objectNode()
            .put("PostCode", "SW1A 1AA")
            .put("somethingElse", "x");

        assertThat(underTest.format(new SummaryField("complex", null, null, false, false), complex)).isEmpty();
    }

    private static SummaryField field(String id, Class<?> owner, String name) throws NoSuchFieldException {
        AnnotatedElement member = owner.getDeclaredField(name);
        return new SummaryField(id, null, member, false, true);
    }

    private static JsonNode text(String value) {
        return JsonNodeFactory.instance.textNode(value);
    }
}
