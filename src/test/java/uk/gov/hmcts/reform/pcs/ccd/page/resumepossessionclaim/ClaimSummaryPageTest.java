package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.DisplayContext;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.ccd.sdk.tasklist.EventPages;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class ClaimSummaryPageTest extends BasePageTest {

    @BeforeEach
    void setUp() {
        setPageUnderTest(new ClaimSummaryPage());
    }

    @Test
    void shouldShowTheSummaryFieldReadOnlyAndNeverShownSoItIsOnlyDisplayedThroughItsLabel() {
        // When
        Map<String, Field<?, ?, ?, ?>> fields = event.getFields().getFields().stream()
            .map(builder -> (Field<?, ?, ?, ?>) builder.build())
            .collect(Collectors.toMap(Field::getId, Function.identity()));

        // Then
        assertThat(fields.get("claimSummaryMarkdown").getContext()).isEqualTo(DisplayContext.ReadOnly);
        assertThat(fields.get("claimSummaryMarkdown").getShowCondition()).isEqualTo(ShowConditions.NEVER_SHOW);
        assertThat(fields.get("claimSummary-answers").getLabel()).isEqualTo("${claimSummaryMarkdown}");
        assertThat(fields.get("claimSummary-info").getLabel())
            .contains("Check your answers before you continue to the statement of truth.");
        assertThat(event.getFields().getPageLabels()).containsEntry("claimSummary", "Check your answers");
    }

    @Test
    void shouldBeShownOnlyWhenThereIsASummaryAndAskNothingOfTheUser() {
        // When
        EventPages pages = EventPages.from(event.getFields());

        // Then
        assertThat(event.getFields().getPageShowConditions())
            .containsEntry("claimSummary", "claimSummaryMarkdown=\"*\"");
        assertThat(pages.ownedKeys("claimSummary")).isEmpty();
        assertThat(pages.fieldsOf("claimSummary")).isEmpty();
    }
}
