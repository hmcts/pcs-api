package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Expected results follow ccd-case-ui-toolkit's ConditionParser, not what a reader might assume.
 */
class ShowConditionEvaluatorTest {

    private static final JsonNode DATA = read("""
        {"country":"Wales",
         "draftYes":"YES", "draftNo":"NO", "flag":"YES",
         "one":"1", "zero":"0",
         "grounds":["RENT","NUISANCE"], "single":["a"],
         "ref":"AB-1234", "blank":"", "padded":" x ", "count":5, "falsy":0, "ticked":true, "nothing":null,
         "dynamic":{"value":{"code":"C1","label":"One"},"list_items":[]},
         "draftDynamic":{"value":{"code":"C2","label":"Two"},"listItems":[]},
         "plainObject":{"value":"v"},
         "nested":{"inner":"X"},
         "topLevel":"T"}""");

    @Test
    void shouldFoldJoinsStrictlyLeftToRightWithNoPrecedence() {
        // A = true, B = false, C = false
        assertThat(evaluate("one=\"1\" OR zero=\"1\" AND blank=\"x\"")).isFalse();
        // (false AND true) OR true
        assertThat(evaluate("one=\"2\" AND zero=\"0\" OR ref=\"AB-1234\"")).isTrue();
        // false OR true AND true
        assertThat(evaluate("one=\"2\" OR zero=\"0\" AND ref=\"AB-1234\"")).isTrue();
        // true AND false OR false
        assertThat(evaluate("one=\"1\" AND zero=\"1\" OR ref=\"x\"")).isFalse();
    }

    @Test
    void shouldEvaluateBracketedGroupsFirst() {
        assertThat(evaluate("one=\"1\" OR (zero=\"1\" AND blank=\"x\")")).isTrue();
        assertThat(evaluate("(one=\"1\" OR zero=\"1\") AND blank=\"x\"")).isFalse();
        assertThat(evaluate("(one=\"1\")")).isTrue();
        assertThat(evaluate("((one=\"2\") OR (zero=\"0\" AND (ref=\"AB-1234\")))")).isTrue();
        assertThat(evaluate("(one=\"2\" OR zero=\"2\") OR (ref=\"x\" OR country=\"Wales\")")).isTrue();
    }

    @Test
    void shouldCompareADynamicListByItsValueCode() {
        assertThat(evaluate("dynamic=\"C1\"")).isTrue();
        assertThat(evaluate("dynamic=\"One\"")).isFalse();
        assertThat(evaluate("dynamic!=\"C1\"")).isFalse();
        assertThat(evaluate("draftDynamic=\"C2\"")).isTrue();
        assertThat(evaluate("plainObject=\"v\"")).isFalse();
    }

    @Test
    void shouldTreatACommaInTheExpectedValueAsASortedListComparison() {
        assertThat(evaluate("grounds=\"RENT,NUISANCE\"")).isTrue();
        assertThat(evaluate("grounds=\"NUISANCE,RENT\"")).isTrue();
        assertThat(evaluate("grounds=\"RENT,OTHER\"")).isFalse();
        assertThat(evaluate("grounds!=\"RENT,OTHER\"")).isTrue();
        assertThat(evaluate("grounds!=\"NUISANCE,RENT\"")).isFalse();
        assertThat(evaluate("missing=\"A,B\"")).isFalse();
        assertThat(evaluate("missing!=\"A,B\"")).isTrue();
    }

    @Test
    void shouldFailASortedListComparisonAgainstAFieldThatIsNotAList() {
        assertThatThrownBy(() -> ShowConditionEvaluator.evaluate("ref=\"A,B\"", DATA))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(ShowConditionEvaluator.isVisible("ref=\"A,B\"", DATA)).isTrue();
    }

    @Test
    void shouldMatchATrailingWildcardAsAPrefixForEquals() {
        assertThat(evaluate("ref=\"AB*\"")).isTrue();
        assertThat(evaluate("ref=\"AB-12*\"")).isTrue();
        assertThat(evaluate("ref=\"CD*\"")).isFalse();
        assertThat(evaluate("ref=\"*\"")).isTrue();
        assertThat(evaluate("count=\"*\"")).isTrue();
        assertThat(evaluate("count=\"5*\"")).isFalse();
        assertThat(evaluate("grounds=\"*\"")).isTrue();
    }

