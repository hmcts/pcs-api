package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

class ClaimantTypeNotEligiblePagesTest extends BasePageTest {

    private static final String FLAG_OFF = "featureFlags.lrPrivateLandlordMakeAClaimEnabled!=\"YES\"";
    private static final String FLAG_ON = "featureFlags.lrPrivateLandlordMakeAClaimEnabled=\"YES\"";

    @ParameterizedTest
    @MethodSource("pages")
    void shouldShowTodaysWordingWhenTheFlagIsOff(CcdPageConfiguration page, String labelId,
                                                  String flagOffWording, String flagOnWording,
                                                  String whatToDoNext) {
        setPageUnderTest(page);

        Field field = field(labelId);

        assertThat(field.getShowCondition()).isEqualTo(FLAG_OFF);
        assertThat(field.getLabel())
            .contains(flagOffWording)
            .doesNotContain("private landlords")
            .contains(whatToDoNext);
    }

    @ParameterizedTest
    @MethodSource("pages")
    void shouldNamePrivateLandlordsWhenTheFlagIsOn(CcdPageConfiguration page, String labelId,
                                                   String flagOffWording, String flagOnWording,
                                                   String whatToDoNext) {
        setPageUnderTest(page);

        Field field = field(labelId + "PrivateLandlord");

        assertThat(field.getShowCondition()).isEqualTo(FLAG_ON);
        assertThat(field.getLabel())
            .contains(flagOnWording)
            .doesNotContain(flagOffWording)
            .contains(whatToDoNext)
            .contains("To exit to the case list, select ‘Cancel’");
    }

    private static Stream<Arguments> pages() {
        return Stream.of(
            argumentSet("England", new ClaimantTypeNotEligibleEngland(), "claimantTypeNotEligibleEngland-info",
                        "This service is currently only available for registered providers of social housing.",
                        "This service is currently only available for registered providers of social housing and "
                            + "private landlords.",
                        "for other claim types, use form N5 and the correct particulars of claim form"),
            argumentSet("Wales", new ClaimantTypeNotEligibleWales(), "claimantTypeNotEligibleWales-info",
                        "This service is currently only available for community landlords.",
                        "This service is currently only available for community landlords and private landlords.",
                        "Use form N5 Wales and the correct particulars of claim form.")
        );
    }

    private Field field(String id) {
        return event.getFields().getFields().stream()
            .map(Field.FieldBuilder::build)
            .filter(field -> id.equals(field.getId()))
            .findFirst()
            .orElseThrow();
    }

}
