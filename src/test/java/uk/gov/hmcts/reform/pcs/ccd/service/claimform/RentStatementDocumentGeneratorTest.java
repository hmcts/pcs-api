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

    private static final String ENGLISH = "CV-PCS-GRS-ENG-Rent-Statement.docx";
    private static final String WELSH = "CV-PCS-GRS-WEL-Rent-Statement.docx";

    @Mock
    private DocAssemblyService docAssemblyService;

    @InjectMocks
    private RentStatementDocumentGenerator generator;

    @Test
    void usesTheEnglishRentStatementTemplate() {
        RentStatementPayload payload = RentStatementPayload.builder().build();
        when(docAssemblyService.generateDocument(payload, ENGLISH, OutputType.PDF, "Rent statement"))
            .thenReturn("https://dm-store/rent");

        assertThat(generator.generate(payload)).isEqualTo("https://dm-store/rent");

        verify(docAssemblyService).generateDocument(payload, ENGLISH, OutputType.PDF, "Rent statement");
    }

    @Test
    void usesTheWelshTemplateForAWelshPayload() {
        RentStatementPayload payload = RentStatementPayload.builder().welsh(true).build();
        when(docAssemblyService.generateDocument(payload, WELSH, OutputType.PDF, "Rent statement"))
            .thenReturn("https://dm-store/welsh");

        assertThat(generator.generate(payload)).isEqualTo("https://dm-store/welsh");
    }

    @Test
    void canRenderAWelshPayloadOnTheEnglishTemplate() {
        RentStatementPayload payload = RentStatementPayload.builder().welsh(true).build();
        when(docAssemblyService.generateDocument(payload, ENGLISH, OutputType.PDF, "Rent statement"))
            .thenReturn("https://dm-store/english");

        assertThat(generator.generateWithEnglishTemplate(payload)).isEqualTo("https://dm-store/english");
    }

}
