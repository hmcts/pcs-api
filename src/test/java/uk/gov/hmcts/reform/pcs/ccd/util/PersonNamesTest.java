package uk.gov.hmcts.reform.pcs.ccd.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PersonNamesTest {

    @Test
    void shouldTrimAndJoinBothNames() {
        assertThat(PersonNames.joinName("  Jo ", " Smith  ")).isEqualTo("Jo Smith");
    }

    @Test
    void shouldReturnOnlyThePartThatIsPresent() {
        assertThat(PersonNames.joinName(" Jo ", " ")).isEqualTo("Jo");
        assertThat(PersonNames.joinName(null, " Smith ")).isEqualTo("Smith");
    }

    @Test
    void shouldReturnAnEmptyStringWhenNeitherNameIsPresent() {
        assertThat(PersonNames.joinName(null, "")).isEmpty();
    }

}
