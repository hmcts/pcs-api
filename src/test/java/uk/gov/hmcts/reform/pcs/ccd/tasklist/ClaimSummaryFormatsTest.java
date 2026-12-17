package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;

import static org.assertj.core.api.Assertions.assertThat;

class ClaimSummaryFormatsTest {

    private final ClaimSummaryFormats underTest =
        new ClaimSummaryFormats(new ObjectMapper(), new AddressFormatter(), new MoneyFormatter());

    @Test
    void shouldWriteMoneyAsPcsAlwaysHas() {
        assertThat(underTest.format("rentDetails_CurrentRent", text("123456"))).contains("£1234.56");
        assertThat(underTest.format("rentDetails_CurrentRent", text("120000"))).contains("£1200");
    }

    @Test
    void shouldFindMoneyInsideAnUnwrappedComplex() {
        assertThat(underTest.format("rentArrears_Total", text("5000"))).contains("£50");
    }

    @Test
    void shouldLeaveAMoneyAnswerThatIsNotANumberToTheSdk() {
        assertThat(underTest.format("rentDetails_CurrentRent", text("abc"))).isEmpty();
    }

    @Test
    void shouldLeaveOtherAnswersToTheSdk() {
        assertThat(underTest.format("claimantName", text("Acme Ltd"))).isEmpty();
        assertThat(underTest.format("claimantName", null)).isEmpty();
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

        assertThat(underTest.format("propertyAddress", address))
            .contains("1 High Street, Flat 2, London, SW1A 1AA");
    }

    @Test
    void shouldNotTakeAComplexThatHasAPostCodeMemberForAnAddress() {
        ObjectNode complex = JsonNodeFactory.instance.objectNode()
            .put("PostCode", "SW1A 1AA")
            .put("somethingElse", "x");

        assertThat(underTest.format("complex", complex)).isEmpty();
    }

    private static JsonNode text(String value) {
        return JsonNodeFactory.instance.textNode(value);
    }
}
