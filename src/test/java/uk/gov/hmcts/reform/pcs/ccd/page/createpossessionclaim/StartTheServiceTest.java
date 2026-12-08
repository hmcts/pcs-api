package uk.gov.hmcts.reform.pcs.ccd.page.createpossessionclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.DisplayContext;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;

class StartTheServiceTest extends BasePageTest {

    private static final String PCOL_PARAGRAPH = "Solicitors or legal representatives must continue to submit claims "
        + "using Possession Claim Online (PCOL)";

    @BeforeEach
    void setUp() {
        setPageUnderTest(new StartTheService());
    }

    @Test
    void shouldShowTodaysWordingWhenTheLegalRepPrivateLandlordFlagIsOff() {
        Field field = field("mainContentTop");

        assertThat(field.getShowCondition())
            .isEqualTo("featureFlags.lrPrivateLandlordMakeAClaimEnabled!=\"YES\"");
        assertThat(field.getLabel())
            .contains("You can use this online service if you’re a registered provider of social housing or a "
                          + "community landlord and the property you want to claim possession of is in England or "
                          + "Wales.")
            .contains(PCOL_PARAGRAPH)
            .contains("This service is also available in Welsh (Cymraeg).");
    }

    @Test
    void shouldNamePrivateLandlordsAndDropPcolWhenTheLegalRepPrivateLandlordFlagIsOn() {
        Field field = field("mainContentTopPrivateLandlord");

        assertThat(field.getShowCondition())
            .isEqualTo("featureFlags.lrPrivateLandlordMakeAClaimEnabled=\"YES\"");
        assertThat(field.getLabel())
            .contains("Make a housing possession claim online")
            .contains("You can use this online service if you’re a registered provider of social housing, a "
                          + "community landlord or a private landlord, or their legal representative, and the "
                          + "property you want to claim possession of is in England or Wales.")
            .contains("This service is also available in Welsh (Cymraeg).")
            .doesNotContain("PCOL");
    }

    @Test
    void shouldHaveTheFeatureFlagsForTheLabelShowConditions() {
        Field field = field("featureFlags");

        assertThat(field.getShowCondition()).isEqualTo(NEVER_SHOW);
        assertThat(field.getContext()).isEqualTo(DisplayContext.ReadOnly);
        assertThat(field.isRetainHiddenValue()).isTrue();
    }

    private Field field(String id) {
        return event.getFields().getFields().stream()
            .map(Field.FieldBuilder::build)
            .filter(field -> id.equals(field.getId()))
            .findFirst()
            .orElseThrow();
    }

}
