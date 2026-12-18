package uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.warrant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("UploadPaymentsStatementWarrantPage tests")
class UploadPaymentsStatementWarrantPageTest extends BasePageTest {

    private static final String PAGE_KEY = "uploadPaymentsStatementWarrant";

    @BeforeEach
    void setUp() {
        setPageUnderTest(new UploadPaymentsStatementWarrantPage());
    }

    @Test
    void shouldOnlyShowPageWhenDefendantHasMissedWarrantPaymentsAndSuspendedOrder() {
        assertThat(event.getFields().getPageShowConditions())
            .containsEntry(PAGE_KEY, "chooseEnforcementType=\"WARRANT\" "
                + "AND enforcementIsSuspendedOrder=\"Yes\" AND warrantDefendantMissedPayments=\"YES\"");
    }
}
