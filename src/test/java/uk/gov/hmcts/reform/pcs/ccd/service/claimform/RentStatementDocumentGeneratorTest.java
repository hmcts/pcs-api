package uk.gov.hmcts.reform.pcs.ccd.service.claimform;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.docassembly.domain.OutputType;
import uk.gov.hmcts.reform.pcs.document.model.rentstatement.RentStatementPayload;
import uk.gov.hmcts.reform.pcs.document.service.DocAssemblyService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RentStatementDocumentGeneratorTest {

    @Mock
    private DocAssemblyService docAssemblyService;

    @InjectMocks
    private RentStatementDocumentGenerator generator;

    @Test
    void delegatesToDocAssemblyServiceWithTheRentStatementTemplate() {
        RentStatementPayload payload = RentStatementPayload.builder().build();
        when(docAssemblyService.generateDocument(
            payload, "CV-PCS-GRS-ENG-Rent-Statement.docx", OutputType.PDF, "Rent statement"))
            .thenReturn("https://dm-store/rent");

        assertThat(generator.generate(payload)).isEqualTo("https://dm-store/rent");

        verify(docAssemblyService).generateDocument(
            payload, "CV-PCS-GRS-ENG-Rent-Statement.docx", OutputType.PDF, "Rent statement");
    }

}