    @Test
    void shouldMatchAWildcardOnlyAtTheEnd() {
        assertThat(evaluate("ref=\"*1234\"")).isFalse();
        assertThat(evaluate("ref=\"A*4\"")).isFalse();
    }

    @Test
    void shouldNotMatchAWildcardAgainstNoValue() {
        assertThat(evaluate("blank=\"*\"")).isFalse();
        assertThat(evaluate("missing=\"*\"")).isFalse();
        assertThat(evaluate("nothing=\"*\"")).isFalse();
        assertThat(evaluate("falsy=\"*\"")).isFalse();
    }

    @Test
    void shouldTreatWildcardNotEqualsAsHasNoValue() {
        assertThat(evaluate("ref!=\"*\"")).isFalse();
        assertThat(evaluate("grounds!=\"*\"")).isFalse();
        assertThat(evaluate("blank!=\"*\"")).isTrue();
        assertThat(evaluate("missing!=\"*\"")).isTrue();
        assertThat(evaluate("ref!=\"AB*\"")).isTrue();
    }

    @Test
    void shouldCompareNotEqualsAsTrimmedStrings() {
        assertThat(evaluate("padded!=\"x\"")).isFalse();
        assertThat(evaluate("padded!=\"y\"")).isTrue();
        assertThat(evaluate("count!=\"5\"")).isFalse();
        assertThat(evaluate("count!=\"6\"")).isTrue();
        assertThat(evaluate("ref!=\"AB-1234\"")).isFalse();
        assertThat(evaluate("ref!=\"ab-1234\"")).isTrue();
        assertThat(evaluate("ticked!=\"true\"")).isFalse();
    }

    @Test
    void shouldTreatAFalsyValueAsEmptyForNotEquals() {
        assertThat(evaluate("missing!=\"\"")).isFalse();
        assertThat(evaluate("blank!=\"\"")).isFalse();
        assertThat(evaluate("falsy!=\"\"")).isFalse();
        assertThat(evaluate("nothing!=\"\"")).isFalse();
        assertThat(evaluate("ref!=\"\"")).isTrue();
    }

    @Test
    void shouldCompareEqualsLooselyAndCaseSensitively() {
        assertThat(evaluate("count=\"5\"")).isTrue();
        assertThat(evaluate("count=\"5.0\"")).isTrue();
        assertThat(evaluate("count=\"6\"")).isFalse();
        assertThat(evaluate("ticked=\"true\"")).isFalse();
        assertThat(evaluate("ticked=\"1\"")).isTrue();
        assertThat(evaluate("single=\"a\"")).isTrue();
        assertThat(evaluate("padded=\"x\"")).isFalse();
        assertThat(evaluate("ref=\"ab-1234\"")).isFalse();
        assertThat(evaluate("country=\"wales\"")).isFalse();
        assertThat(evaluate("country=\"Wales\"")).isTrue();
    }

    @Test
    void shouldMatchAnEmptyExpectedValueAgainstNoValue() {
        assertThat(evaluate("nothing=\"\"")).isTrue();
        assertThat(evaluate("missing=\"\"")).isTrue();
        assertThat(evaluate("blank=\"\"")).isTrue();
        assertThat(evaluate("ref=\"\"")).isFalse();
        assertThat(evaluate("falsy=\"\"")).isTrue();
        assertThat(evaluate("missing=\"x\"")).isFalse();
    }

    @Test
    void shouldSearchAListsJoinedValuesForContains() {
        assertThat(evaluate("grounds CONTAINS \"RENT\"")).isTrue();
        assertThat(evaluate("groundsCONTAINS\"NUISANCE\"")).isTrue();
        assertThat(evaluate("groundsCONTAINS\"OTHER\"")).isFalse();
        assertThat(evaluate("groundsCONTAINS\"RE.T\"")).isTrue();
        assertThat(evaluate("groundsCONTAINS\"\"")).isTrue();
    }

