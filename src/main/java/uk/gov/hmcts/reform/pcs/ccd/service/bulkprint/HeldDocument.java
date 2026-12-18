package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;

import java.time.Instant;

/**
 * A document the bulk print sweep is holding back, listed by its id and file name.
 */
public record HeldDocument(HeldPackType type, DocumentEntity document) implements HeldPack {

    @Override
    public String code() {
        return document.getId().toString();
    }

    @Override
    public String label() {
        return HeldPack.withoutPdfExtension(document.getFileName());
    }

    @Override
    public String categoryId() {
        return document.getCategoryId();
    }

    @Override
    public Instant submittedDate() {
        return document.getSubmittedDate();
    }
}
