package uk.gov.hmcts.reform.pcs.ccd.service.claimform;

import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.docassembly.domain.OutputType;
import uk.gov.hmcts.reform.pcs.document.model.rentstatement.RentStatementPayload;
import uk.gov.hmcts.reform.pcs.document.service.DocAssemblyService;

/**
 * Thin Docmosis wrapper for the rent statement a citizen created in the make-a-claim journey. Like
 * {@link ClaimFormDocumentGenerator}, one constant filename since a claim has one statement.
 */
@Service
public class RentStatementDocumentGenerator {

    static final String TEMPLATE_ID = "CV-PCS-GRS-ENG-Rent-Statement.docx";
    static final String OUTPUT_FILENAME = "Rent statement";

    private final DocAssemblyService docAssemblyService;

    public RentStatementDocumentGenerator(DocAssemblyService docAssemblyService) {
        this.docAssemblyService = docAssemblyService;
    }

    /**
     * Renders the rent statement PDF via Docmosis and dg-docassembly.
     *
     * @return dm-store URL of the generated PDF
     */
    public String generate(RentStatementPayload payload) {
        return docAssemblyService.generateDocument(payload, TEMPLATE_ID, OutputType.PDF, OUTPUT_FILENAME);
    }

}
