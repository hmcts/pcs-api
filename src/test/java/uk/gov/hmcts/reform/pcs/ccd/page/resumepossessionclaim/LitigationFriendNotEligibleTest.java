package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.page.ShowConditionEvaluator;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

class LitigationFriendNotEligibleTest extends BasePageTest {

    private static final String FLAG = "featureFlags.lrPrivateLandlordMakeAClaimEnabled";

    @BeforeEach
    void setUp() {
        setPageUnderTest(new LitigationFriendNotEligible());
    }

    @ParameterizedTest
    @MethodSource("journeys")
    void shouldShowOnlyForALitigationFriendWithTheFlagOn(Map<String, Object> caseData, boolean shown) {
        String showCondition = event.getFields().getPageShowConditions().get(LitigationFriendNotEligible.PAGE_ID);

        assertThat(ShowConditionEvaluator.matches(showCondition, caseData)).isEqualTo(shown);
    }

    @Test
    void shouldTurnTheUserAwayWithTheNotEligibleError() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(
            PCSCase.builder().claimMadeFor(ClaimMadeFor.LITIGATION_FRIEND).build());

        assertThat(response.getErrorMessageOverride()).isEqualTo("You cannot use this online service");
    }

    @Test
    void shouldTellTheUserToUseFormN5() {
        Field info = event.getFields().getFields().stream()
            .map(Field.FieldBuilder::build)
            .filter(field -> "litigationFriendNotEligible-info".equals(field.getId()))
            .findFirst()
            .orElseThrow();

        assertThat(info.getLabel())
            .contains("You cannot make a claim as a litigation friend using this service yet.")
            .contains("Use <a href=\"https://www.gov.uk/government/publications/"
                          + "form-n5-claim-form-for-possession-of-property\"")
            .contains("form N5 (opens in new tab)</a> to make your claim instead.")
            .contains("target=\"_blank\"")
            .contains("rel=\"noreferrer noopener\"")
            .contains("class=\"govuk-link\"")
            .contains("To exit to the case list, select ‘Cancel’");
    }

    private static Stream<Arguments> journeys() {
        return Stream.of(
            argumentSet("Litigation friend, flag on", data("YES", "LITIGATION_FRIEND"), true),
            argumentSet("Client, flag on", data("YES", "A_CLIENT"), false),
            argumentSet("My organisation, flag on", data("YES", "MY_ORGANISATION"), false),
            argumentSet("Litigation friend, flag off", data("NO", "LITIGATION_FRIEND"), false),
            argumentSet("Litigation friend, flag missing", data(null, "LITIGATION_FRIEND"), false),
            argumentSet("Nothing chosen, flag on", data("YES", null), false)
        );
    }

    private static Map<String, Object> data(String flag, String claimMadeFor) {
        Map<String, Object> data = new HashMap<>();
        if (flag != null) {
            data.put(FLAG, flag);
        }
        if (claimMadeFor != null) {
            data.put("claimMadeFor", claimMadeFor);
        }
        return data;
    }

}
