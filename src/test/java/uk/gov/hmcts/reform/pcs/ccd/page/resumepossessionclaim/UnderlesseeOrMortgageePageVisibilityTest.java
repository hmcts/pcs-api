package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.page.ShowConditionEvaluator;
import uk.gov.hmcts.reform.pcs.ccd.service.UnderlesseeMortgageeValidator;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static org.mockito.Mockito.mock;

/**
 * The underlessee or mortgagee pages are asked of a social landlord and never of a private landlord.
 */
class UnderlesseeOrMortgageePageVisibilityTest extends BasePageTest {

    private static final String ENTITLED_PAGE = "underlesseeMortgageeEntitledToClaimRelief";
    private static final String DETAILS_PAGE = "underlesseeMortgageeDetails";
    private static final Pattern OPEN_BRACKET_NOT_EQUALS = Pattern.compile("\\(\\s*+\\w++!=");
    private static final Pattern NOT_EQUALS_CLOSE_BRACKET = Pattern.compile("!=\"[^\"]*+\"\\)");

    private final Map<String, String> pageShowConditions = new LinkedHashMap<>();

    @BeforeEach
    void setUp() {
        List<CcdPageConfiguration> pages = List.of(
            new UnderlesseeOrMortgageeEntitledToClaimRelief(),
            new UnderlesseeOrMortgageeDetailsPage(mock(UnderlesseeMortgageeValidator.class))
        );
        for (CcdPageConfiguration page : pages) {
            setPageUnderTest(page);
            pageShowConditions.putAll(event.getFields().getPageShowConditions());
        }
    }

    @ParameterizedTest
    @MethodSource("journeys")
    void shouldShowOnlyThePagesOfTheJourney(Map<String, Object> caseData, Set<String> expectedPages) {
        Set<String> shownPages = pageShowConditions.entrySet().stream()
            .filter(entry -> ShowConditionEvaluator.matches(entry.getValue(), caseData))
            .map(Map.Entry::getKey)
            .collect(Collectors.toCollection(TreeSet::new));

        assertThat(shownPages).containsExactlyInAnyOrderElementsOf(expectedPages);
    }

    @Test
    void shouldUseConditionsTheDefinitionStoreAccepts() {
        assertThat(pageShowConditions.values())
            .noneMatch(condition -> OPEN_BRACKET_NOT_EQUALS.matcher(condition).find()
                || NOT_EQUALS_CLOSE_BRACKET.matcher(condition).find());
    }

    private static Stream<Arguments> journeys() {
        return Stream.of(
            argumentSet("Social landlord, flag off", data(null, null), Set.of(ENTITLED_PAGE)),
            argumentSet("Social landlord, flag off, underlessee", data(null, "YES"),
                        Set.of(ENTITLED_PAGE, DETAILS_PAGE)),
            argumentSet("Social landlord, flag on", data("No", null), Set.of(ENTITLED_PAGE)),
            argumentSet("Social landlord, flag on, underlessee", data("No", "YES"),
                        Set.of(ENTITLED_PAGE, DETAILS_PAGE)),
            argumentSet("Social landlord, no underlessee", data("No", "NO"), Set.of(ENTITLED_PAGE)),
            argumentSet("Private landlord", data("Yes", null), Set.of()),
            argumentSet("Private landlord with a stale underlessee answer", data("Yes", "YES"), Set.of())
        );
    }

    private static Map<String, Object> data(String claimantTypePrivateLandlord, String hasUnderlesseeOrMortgagee) {
        Map<String, Object> data = new HashMap<>();
        if (claimantTypePrivateLandlord != null) {
            data.put("claimantTypePrivateLandlord", claimantTypePrivateLandlord);
        }
        if (hasUnderlesseeOrMortgagee != null) {
            data.put("hasUnderlesseeOrMortgagee", hasUnderlesseeOrMortgagee);
        }
        return data;
    }

}
