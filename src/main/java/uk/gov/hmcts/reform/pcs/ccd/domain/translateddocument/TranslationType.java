package uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument;

import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;

/**
 * An answer to "What have you translated?", and the document type it is saved as.
 */
public interface TranslationType {

    DocumentType getDocumentType();
}
