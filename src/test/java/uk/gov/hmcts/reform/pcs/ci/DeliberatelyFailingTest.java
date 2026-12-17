package uk.gov.hmcts.reform.pcs.ci;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.fail;

class DeliberatelyFailingTest {

    @Test
    void failsSoARebuildCanBeCheckedToRunTheTestsAgain() {
        fail("Deliberate failure: a rebuild of this commit must run the unit tests again, not deploy");
    }
}
