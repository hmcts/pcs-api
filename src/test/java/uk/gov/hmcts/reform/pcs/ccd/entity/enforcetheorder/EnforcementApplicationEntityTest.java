package uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EnforcementApplicationEntityTest {

    @Test
    void addedDocumentsBelongToTheEnforcementsCase() {
        PcsCaseEntity pcsCase = new PcsCaseEntity();
        EnforcementApplicationEntity enforcementApplication = new EnforcementApplicationEntity();
        enforcementApplication.setPcsCase(pcsCase);
        DocumentEntity document = new DocumentEntity();

        enforcementApplication.addDocuments(List.of(document));

        assertThat(document.getEnfApplication()).isSameAs(enforcementApplication);
        assertThat(document.getPcsCase()).isSameAs(pcsCase);
        assertThat(enforcementApplication.getDocuments()).containsExactly(document);
    }

    @Test
    void keepsADocumentsCaseWhenAlreadySet() {
        PcsCaseEntity documentCase = new PcsCaseEntity();
        EnforcementApplicationEntity enforcementApplication = new EnforcementApplicationEntity();
        enforcementApplication.setPcsCase(new PcsCaseEntity());
        DocumentEntity document = DocumentEntity.builder().pcsCase(documentCase).build();

        enforcementApplication.addDocuments(List.of(document));

        assertThat(document.getPcsCase()).isSameAs(documentCase);
    }
}