    @Test
    void shouldRequireEveryCommaSeparatedValueForContains() {
        assertThat(evaluate("groundsCONTAINS\"RENT,NUISANCE\"")).isTrue();
        assertThat(evaluate("groundsCONTAINS\"NUISANCE,RENT\"")).isTrue();
        assertThat(evaluate("groundsCONTAINS\"RENT,OTHER\"")).isFalse();
        assertThat(evaluate("missingCONTAINS\"RENT,OTHER\"")).isFalse();
    }

    @Test
    void shouldFindNothingForContainsOnAFieldThatIsNotAList() {
        assertThat(evaluate("refCONTAINS\"AB\"")).isFalse();
        assertThat(evaluate("missingCONTAINS\"AB\"")).isFalse();
        assertThat(evaluate("dynamicCONTAINS\"C1\"")).isFalse();
    }

    @Test
    void shouldBridgeTheDraftsYesOrNoFormatToManageCasesAndNothingElse() {
        assertThat(evaluate("draftYes=\"Yes\"")).isTrue();
        assertThat(evaluate("draftYes!=\"Yes\"")).isFalse();
        assertThat(evaluate("draftNo=\"No\"")).isTrue();
        assertThat(evaluate("draftNo=\"Yes\"")).isFalse();
        assertThat(evaluate("draftYes=\"YES\"")).isTrue();
        assertThat(evaluate("flag=\"YES\"")).isTrue();
        assertThat(evaluate("flag=\"Yes\"")).isTrue();
        assertThat(evaluate("draftYes=\"yes\"")).isFalse();
        assertThat(evaluate("flag=\"No\"")).isFalse();
        assertThat(evaluate("country=\"WALES\"")).isFalse();
    }

    @Test
    void shouldFollowDottedPathsAndSkipAMissingParentLikeManageCase() {
        assertThat(evaluate("nested.inner=\"X\"")).isTrue();
        assertThat(evaluate("nested.inner=\"Y\"")).isFalse();
        assertThat(evaluate("gone.topLevel=\"T\"")).isTrue();
        assertThat(evaluate("grounds.first=\"RENT\"")).isFalse();
    }

    @Test
    void shouldAcceptMetadataReferencesAndUnquotedValues() {
        assertThat(evaluate("[STATE]=\"CASE_ISSUED\"")).isFalse();
        assertThat(evaluate("country=Wales")).isTrue();
        assertThat(evaluate("count=5")).isTrue();
    }

    @Test
    void shouldShowAPageWithNoCondition() {
        assertThat(ShowConditionEvaluator.isVisible(null, DATA)).isTrue();
        assertThat(ShowConditionEvaluator.isVisible(" ", DATA)).isTrue();
    }

    @Test
    void shouldShowAPageWhoseConditionCannotBeUnderstood() {
        assertThat(ShowConditionEvaluator.isVisible("country~\"England\"", DATA)).isTrue();
        assertThat(ShowConditionEvaluator.isVisible("(country=\"England\"", DATA)).isTrue();
        assertThat(ShowConditionEvaluator.isVisible("country=\"England\" garbage", DATA)).isTrue();
        assertThat(ShowConditionEvaluator.isVisible("country=\"Eng!and\"", DATA)).isTrue();
        assertThat(ShowConditionEvaluator.isVisible("country=\"England", DATA)).isTrue();
    }

    @Test
    void shouldRejectUnsupportedSyntax() {
        assertThatThrownBy(() -> ShowConditionEvaluator.evaluate("a>\"1\"", DATA))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ShowConditionEvaluator.evaluate("a=\"1\" AND", DATA))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldListTheFieldsAConditionRefersTo() {
        assertThat(ShowConditionEvaluator.fieldReferences(
            "(a=\"1\" OR featureFlags.x!=\"YES\") AND bCONTAINS\"Z\" AND c CONTAINS \"Y\" AND [STATE]=\"X\""))
            .containsExactlyInAnyOrder("a", "featureFlags.x", "b", "c", "[STATE]");
    }

    private static boolean evaluate(String condition) {
        return ShowConditionEvaluator.evaluate(condition, DATA);
    }

    private static JsonNode read(String json) {
        try {
            return new ObjectMapper().readTree(json);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
