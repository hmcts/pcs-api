package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;

/**
 * A document the bulk print sweep is holding back, and the kind of pack it would go out in.
 */
public record HeldPack(HeldPackType type, DocumentEntity document) {
}
