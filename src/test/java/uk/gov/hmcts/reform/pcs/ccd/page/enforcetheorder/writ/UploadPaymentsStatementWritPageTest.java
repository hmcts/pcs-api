package uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.writ;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("UploadPaymentsStatementWritPage tests")
class UploadPaymentsStatementWritPageTest extends BasePageTest {

    private static final String PAGE_KEY = "uploadPaymentsStatementWrit";

    @BeforeEach
    void setUp() {
        setPageUnderTest(new UploadPaymentsStatementWritPage());
    }

    @Test
    void shouldOnlyShowPageWhenDefendantHasMissedWritPaymentsAndSuspendedOrder() {
        assertThat(event.getFields().getPageShowConditions())
            .containsEntry(PAGE_KEY, "chooseEnforcementType=\"WRIT\" "
                + "AND enforcementIsSuspendedOrder=\"Yes\" AND writDefendantMissedPayments=\"YES\"");
    }
}
