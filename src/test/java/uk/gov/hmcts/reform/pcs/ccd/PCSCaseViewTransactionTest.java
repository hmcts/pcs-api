package uk.gov.hmcts.reform.pcs.ccd;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.CaseViewRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;

import static org.assertj.core.api.Assertions.assertThat;

class PCSCaseViewTransactionTest {

    @Test
    void shouldLoadCasesForDataStoreInAReadWriteTransaction() throws NoSuchMethodException {
        Transactional transactional = PCSCaseView.class
            .getMethod("getCase", CaseViewRequest.class, PCSCase.class)
            .getAnnotation(Transactional.class);

        assertThat(transactional).isNotNull();
        assertThat(transactional.readOnly()).isFalse();
    }
}
