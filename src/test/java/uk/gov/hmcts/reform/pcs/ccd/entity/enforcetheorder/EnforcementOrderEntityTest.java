package uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EnforcementOrderEntityTest {

    @Test
    void addedDocumentsBelongToTheEnforcementsCase() {
        PcsCaseEntity pcsCase = new PcsCaseEntity();
        EnforcementApplicationEntity enforcementOrder = new EnforcementApplicationEntity();
        enforcementOrder.setPcsCase(pcsCase);
        DocumentEntity document = new DocumentEntity();

        enforcementOrder.addDocuments(List.of(document));

        assertThat(document.getEnfApplication()).isSameAs(enforcementOrder);
        assertThat(document.getPcsCase()).isSameAs(pcsCase);
        assertThat(enforcementOrder.getDocuments()).containsExactly(document);
    }

    @Test
    void keepsADocumentsCaseWhenAlreadySet() {
        PcsCaseEntity documentCase = new PcsCaseEntity();
        EnforcementApplicationEntity enforcementOrder = new EnforcementApplicationEntity();
        enforcementOrder.setPcsCase(new PcsCaseEntity());
        DocumentEntity document = DocumentEntity.builder().pcsCase(documentCase).build();

        enforcementOrder.addDocuments(List.of(document));

        assertThat(document.getPcsCase()).isSameAs(documentCase);
    }
}
