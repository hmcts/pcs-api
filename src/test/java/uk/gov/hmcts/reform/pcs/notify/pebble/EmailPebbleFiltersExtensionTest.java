package uk.gov.hmcts.reform.pcs.notify.pebble;

import io.pebbletemplates.pebble.extension.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.pebble.InsetMarkdownFilter;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EmailPebbleFiltersExtensionTest {

    private EmailPebbleFiltersExtension underTest;

    @BeforeEach
    void setUp() {
        underTest = new EmailPebbleFiltersExtension();
    }

    @Test
    void shouldRegisterInsetFilter() {
        // When
        Map<String, Filter> filters = underTest.getFilters();

        // Then
        assertThat(filters.get("inset"))
            .isInstanceOf(InsetMarkdownFilter.class);
    }
}
