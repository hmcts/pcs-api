package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.apache.commons.lang3.StringUtils;

import java.time.Instant;

import static uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentNameService.GENERATED_DOC_EXTENSION;

/**
 * Something the bulk print sweep is holding back, and the kind of pack it would go out in. Usually a document; a
 * counterclaim waiting on Help with Fees has no form yet, so it is held as the counterclaim itself.
 */
public sealed interface HeldPack permits HeldDocument, HeldCounterClaim {

    HeldPackType type();

    // The option's code in the Release Pack list.
    String code();

    // The option's label in the Release Pack list.
    String label();

    // A file name as the Release Pack list shows it, without its ".pdf".
    static String withoutPdfExtension(String fileName) {
        return StringUtils.removeEndIgnoreCase(fileName, GENERATED_DOC_EXTENSION);
    }

    // The Case File View category it is filed under, for ordering the list.
    String categoryId();

    // When it was submitted, for ordering the list; may be null.
    Instant submittedDate();
}
